package com.example.invigilation.service;

import com.example.invigilation.dto.Dtos.ConflictDetail;
import com.example.invigilation.dto.Dtos.Reason;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleEvaluatorTest {
    private final ScheduleEvaluator evaluator = new ScheduleEvaluator();
    private static final LocalDate DAY = LocalDate.of(2026, 12, 12);

    @Test
    void timeOverlapUsesStrictInequalities() {
        Exam a = exam(1L, "A", 9, 0, 11, 0, 1L, 1L);
        Exam overlapping = exam(2L, "B", 10, 0, 12, 0, 2L, 1L);
        Exam touchingAtEnd = exam(3L, "C", 11, 0, 13, 0, 3L, 1L);
        Exam touchingAtStart = exam(4L, "D", 8, 0, 9, 0, 4L, 1L);
        Exam anotherDay = exam(5L, "E", 10, 0, 12, 0, 2L, 1L);
        anotherDay.setExamDate(DAY.plusDays(1));

        assertTrue(evaluator.timeOverlaps(a, overlapping));
        assertFalse(evaluator.timeOverlaps(a, touchingAtEnd));
        assertFalse(evaluator.timeOverlaps(a, touchingAtStart));
        assertFalse(evaluator.timeOverlaps(a, anotherDay));
    }

    @Test
    void leaveOverlapUsesStrictInequalities() {
        Exam exam = exam(1L, "A", 9, 0, 11, 0, 1L, 1L);
        assertFalse(evaluator.leaveOverlaps(leaveAt(8, 0, 9, 0), exam));
        assertFalse(evaluator.leaveOverlaps(leaveAt(11, 0, 12, 0), exam));
        assertTrue(evaluator.leaveOverlaps(leaveAt(10, 59, 12, 0), exam));
        assertTrue(evaluator.leaveOverlaps(leaveAt(8, 0, 9, 1), exam));
    }

    @Test
    void findBlockersReportsLeaveTimeAndBatchRoomConflicts() {
        Classroom room1 = classroom(1L, "1206");
        Classroom room2 = classroom(2L, "1101");
        ExamRound round = round(1L);
        Exam target = exam(10L, "目标考试", 9, 0, 11, 0, 1L, 1L);
        Exam timeConflict = exam(11L, "时间重叠考试", 10, 0, 12, 0, 2L, 1L);
        Exam batchConflict = exam(12L, "同批次同教室考试", 14, 0, 15, 0, 1L, 1L);

        Teacher teacher = teacher(7L, "张老师");
        TeacherLeave leave = leaveAt(8, 30, 9, 30);
        leave.setId(1L);
        leave.setTeacherId(7L);
        Invigilator i1 = assignment(1L, 11L, 7L);
        Invigilator i2 = assignment(2L, 12L, 7L);

        ScheduleSnapshot snapshot = ScheduleSnapshot.of(
                List.of(target, timeConflict, batchConflict),
                List.of(i1, i2),
                List.of(teacher),
                List.of(leave),
                List.of(room1, room2),
                List.of(round)
        );

        List<Reason> reasons = evaluator.findBlockers(target, 7L, snapshot);
        Set<String> types = reasons.stream().map(Reason::type).collect(Collectors.toSet());
        assertEquals(Set.of(ScheduleEvaluator.LEAVE_CONFLICT, ScheduleEvaluator.TIME_CONFLICT,
                ScheduleEvaluator.BATCH_ROOM_CONFLICT), types);
    }

    @Test
    void evaluateExamFlagsTheAssignedTeacherAndBothOtherExams() {
        Classroom room = classroom(1L, "1206");
        Classroom room2 = classroom(2L, "1101");
        ExamRound round = round(1L);
        Exam target = exam(20L, "目标考试", 9, 0, 11, 0, 1L, 1L);
        Exam other = exam(21L, "重叠考试", 10, 0, 12, 0, 2L, 1L);
        Teacher teacher = teacher(7L, "李老师");
        Invigilator targetAssignment = assignment(3L, 20L, 7L);
        Invigilator otherAssignment = assignment(4L, 21L, 7L);

        ScheduleSnapshot snapshot = ScheduleSnapshot.of(
                List.of(target, other),
                List.of(targetAssignment, otherAssignment),
                List.of(teacher),
                List.of(),
                List.of(room, room2),
                List.of(round)
        );
        List<ConflictDetail> conflicts = evaluator.evaluateExam(target, snapshot);
        assertEquals(1, conflicts.size());
        assertEquals(ScheduleEvaluator.TIME_CONFLICT, conflicts.get(0).type());
        assertEquals(7L, conflicts.get(0).teacherId());
        assertEquals(21L, conflicts.get(0).otherExamId());
    }

    private Exam exam(Long id, String subject, int startHour, int startMinute, int endHour, int endMinute,
                      Long classroomId, Long roundId) {
        Exam exam = new Exam();
        exam.setId(id);
        exam.setSubject(subject);
        exam.setExamDate(DAY);
        exam.setStartTime(LocalTime.of(startHour, startMinute));
        exam.setEndTime(LocalTime.of(endHour, endMinute));
        exam.setClassroomId(classroomId);
        exam.setRoundId(roundId);
        exam.setNeedCount(1);
        return exam;
    }

    private TeacherLeave leaveAt(int startHour, int startMinute, int endHour, int endMinute) {
        TeacherLeave leave = new TeacherLeave();
        leave.setStartTime(LocalDateTime.of(DAY, LocalTime.of(startHour, startMinute)));
        leave.setEndTime(LocalDateTime.of(DAY, LocalTime.of(endHour, endMinute)));
        leave.setReason("测试");
        return leave;
    }

    private Classroom classroom(Long id, String name) {
        Classroom classroom = new Classroom();
        classroom.setId(id);
        classroom.setName(name);
        classroom.setCapacity(60);
        classroom.setNeedCount(2);
        return classroom;
    }

    private ExamRound round(Long id) {
        ExamRound round = new ExamRound();
        round.setId(id);
        round.setName("测试批次");
        round.setStartDate(DAY);
        round.setEndDate(DAY);
        round.setExamCount(2);
        return round;
    }

    private Teacher teacher(Long id, String name) {
        Teacher teacher = new Teacher();
        teacher.setId(id);
        teacher.setName(name);
        return teacher;
    }

    private Invigilator assignment(Long id, Long examId, Long teacherId) {
        Invigilator invigilator = new Invigilator();
        invigilator.setId(id);
        invigilator.setExamId(examId);
        invigilator.setTeacherId(teacherId);
        invigilator.setIsChief(0);
        return invigilator;
    }
}
