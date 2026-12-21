package com.eaio.audit.domain;

import com.eaio.common.exception.SystemException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

public final class ChainHasher {
    public static final String GENESIS = "0".repeat(64);
    public static final String ALGO_SHA256 = "SHA-256";

    private ChainHasher() {
    }

    public static String rowHash(List<Map.Entry<String, Object>> fields, String prevHash) {
        String canonical = CanonicalJson.write(fields);
        return hashCanonical(canonical, prevHash);
    }

    public static String hashCanonical(String canonical, String prevHash) {
        MessageDigest digest = sha256();
        digest.update(canonical.getBytes(StandardCharsets.UTF_8));
        digest.update(prevHash.getBytes(StandardCharsets.US_ASCII));
        return HexFormat.of().formatHex(digest.digest());
    }

    public static String sha256Hex(String text) {
        return HexFormat.of().formatHex(sha256().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    public static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new SystemException("JDK 缺少 SHA-256", ex);
        }
    }
}
