package com.example.invigilation.common;

import java.time.LocalDateTime;

public record ApiError(
        int status,
        String code,
        String message,
        Object details,
        LocalDateTime timestamp
) {
    public static ApiError of(int status, String code, String message, Object details) {
        return new ApiError(status, code, message, details, LocalDateTime.now());
    }
}
