package com.eaio.platform.domain.param;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.eaio.common.exception.SystemException;

public final class ParamValueCipher {

    public static final String PREFIX = "enc:v1:";

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int AES_KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ParamValueCipher() {
    }

    public static byte[] keyOf(String text) {
        if (text == null || text.isBlank()) {
            throw new SystemException("缺少参数加密主密钥 EAIO_PARAM_CRYPTO_KEY（SECRET 类参数无法读写）");
        }
        byte[] key = decodeKey(text.trim());
        if (key.length != AES_KEY_BYTES) {
            throw new SystemException("EAIO_PARAM_CRYPTO_KEY 必须是 32 字节（AES-256），当前 " + key.length + " 字节");
        }
        return key;
    }

    public static String encrypt(String plain, byte[] key) {
        if (plain == null) {
            return null;
        }
        byte[] iv = new byte[IV_LENGTH];
        RANDOM.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException e) {
            throw new SystemException("参数值加密失败（检查 JVM 是否为受限策略）", e);
        }
    }

    public static String decrypt(String stored, byte[] key) {
        if (stored == null || stored.isEmpty()) {
            return stored;
        }
        if (!stored.startsWith(PREFIX)) {
            throw new SystemException("SECRET 参数值不是本系统密文格式（缺 " + PREFIX + " 前缀），拒绝按明文返回");
        }
        byte[] payload = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
        if (payload.length <= IV_LENGTH) {
            throw new SystemException("SECRET 参数密文长度非法");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, payload, 0, IV_LENGTH));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new SystemException("参数值解密失败（密钥不匹配或密文被篡改）", e);
        }
    }

    public static String masked() {
        return "******";
    }

    private static byte[] decodeKey(String text) {
        byte[] fromBase64 = tryBase64(text);
        if (fromBase64 != null && fromBase64.length == AES_KEY_BYTES) {
            return fromBase64;
        }
        byte[] fromHex = tryHex(text);
        if (fromHex != null) {
            return fromHex;
        }
        if (fromBase64 != null) {
            return fromBase64;
        }
        throw new SystemException("EAIO_PARAM_CRYPTO_KEY 既不是 Base64 也不是十六进制");
    }

    private static byte[] tryBase64(String text) {
        try {
            return Base64.getDecoder().decode(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static byte[] tryHex(String text) {
        if (text.length() % 2 != 0) {
            return null;
        }
        byte[] bytes = new byte[text.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int high = Character.digit(text.charAt(i * 2), 16);
            int low = Character.digit(text.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            bytes[i] = (byte) ((high << 4) + low);
        }
        return bytes;
    }
}
