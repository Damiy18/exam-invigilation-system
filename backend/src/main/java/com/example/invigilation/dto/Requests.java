package com.example.invigilation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class Requests {
    private Requests() {
    }

    public record TeacherRequest(String name, String dept, String phone, String title) {
    }

    public record ClassroomRequest(String name, Integer capacity, Integer needCount) {
    }

    public record RoundRequest(String name, LocalDate startDate, LocalDate endDate,
                               Integer examCount, String remark) {
    }

    public record ExamRequest(String subject, LocalDate examDate, LocalTime startTime, LocalTime endTime,
                              Long classroomId, String className, Integer needCount, Long roundId) {
    }

    public record LeaveRequest(Long teacherId, LocalDateTime startTime, LocalDateTime endTime, String reason) {
    }

    public record InvigilatorRequest(Long teacherId) {
    }
}
