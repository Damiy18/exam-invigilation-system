package com.example.invigilation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class Dtos {
    private Dtos() {
    }

    public record PageResult<T>(List<T> records, long total, int page, int size) {
    }

    public record MessageResponse(String message) {
    }

    public record Reason(String type, String label, String detail) {
    }

    public record ConflictDetail(
            String type,
            String label,
            Long teacherId,
            String teacherName,
            String detail,
            Long otherExamId,
            String otherSubject,
            LocalDate otherExamDate,
            LocalTime otherStartTime,
            LocalTime otherEndTime,
            String otherClassroomName,
            LocalDateTime leaveStartTime,
            LocalDateTime leaveEndTime,
            String leaveReason
    ) {
    }

    public record ExamInfo(
            Long id,
            String subject,
            LocalDate examDate,
            LocalTime startTime,
            LocalTime endTime,
            Long classroomId,
            String classroomName,
            String classroomCode,
            String className,
            Integer needCount,
            Long roundId,
            String roundName,
            boolean complete
    ) {
    }

    public record ExamRowView(
            Long id,
            String subject,
            LocalDate examDate,
            LocalTime startTime,
            LocalTime endTime,
            Long classroomId,
            String classroomName,
            String classroomCode,
            String className,
            Integer needCount,
            Long roundId,
            String roundName,
            boolean complete,
            int assignedCount,
            Integer missingCount,
            String chiefName,
            ExamStatus status,
            String statusLabel,
            boolean hasConflict,
            int conflictTeacherCount,
            boolean overstaffed
    ) {
    }

    public record ArrangementSummary(
            long totalCount,
            long fullCount,
            long unfilledCount,
            long abnormalCount,
            long draftCount,
            long conflictCount,
            long overstaffedCount
    ) {
    }

    public record ArrangementPage(
            List<ExamRowView> records,
            long total,
            int page,
            int size,
            ArrangementSummary summary
    ) {
    }

    public record AssignedInvigilatorView(
            Long invigilatorId,
            Long teacherId,
            String name,
            String dept,
            String title,
            String phone,
            boolean isChief,
            String status,
            List<Reason> reasons
    ) {
    }

    public record CandidateView(
            Long teacherId,
            String name,
            String dept,
            String title,
            String phone,
            boolean available,
            String status,
            String statusLabel,
            List<Reason> reasons
    ) {
    }

    public record LeaveImpactView(
            Long leaveId,
            Long teacherId,
            String teacherName,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String reason,
            boolean assigned
    ) {
    }

    public record ExamDetailView(
            ExamInfo exam,
            ExamStatus status,
            String statusLabel,
            int assignedCount,
            Integer needCount,
            Integer missingCount,
            boolean full,
            boolean overstaffed,
            boolean hasConflict,
            boolean canAutoArrange,
            boolean canAddInvigilator,
            List<AssignedInvigilatorView> assigned,
            List<CandidateView> availableTeachers,
            List<CandidateView> unavailableTeachers,
            List<ConflictDetail> conflicts,
            List<LeaveImpactView> leaveImpacts
    ) {
    }

    public record AutoArrangeResult(
            boolean success,
            String code,
            String message,
            int assignedCount,
            int needCount,
            int missingCount,
            int newlyAssignedCount,
            int availableCount,
            int requiredCount,
            int shortageCount,
            List<String> newlyAssignedTeachers
    ) {
    }

    public record ExamUpdateViolation(Long teacherId, String teacherName, List<Reason> reasons) {
    }

    public record TeacherView(
            Long id,
            String name,
            String dept,
            String phone,
            String title,
            int assignmentCount,
            int leaveCount
    ) {
    }

    public record TeacherDeleteImpact(
            int assignmentCount,
            int leaveCount,
            int affectedExamCount,
            int chiefReplacementCount,
            List<ExamInfo> affectedExams
    ) {
    }

    public record ClassroomView(
            Long id,
            String code,
            String name,
            String campus,
            String roomType,
            String building,
            String floorNo,
            Integer capacity,
            Integer seatCount,
            Integer examSeatCount,
            Integer needCount,
            Boolean borrowable,
            Boolean schedulable,
            String usingDepartment,
            String ownerDepartment,
            String secondaryType,
            String remark,
            long examCount
    ) {
    }

    public record RoundView(
            Long id,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            Integer examCount,
            String remark,
            long generatedCount
    ) {
    }

    public record RoundDetailView(RoundView round, List<ExamRowView> exams) {
    }

    public record RoundGenerateResult(int generatedCount, String message) {
    }

    public record LeaveAffectedExam(
            Long examId,
            String subject,
            LocalDate examDate,
            LocalTime startTime,
            LocalTime endTime,
            String classroomName,
            String roundName,
            Integer needCount,
            int assignedCount,
            boolean teacherAssigned
    ) {
    }

    public record LeaveImpact(
            int affectedExamCount,
            int conflictExamCount,
            List<LeaveAffectedExam> affectedExams
    ) {
    }

    public record LeaveView(
            Long id,
            Long teacherId,
            String teacherName,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String reason,
            int affectedExamCount,
            int conflictExamCount,
            boolean hasAssignedConflict
    ) {
    }

    public record LeaveSaveResult(LeaveView leave, LeaveImpact impact, String message) {
    }
}
