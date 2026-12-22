package com.eaio.platform.infrastructure.web;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

public final class FileDownloadHeaders {

    static final int MAX_FILENAME_LENGTH = 200;

    static final String FALLBACK_CONTENT_TYPE = MediaType.APPLICATION_OCTET_STREAM_VALUE;

    private FileDownloadHeaders() {
    }

    public static HttpHeaders of(String contentType, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_TYPE, safeContentType(contentType));
        headers.set(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(filename));
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set(HttpHeaders.CACHE_CONTROL, "private, no-store");
        return headers;
    }

    public static String contentDisposition(String filename) {
        String safe = sanitize(filename);
        return "attachment; filename=\"" + asciiFallback(safe) + "\"; filename*=UTF-8''" + percentEncode(safe);
    }

    static String sanitize(String filename) {
        String name = filename == null ? "" : filename;
        name = name.replace('\r', ' ').replace('\n', ' ')
                .replace('\u2028', ' ').replace('\u2029', ' ')
                .replace('"', '\'').replace('\\', '_')
                .trim();
        if (name.isEmpty()) {
            name = "download";
        }
        return name.length() > MAX_FILENAME_LENGTH ? name.substring(0, MAX_FILENAME_LENGTH) : name;
    }

    static String asciiFallback(String safeName) {
        StringBuilder builder = new StringBuilder(safeName.length());
        for (int i = 0; i < safeName.length(); i++) {
            char ch = safeName.charAt(i);
            builder.append(ch >= 0x20 && ch < 0x7F ? ch : '_');
        }
        return builder.toString();
    }

    static String percentEncode(String value) {
        StringBuilder builder = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int unsigned = b & 0xFF;
            if (isAttrChar(unsigned)) {
                builder.append((char) unsigned);
            } else {
                builder.append('%').append(String.format("%02X", unsigned));
            }
        }
        return builder.toString();
    }

    private static boolean isAttrChar(int ch) {
        if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) {
            return true;
        }
        return ch == '!' || ch == '#' || ch == '$' || ch == '&' || ch == '+' || ch == '-'
                || ch == '.' || ch == '^' || ch == '_' || ch == '`' || ch == '|' || ch == '~';
    }

    static String safeContentType(String contentType) {
        return contentType == null || contentType.isBlank() ? FALLBACK_CONTENT_TYPE : contentType.trim();
    }
}
