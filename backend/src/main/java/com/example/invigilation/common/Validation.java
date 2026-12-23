package com.example.invigilation.common;

public final class Validation {
    private Validation() {
    }

    public static String requireText(String value, String fieldLabel, int maxLength) {
        String text = trimToNull(value);
        if (text == null) {
            throw BusinessException.badRequest(fieldLabel + "不能为空");
        }
        if (text.length() > maxLength) {
            throw BusinessException.badRequest(fieldLabel + "不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    public static String optionalText(String value, String fieldLabel, int maxLength) {
        String text = trimToNull(value);
        if (text != null && text.length() > maxLength) {
            throw BusinessException.badRequest(fieldLabel + "不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    public static int requirePositive(Integer value, String fieldLabel) {
        if (value == null || value <= 0) {
            throw BusinessException.badRequest(fieldLabel + "必须大于零");
        }
        return value;
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    public static int page(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    public static int size(Integer size) {
        if (size == null || size < 1) {
            return 10;
        }
        return Math.min(size, 200);
    }
}
