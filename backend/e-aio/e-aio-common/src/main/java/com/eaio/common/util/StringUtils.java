package com.eaio.common.util;

public final class StringUtils {

    private StringUtils() {
    }

    public static boolean isBlank(CharSequence value) {
        if (value == null) {
            return true;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isWhitespace(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static boolean isNotBlank(CharSequence value) {
        return !isBlank(value);
    }

    public static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        if (maxLength < 1) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        if (maxLength <= ELLIPSIS.length()) {
            return ELLIPSIS.substring(0, maxLength);
        }
        return value.substring(0, maxLength - ELLIPSIS.length()) + ELLIPSIS;
    }

    public static String mask(String value, SensitiveType type) {
        return SensitiveUtils.mask(value, type);
    }

    private static final String ELLIPSIS = "...";
}
