package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.invigilation.dto.Dtos.ArrangementSummary;
import com.example.invigilation.dto.Dtos.AssignedInvigilatorView;
import com.example.invigilation.dto.Dtos.CandidateView;
import com.example.invigilation.dto.Dtos.ConflictDetail;
import com.example.invigilation.dto.Dtos.ExamDetailView;
import com.example.invigilation.dto.Dtos.ExamInfo;
import com.example.invigilation.dto.Dtos.ExamRowView;
import com.example.invigilation.dto.Dtos.LeaveAffectedExam;
import com.example.invigilation.dto.Dtos.LeaveImpact;
import com.example.invigilation.dto.Dtos.LeaveImpactView;
import com.example.invigilation.dto.Dtos.Reason;
import com.example.invigilation.dto.ExamStatus;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import com.example.invigilation.mapper.ClassroomMapper;
import com.example.invigilation.mapper.ExamMapper;
import com.example.invigilation.mapper.ExamRoundMapper;
import com.example.invigilation.mapper.InvigilatorMapper;
import com.example.invigilation.mapper.TeacherLeaveMapper;
import com.example.invigilation.mapper.TeacherMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 统一组装考试展示模型。状态与异常从不落库，全部根据当前考试、请假、监考关系实时计算。
 */
@Service
public class ScheduleQueryService {
    private final TeacherMapper teacherMapper;
    private final ClassroomMapper classroomMapper;
    private final ExamRoundMapper roundMapper;
    private final ExamMapper examMapper;
    private final InvigilatorMapper invigilatorMapper;
    private final TeacherLeaveMapper leaveMapper;
    private final ScheduleEvaluator evaluator;

    private static final Comparator<Exam> EXAM_ORDER = Comparator
            .comparing(Exam::getExamDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Exam::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Exam::getId);

    private static final Comparator<ExamRowView> ROW_ORDER = Comparator
            .comparing((ExamRowView row) -> !row.complete())
            .thenComparing(row -> row.examDate() == null ? LocalDate.MAX : row.examDate())
            .thenComparing(row -> row.startTime() == null ? LocalTime.MAX : row.startTime())
            .thenComparing(ExamRowView::id);

    public ScheduleQueryService(TeacherMapper teacherMapper, ClassroomMapper classroomMapper,
                                ExamRoundMapper roundMapper, ExamMapper examMapper,
                                InvigilatorMapper invigilatorMapper, TeacherLeaveMapper leaveMapper,
                                ScheduleEvaluator evaluator) {
        this.teacherMapper = teacherMapper;
        this.classroomMapper = classroomMapper;
        this.roundMapper = roundMapper;
        this.examMapper = examMapper;
        this.invigilatorMapper = invigilatorMapper;
        this.leaveMapper = leaveMapper;
        this.evaluator = evaluator;
    }

    @Transactional(readOnly = true)
    public ScheduleSnapshot loadSnapshot() {
        List<Teacher> teachers = teacherMapper.selectList(new QueryWrapper<Teacher>().orderByAsc("id"));
        List<Classroom> classrooms = classroomMapper.selectList(new QueryWrapper<Classroom>().orderByAsc("id"));
        List<ExamRound> rounds = roundMapper.selectList(new QueryWrapper<ExamRound>().orderByAsc("id"));
        List<Exam> exams = examMapper.selectList(new QueryWrapper<Exam>().orderByAsc("id"));
        List<Invigilator> invigilators = invigilatorMapper.selectList(new QueryWrapper<Invigilator>().orderByAsc("id"));
        List<TeacherLeave> leaves = leaveMapper.selectList(new QueryWrapper<TeacherLeave>().orderByAsc("id"));
        return ScheduleSnapshot.of(exams, invigilators, teachers, leaves, classrooms, rounds);
    }

    public List<ExamRowView> buildAllRows(ScheduleSnapshot snapshot) {
        List<ExamRowView> rows = new ArrayList<>();
        for (Exam exam : snapshot.getExams()) {
            rows.add(buildRow(exam, evaluator.evaluateExam(exam, snapshot), snapshot));
        }
        rows.sort(ROW_ORDER);
        return rows;
    }

    public ExamRowView buildRow(Exam exam, ScheduleSnapshot snapshot) {
        return buildRow(exam, evaluator.evaluateExam(exam, snapshot), snapshot);
    }

    private ExamRowView buildRow(Exam exam, List<ConflictDetail> conflicts, ScheduleSnapshot snapshot) {
        boolean complete = evaluator.isComplete(exam, snapshot);
        List<Invigilator> assignments = snapshot.invigilatorsOfExam(exam.getId());
        int assignedCount = assignments.size();
        Integer needCount = exam.getNeedCount();
        boolean overstaffed = complete && needCount != null && assignedCount > needCount;
        boolean hasConflict = complete && !conflicts.isEmpty();

        ExamStatus status;
        if (!complete) {
            status = ExamStatus.DRAFT;
        } else if (hasConflict) {
            status = ExamStatus.CONFLICT;
        } else if (overstaffed) {
            status = ExamStatus.OVER;
        } else if (assignedCount == needCount) {
            status = ExamStatus.FULL;
        } else if (assignedCount == 0) {
            status = ExamStatus.UNASSIGNED;
        } else {
            status = ExamStatus.ARRANGING;
        }

        Integer missingCount = complete && needCount != null ? Math.max(needCount - assignedCount, 0) : null;
        String chiefName = assignments.stream()
                .filter(inv -> Objects.equals(inv.getIsChief(), 1))
                .map(inv -> snapshot.findTeacher(inv.getTeacherId()))
                .filter(Objects::nonNull)
                .map(Teacher::getName)
                .findFirst()
                .orElse(null);
        int conflictTeacherCount = (int) conflicts.stream()
                .map(ConflictDetail::teacherId)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        return new ExamRowView(
                exam.getId(), exam.getSubject(), exam.getExamDate(), exam.getStartTime(), exam.getEndTime(),
                exam.getClassroomId(), classroomName(exam.getClassroomId(), snapshot),
                classroomCode(exam.getClassroomId(), snapshot), exam.getClassName(),
                needCount, exam.getRoundId(), evaluator.roundName(exam.getRoundId(), snapshot),
                complete, assignedCount, missingCount, chiefName, status, status.getLabel(),
                hasConflict, conflictTeacherCount, overstaffed
        );
    }

    public ArrangementSummary summarize(List<ExamRowView> rows) {
        long total = rows.size();
        long full = rows.stream().filter(row -> row.status() == ExamStatus.FULL).count();
        long unfilled = rows.stream()
                .filter(row -> row.complete() && row.needCount() != null
                        && row.assignedCount() < row.needCount())
                .count();
        long abnormal = rows.stream()
                .filter(row -> row.hasConflict() || row.overstaffed())
                .count();
        long draft = rows.stream().filter(row -> !row.complete()).count();
        long conflict = rows.stream().filter(row -> row.status() == ExamStatus.CONFLICT).count();
        long overstaffed = rows.stream().filter(row -> row.status() == ExamStatus.OVER).count();
        return new ArrangementSummary(total, full, unfilled, abnormal, draft, conflict, overstaffed);
    }

    public ExamInfo toExamInfo(Exam exam, ScheduleSnapshot snapshot) {
        return new ExamInfo(
                exam.getId(), exam.getSubject(), exam.getExamDate(), exam.getStartTime(), exam.getEndTime(),
                exam.getClassroomId(), classroomName(exam.getClassroomId(), snapshot),
                classroomCode(exam.getClassroomId(), snapshot), exam.getClassName(),
                exam.getNeedCount(), exam.getRoundId(), evaluator.roundName(exam.getRoundId(), snapshot),
                evaluator.isComplete(exam, snapshot)
        );
    }

    public ExamDetailView buildDetail(Exam exam, ScheduleSnapshot snapshot) {
        List<ConflictDetail> conflicts = evaluator.evaluateExam(exam, snapshot);
        ExamRowView row = buildRow(exam, conflicts, snapshot);
        List<Invigilator> assignments = snapshot.invigilatorsOfExam(exam.getId());
        Set<Long> assignedTeacherIds = new HashSet<>();
        for (Invigilator assignment : assignments) {
            assignedTeacherIds.add(assignment.getTeacherId());
        }

        List<AssignedInvigilatorView> assigned = new ArrayList<>();
        for (Invigilator assignment : assignments) {
            Teacher teacher = snapshot.findTeacher(assignment.getTeacherId());
            List<Reason> reasons = evaluator.groupReasons(conflicts.stream()
                    .filter(conflict -> Objects.equals(conflict.teacherId(), assignment.getTeacherId()))
                    .toList());
            assigned.add(new AssignedInvigilatorView(
                    assignment.getId(), assignment.getTeacherId(),
                    teacher == null ? "未知教师" : teacher.getName(),
                    teacher == null ? null : teacher.getDept(),
                    teacher == null ? null : teacher.getTitle(),
                    teacher == null ? null : teacher.getPhone(),
                    Objects.equals(assignment.getIsChief(), 1),
                    reasons.isEmpty() ? "NORMAL" : "CONFLICT",
                    reasons
            ));
        }

        List<CandidateView> availableTeachers = new ArrayList<>();
        List<CandidateView> unavailableTeachers = new ArrayList<>();
        if (row.complete()) {
            boolean full = row.status() == ExamStatus.FULL;
            boolean overstaffed = row.overstaffed();
            for (Teacher teacher : snapshot.getTeachers()) {
                boolean teacherAssigned = assignedTeacherIds.contains(teacher.getId());
                List<Reason> blockers = evaluator.findBlockers(exam, teacher.getId(), snapshot);
                List<Reason> reasons = new ArrayList<>();
                if (teacherAssigned) {
                    reasons.add(new Reason(ScheduleEvaluator.ALREADY_ASSIGNED, "已在本场考试",
                            "该教师已安排在本场考试中"));
                } else if (overstaffed) {
                    reasons.add(new Reason(ScheduleEvaluator.OVER, "超额安排",
                            "本场监考人数已超额，请先调整监考人员"));
                } else if (full) {
                    reasons.add(new Reason(ScheduleEvaluator.FULL, "本场已排满",
                            "本场已排满，不允许继续添加监考人员"));
                }
                reasons.addAll(blockers);

                boolean available = !teacherAssigned && !full && !overstaffed && blockers.isEmpty();
                String primaryStatus;
                String primaryLabel;
                if (available) {
                    primaryStatus = ScheduleEvaluator.AVAILABLE;
                    primaryLabel = "符合条件";
                } else if (teacherAssigned) {
                    primaryStatus = ScheduleEvaluator.ALREADY_ASSIGNED;
                    primaryLabel = "已在本场考试";
                } else if (overstaffed) {
                    primaryStatus = ScheduleEvaluator.OVER;
                    primaryLabel = "超额安排";
                } else if (full) {
                    primaryStatus = ScheduleEvaluator.FULL;
                    primaryLabel = "本场已排满";
                } else {
                    primaryStatus = blockers.get(0).type();
                    primaryLabel = blockers.get(0).label();
                }

                CandidateView candidate = new CandidateView(
                        teacher.getId(), teacher.getName(), teacher.getDept(),
                        teacher.getTitle(), teacher.getPhone(),
                        available, primaryStatus, primaryLabel, reasons
                );
                if (available) {
                    availableTeachers.add(candidate);
                } else {
                    unavailableTeachers.add(candidate);
                }
            }
        }

        List<LeaveImpactView> leaveImpacts = new ArrayList<>();
        if (row.complete()) {
            for (TeacherLeave leave : snapshot.getLeaves()) {
                if (!evaluator.leaveOverlaps(leave, exam)) {
                    continue;
                }
                Teacher teacher = snapshot.findTeacher(leave.getTeacherId());
                leaveImpacts.add(new LeaveImpactView(
                        leave.getId(), leave.getTeacherId(),
                        teacher == null ? "未知教师" : teacher.getName(),
                        leave.getStartTime(), leave.getEndTime(), leave.getReason(),
                        assignedTeacherIds.contains(leave.getTeacherId())
                ));
            }
            leaveImpacts.sort(Comparator.comparing(LeaveImpactView::startTime)
                    .thenComparing(LeaveImpactView::leaveId));
        }

        boolean canArrange = row.complete() && row.status() != ExamStatus.FULL && !row.overstaffed();
        return new ExamDetailView(
                toExamInfo(exam, snapshot), row.status(), row.statusLabel(),
                row.assignedCount(), row.needCount(), row.missingCount(),
                row.status() == ExamStatus.FULL, row.overstaffed(), row.hasConflict(),
                canArrange, canArrange,
                assigned, availableTeachers, unavailableTeachers, conflicts, leaveImpacts
        );
    }

    public LeaveImpact buildLeaveImpact(TeacherLeave leave, ScheduleSnapshot snapshot) {
        List<Exam> affected = snapshot.getExams().stream()
                .filter(exam -> evaluator.isComplete(exam, snapshot) && evaluator.leaveOverlaps(leave, exam))
                .sorted(EXAM_ORDER)
                .toList();
        List<LeaveAffectedExam> items = new ArrayList<>();
        int conflictCount = 0;
        for (Exam exam : affected) {
            List<Invigilator> assignments = snapshot.invigilatorsOfExam(exam.getId());
            boolean assigned = assignments.stream()
                    .anyMatch(inv -> Objects.equals(inv.getTeacherId(), leave.getTeacherId()));
            if (assigned) {
                conflictCount++;
            }
            items.add(new LeaveAffectedExam(
                    exam.getId(), exam.getSubject(), exam.getExamDate(), exam.getStartTime(), exam.getEndTime(),
                    classroomName(exam.getClassroomId(), snapshot), evaluator.roundName(exam.getRoundId(), snapshot),
                    exam.getNeedCount(), assignments.size(), assigned
            ));
        }
        return new LeaveImpact(items.size(), conflictCount, items);
    }

    private String classroomName(Long classroomId, ScheduleSnapshot snapshot) {
        return evaluator.classroomName(classroomId, snapshot);
    }

    private String classroomCode(Long classroomId, ScheduleSnapshot snapshot) {
        Classroom classroom = snapshot.findClassroom(classroomId);
        return classroom == null ? null : classroom.getCode();
    }
}
