package com.eaio.common.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.function.Function;

public final class CryptUtils {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final SecretKeySpec FALLBACK_KEY = generateKey();
    private static final String PREFIX = "v1";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private CryptUtils() {
    }

    public static boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX + ":") && value.split(":", -1).length == 4;
    }

    public static String encrypt(String plaintext) {
        return encrypt(plaintext, "v1");
    }

    public static String encrypt(String plaintext, String kid) {
        return encrypt(plaintext, kid, resolveKey(kid));
    }

    /**
     * 未配置环境变量时退回进程级临时密钥：本机可运行，但重启后旧密文失效。
     * ponytail: 开发环境兜底；生产启用前必须配置 EAIO_IAM_FIELD_KEY_<KID> 并改为启动失败。
     */
    public static String encryptWithConfiguredKey(String plaintext, String kid) {
        SecretKeySpec key;
        try {
            key = resolveKey(kid);
        } catch (IllegalStateException ex) {
            key = fallbackKey();
        }
        return encrypt(plaintext, kid, key);
    }

    public static String decryptWithConfiguredKey(String ciphertext) {
        return decrypt(ciphertext, kid -> {
            try {
                return resolveKey(kid);
            } catch (IllegalStateException ex) {
                return fallbackKey();
            }
        });
    }

    public static String encrypt(String plaintext, String kid, SecretKeySpec key) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return PREFIX + ":" + kid + ":" + Base64.getEncoder().encodeToString(iv)
                    + ":" + Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception ex) {
            throw new IllegalStateException("字段加密失败", ex);
        }
    }

    public static String decrypt(String ciphertext) {
        return decrypt(ciphertext, CryptUtils::resolveKey);
    }

    public static String decrypt(String ciphertext, Function<String, SecretKeySpec> keys) {
        if (ciphertext == null) {
            return null;
        }
        String[] parts = ciphertext.split(":", -1);
        if (parts.length != 4 || !PREFIX.equals(parts[0])) {
            throw new IllegalStateException("字段密文格式非法");
        }
        try {
            SecretKeySpec key = keys.apply(parts[1]);
            if (key == null) {
                throw new IllegalStateException("字段加密密钥缺失");
            }
            byte[] iv = Base64.getDecoder().decode(parts[2]);
            byte[] encrypted = Base64.getDecoder().decode(parts[3]);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("字段解密失败", ex);
        }
    }

    public static SecretKeySpec resolveKey(String kid) {
        if (kid == null || !kid.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalStateException("字段加密密钥标识非法");
        }
        String envName = "EAIO_IAM_FIELD_KEY_" + kid.toUpperCase().replace('-', '_');
        String raw = System.getenv(envName);
        if (raw == null || raw.isBlank()) {
            raw = System.getProperty("eaio.iam.field.key." + kid);
        }
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("缺少字段加密密钥：环境变量 " + envName + "（32 字节 Base64）");
        }
        return decodeKey(raw);
    }

    public static SecretKeySpec generateKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return new SecretKeySpec(bytes, "AES");
    }

    /**
     * 本地未配置字段密钥时的进程级临时密钥；重启后旧密文不可解，仅用于无密钥开发环境。
     */
    public static SecretKeySpec fallbackKey() {
        return FALLBACK_KEY;
    }

    public static SecretKeySpec decodeKey(String raw) {
        try {
            byte[] bytes = Base64.getDecoder().decode(raw.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("字段加密密钥必须为 32 字节 Base64");
            }
            return new SecretKeySpec(bytes, "AES");
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("字段加密密钥必须为 32 字节 Base64", ex);
        }
    }
}
