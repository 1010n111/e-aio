package com.eaio.platform.infrastructure.storage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Component
public class FilePresignTokenService {

    public static final String SECRET_ENV = "EAIO_FILE_PRESIGN_SECRET";

    public static final int MIN_SECRET_BYTES = 32;

    public static final int DEFAULT_EXPIRE_SECONDS = 300;

    public static final int MAX_EXPIRE_SECONDS = 604_800;

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final Logger log = LoggerFactory.getLogger(FilePresignTokenService.class);

    private final byte[] secret;

    public FilePresignTokenService(@Value("${" + SECRET_ENV + ":${eaio.file.presign-secret:}}") String secretValue) {
        this.secret = secretValue == null ? new byte[0] : secretValue.trim().getBytes(StandardCharsets.UTF_8);
    }

    @PostConstruct
    void warnIfSecretUnusable() {
        if (secret.length < MIN_SECRET_BYTES) {
            log.error("{} 未配置或长度不足 {} 字节（当前 {} 字节）：**全部预签名下载链接将被判无效**（20016）。"
                    + "请设置环境变量后重启，切勿使用短密钥", SECRET_ENV, MIN_SECRET_BYTES, secret.length);
        }
    }

    public boolean secretUsable() {
        return secret.length >= MIN_SECRET_BYTES;
    }

    public PresignedToken sign(long fileId, int expireSeconds) {
        if (!secretUsable()) {
            throw invalidSignature();
        }
        int ttl = normalizeTtl(expireSeconds);
        long exp = Instant.now().getEpochSecond() + ttl;
        return new PresignedToken(exp, hex(hmac(fileId, exp)));
    }

    public PresignVerification verify(long fileId, String exp, String sig) {
        if (!secretUsable()) {
            return PresignVerification.INVALID;
        }
        long expSeconds;
        try {
            expSeconds = Long.parseLong(exp == null ? "" : exp.trim());
        } catch (NumberFormatException e) {
            return PresignVerification.INVALID;
        }
        byte[] provided;
        try {
            provided = HexFormat.of().parseHex(sig == null ? "" : sig.trim());
        } catch (IllegalArgumentException e) {
            return PresignVerification.INVALID;
        }
        if (!MessageDigest.isEqual(hmac(fileId, expSeconds), provided)) {
            return PresignVerification.INVALID;
        }
        return expSeconds > Instant.now().getEpochSecond() ? PresignVerification.VALID : PresignVerification.EXPIRED;
    }

    public static BusinessException invalidSignature() {
        return new BusinessException(PlatformErrorCode.FILE_SIGNATURE_INVALID, "下载签名无效或已过期");
    }

    public static int normalizeTtl(int expireSeconds) {
        if (expireSeconds <= 0) {
            return DEFAULT_EXPIRE_SECONDS;
        }
        return Math.min(expireSeconds, MAX_EXPIRE_SECONDS);
    }

    private byte[] hmac(long fileId, long exp) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal((fileId + "|" + exp).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 不可用（JDK 算法被裁剪？）", e);
        }
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    public record PresignedToken(long exp, String sig) {
    }

    public enum PresignVerification {
        VALID,
        INVALID,
        EXPIRED
    }
}
