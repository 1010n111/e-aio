package com.eaio.platform.domain.file;

import java.util.Locale;

public final class FileNames {

    public static final int MAX_NAME_LENGTH = 255;

    public static final String NO_EXTENSION = "";

    private FileNames() {
    }

    public static String extensionOf(String fileName) {
        if (fileName == null) {
            return NO_EXTENSION;
        }
        String name = baseName(fileName);
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return NO_EXTENSION;
        }
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (ext.length() > 32 || !ext.chars().allMatch(FileNames::isSafeExtensionChar)) {
            return NO_EXTENSION;
        }
        return ext;
    }

    public static String baseName(String fileName) {
        if (fileName == null) {
            return NO_EXTENSION;
        }
        String name = fileName.replace('\r', ' ').replace('\n', ' ').trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        return name;
    }

    public static String normalizedOriginalName(String fileName) {
        String name = baseName(fileName);
        if (name.isEmpty()) {
            return "unnamed";
        }
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }

    private static boolean isSafeExtensionChar(int ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9');
    }
}
