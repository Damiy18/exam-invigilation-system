package com.example.invigilation.dto;

public enum ExamStatus {
    DRAFT("待编辑"),
    UNASSIGNED("未安排"),
    ARRANGING("安排中"),
    FULL("已排满"),
    CONFLICT("存在异常"),
    OVER("超额安排");

    private final String label;

    ExamStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static ExamStatus parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ExamStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
