package com.example.invigilation.service;

import com.example.invigilation.dto.Dtos.ConflictDetail;
import com.example.invigilation.dto.Dtos.Reason;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 纯业务判断：所有时间区间都按严格不等式判断。
 * 考试 A 与 B 时间冲突：A.start < B.end 且 A.end > B.start。
 */
@Component
public class ScheduleEvaluator {
    public static final String LEAVE_CONFLICT = "LEAVE_CONFLICT";
    public static final String TIME_CONFLICT = "TIME_CONFLICT";
    public static final String BATCH_ROOM_CONFLICT = "BATCH_ROOM_CONFLICT";
    public static final String ALREADY_ASSIGNED = "ALREADY_ASSIGNED";
    public static final String FULL = "FULL";
    public static final String OVER = "OVER";
    public static final String AVAILABLE = "AVAILABLE";

    private static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public boolean isComplete(Exam exam, ScheduleSnapshot snapshot) {
        if (exam == null) {
            return false;
        }
        return exam.getSubject() != null && !exam.getSubject().isBlank()
                && exam.getExamDate() != null
                && exam.getStartTime() != null
                && exam.getEndTime() != null
                && exam.getEndTime().isAfter(exam.getStartTime())
                && exam.getClassroomId() != null
                && exam.getNeedCount() != null
                && exam.getNeedCount() > 0
                && snapshot.findClassroom(exam.getClassroomId()) != null;
    }

    public boolean timeOverlaps(Exam a, Exam b) {
        if (a == null || b == null || a.getExamDate() == null || b.getExamDate() == null
                || a.getStartTime() == null || a.getEndTime() == null
                || b.getStartTime() == null || b.getEndTime() == null) {
            return false;
        }
        if (!a.getExamDate().equals(b.getExamDate())) {
            return false;
        }
        return a.getStartTime().isBefore(b.getEndTime()) && a.getEndTime().isAfter(b.getStartTime());
    }

    public boolean leaveOverlaps(TeacherLeave leave, Exam exam) {
        if (leave == null || leave.getStartTime() == null || leave.getEndTime() == null
                || exam == null || exam.getExamDate() == null
                || exam.getStartTime() == null || exam.getEndTime() == null) {
            return false;
        }
        LocalDateTime examStart = LocalDateTime.of(exam.getExamDate(), exam.getStartTime());
        LocalDateTime examEnd = LocalDateTime.of(exam.getExamDate(), exam.getEndTime());
        return leave.getStartTime().isBefore(examEnd) && leave.getEndTime().isAfter(examStart);
    }

    /**
     * 手动添加/自动排考前的硬性条件：请假、时间冲突、同批次同教室重复。
     * 本场已安排与是否已排满由调用方单独判断。
     */
    public List<Reason> findBlockers(Exam target, Long teacherId, ScheduleSnapshot snapshot) {
        List<Reason> reasons = new ArrayList<>();
        if (target == null || teacherId == null || !isComplete(target, snapshot)) {
            return reasons;
        }

        List<TeacherLeave> overlappingLeaves = snapshot.leavesOfTeacher(teacherId).stream()
                .filter(leave -> leaveOverlaps(leave, target))
                .toList();
        if (!overlappingLeaves.isEmpty()) {
            List<String> texts = overlappingLeaves.stream().limit(3)
                    .map(this::leaveText)
                    .toList();
            String detail = String.join("；", texts);
            if (overlappingLeaves.size() > 3) {
                detail += "；等 " + overlappingLeaves.size() + " 条请假记录";
            }
            reasons.add(new Reason(LEAVE_CONFLICT, "请假冲突", detail));
        }

        List<Exam> timeConflicts = new ArrayList<>();
        List<Exam> batchConflicts = new ArrayList<>();
        for (Invigilator assignment : snapshot.invigilatorsOfTeacher(teacherId)) {
            if (target.getId() != null && target.getId().equals(assignment.getExamId())) {
                continue;
            }
            Exam other = snapshot.findExam(assignment.getExamId());
            if (other == null) {
                continue;
            }
            if (isComplete(other, snapshot) && timeOverlaps(target, other)) {
                timeConflicts.add(other);
            }
            if (isSameRoundAndClassroom(target, other)) {
                batchConflicts.add(other);
            }
        }

        if (!timeConflicts.isEmpty()) {
            List<String> texts = timeConflicts.stream().limit(3)
                    .map(other -> "与《" + displaySubject(other) + "》" + examTimeText(other) + " 时间重叠")
                    .toList();
            String detail = String.join("；", texts);
            if (timeConflicts.size() > 3) {
                detail += "；等 " + timeConflicts.size() + " 场考试";
            }
            reasons.add(new Reason(TIME_CONFLICT, "时间冲突", detail));
        }
        if (!batchConflicts.isEmpty()) {
            String roomName = classroomName(target.getClassroomId(), snapshot);
            List<String> texts = batchConflicts.stream().limit(3)
                    .map(other -> "同批次、同教室（" + roomName + "）已安排《" + displaySubject(other) + "》")
                    .toList();
            String detail = String.join("；", texts);
            if (batchConflicts.size() > 3) {
                detail += "；等 " + batchConflicts.size() + " 场考试";
            }
            reasons.add(new Reason(BATCH_ROOM_CONFLICT, "同批次同教室重复", detail));
        }
        return reasons;
    }

    public List<ConflictDetail> evaluateExam(Exam exam, ScheduleSnapshot snapshot) {
        List<ConflictDetail> conflicts = new ArrayList<>();
        if (exam == null || !isComplete(exam, snapshot)) {
            return conflicts;
        }
        for (Invigilator assignment : snapshot.invigilatorsOfExam(exam.getId())) {
            Long teacherId = assignment.getTeacherId();
            Teacher teacher = snapshot.findTeacher(teacherId);
            String teacherName = teacher == null ? "未知教师" : teacher.getName();

            for (TeacherLeave leave : snapshot.leavesOfTeacher(teacherId)) {
                if (leaveOverlaps(leave, exam)) {
                    conflicts.add(new ConflictDetail(
                            LEAVE_CONFLICT, "请假冲突", teacherId, teacherName, leaveText(leave),
                            null, null, null, null, null, null,
                            leave.getStartTime(), leave.getEndTime(), leave.getReason()));
                }
            }

            for (Invigilator otherAssignment : snapshot.invigilatorsOfTeacher(teacherId)) {
                if (otherAssignment.getExamId().equals(exam.getId())) {
                    continue;
                }
                Exam other = snapshot.findExam(otherAssignment.getExamId());
                if (other == null) {
                    continue;
                }
                if (isComplete(other, snapshot) && timeOverlaps(exam, other)) {
                    conflicts.add(new ConflictDetail(
                            TIME_CONFLICT, "时间冲突", teacherId, teacherName,
                            "与《" + displaySubject(other) + "》" + examTimeText(other) + " 时间重叠",
                            other.getId(), other.getSubject(), other.getExamDate(),
                            other.getStartTime(), other.getEndTime(),
                            classroomName(other.getClassroomId(), snapshot), null, null, null));
                }
                if (isSameRoundAndClassroom(exam, other)) {
                    conflicts.add(new ConflictDetail(
                            BATCH_ROOM_CONFLICT, "同批次同教室重复", teacherId, teacherName,
                            "与《" + displaySubject(other) + "》同批次、同教室（"
                                    + classroomName(exam.getClassroomId(), snapshot) + "）重复安排",
                            other.getId(), other.getSubject(), other.getExamDate(),
                            other.getStartTime(), other.getEndTime(),
                            classroomName(other.getClassroomId(), snapshot), null, null, null));
                }
            }
        }
        return conflicts;
    }

    public boolean isSameRoundAndClassroom(Exam a, Exam b) {
        return a != null && b != null
                && a.getId() != null && b.getId() != null && !a.getId().equals(b.getId())
                && a.getRoundId() != null && a.getClassroomId() != null
                && a.getRoundId().equals(b.getRoundId())
                && a.getClassroomId().equals(b.getClassroomId());
    }

    public List<Reason> groupReasons(List<ConflictDetail> conflicts) {
        Map<String, String> labels = new LinkedHashMap<>();
        Map<String, List<String>> details = new LinkedHashMap<>();
        for (ConflictDetail conflict : conflicts) {
            labels.putIfAbsent(conflict.type(), conflict.label());
            details.computeIfAbsent(conflict.type(), k -> new ArrayList<>()).add(conflict.detail());
        }
        List<Reason> reasons = new ArrayList<>();
        for (Map.Entry<String, String> entry : labels.entrySet()) {
            reasons.add(new Reason(entry.getKey(), entry.getValue(),
                    String.join("；", details.get(entry.getKey()))));
        }
        return reasons;
    }

    public String classroomName(Long classroomId, ScheduleSnapshot snapshot) {
        Classroom classroom = snapshot.findClassroom(classroomId);
        return classroom == null ? "未知教室" : classroom.getName();
    }

    public String roundName(Long roundId, ScheduleSnapshot snapshot) {
        ExamRound round = snapshot.findRound(roundId);
        return round == null ? null : round.getName();
    }

    public String displaySubject(Exam exam) {
        if (exam == null || exam.getSubject() == null || exam.getSubject().isBlank()) {
            return "待编辑场次";
        }
        return exam.getSubject();
    }

    public String examTimeText(Exam exam) {
        if (exam == null || exam.getExamDate() == null || exam.getStartTime() == null || exam.getEndTime() == null) {
            return "时间待定";
        }
        return exam.getExamDate() + " " + exam.getStartTime().format(MINUTE_FORMAT)
                + "-" + exam.getEndTime().format(MINUTE_FORMAT);
    }

    public String leaveText(TeacherLeave leave) {
        String text = "请假 " + leave.getStartTime().format(DATE_TIME_FORMAT)
                + " 至 " + leave.getEndTime().format(DATE_TIME_FORMAT);
        if (leave.getReason() != null && !leave.getReason().isBlank()) {
            text += "（事由：" + leave.getReason() + "）";
        }
        return text;
    }

    public LocalDateTime startOf(Exam exam) {
        if (exam == null || exam.getExamDate() == null || exam.getStartTime() == null) {
            return null;
        }
        return LocalDateTime.of(exam.getExamDate(), exam.getStartTime());
    }

    public LocalDateTime endOf(Exam exam) {
        if (exam == null || exam.getExamDate() == null || exam.getEndTime() == null) {
            return null;
        }
        return LocalDateTime.of(exam.getExamDate(), exam.getEndTime());
    }
}
