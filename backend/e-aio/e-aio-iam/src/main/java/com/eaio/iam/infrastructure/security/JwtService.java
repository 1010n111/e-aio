package com.eaio.iam.infrastructure.security;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class JwtService {

    private static final String HEADER = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";

    private final KeyPair keyPair;
    private final long accessTtlSeconds;

    public JwtService(@Value("${eaio.iam.jwt.access-ttl-seconds:1800}") long accessTtlSeconds) {
        this.accessTtlSeconds = accessTtlSeconds;
        this.keyPair = generateKeyPair();
    }

    public String issue(long userId, Long orgId, String sid, int tokenVersion) {
        Instant now = Instant.now();
        String payload = "{\"sub\":" + userId + ",\"org_id\":" + (orgId == null ? "null" : orgId)
                + ",\"sid\":" + quote(sid) + ",\"ver\":" + tokenVersion
                + ",\"iat\":" + now.getEpochSecond()
                + ",\"exp\":" + now.plusSeconds(accessTtlSeconds).getEpochSecond() + "}";
        String signingInput = b64(HEADER.getBytes(StandardCharsets.UTF_8)) + "."
                + b64(payload.getBytes(StandardCharsets.UTF_8));
        try {
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(keyPair.getPrivate());
            signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + b64(signer.sign());
        } catch (Exception ex) {
            throw new IllegalStateException("JWT 签名失败", ex);
        }
    }

    public Claims verify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(publicKey());
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(Base64.getUrlDecoder().decode(parts[2]))) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Map<String, String> values = parseFlatJson(payload);
            long exp = Long.parseLong(values.getOrDefault("exp", "0"));
            if (Instant.now().getEpochSecond() >= exp) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            return new Claims(Long.parseLong(values.get("sub")),
                    values.get("org_id") == null || "null".equals(values.get("org_id"))
                            ? null : Long.parseLong(values.get("org_id")),
                    unquote(values.get("sid")),
                    Integer.parseInt(values.getOrDefault("ver", "0")));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(IamErrorCode.TOKEN_INVALID, ex);
        }
    }

    public long accessTtlSeconds() {
        return accessTtlSeconds;
    }

    private PublicKey publicKey() throws Exception {
        return KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(keyPair.getPublic().getEncoded()));
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("生成 RSA 密钥失败", ex);
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String unquote(String value) {
        if (value == null || value.length() < 2) {
            return value;
        }
        return value.substring(1, value.length() - 1);
    }

    private static Map<String, String> parseFlatJson(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        String body = json.trim();
        if (body.startsWith("{")) {
            body = body.substring(1);
        }
        if (body.endsWith("}")) {
            body = body.substring(0, body.length() - 1);
        }
        int index = 0;
        while (index < body.length()) {
            int colon = body.indexOf(':', index);
            if (colon < 0) {
                break;
            }
            String key = unquote(body.substring(index, colon).trim());
            int valueStart = colon + 1;
            while (valueStart < body.length() && body.charAt(valueStart) == ' ') {
                valueStart++;
            }
            int end;
            if (valueStart < body.length() && body.charAt(valueStart) == '"') {
                end = valueStart + 1;
                while (end < body.length()) {
                    char c = body.charAt(end);
                    if (c == '\\') {
                        end += 2;
                    } else if (c == '"') {
                        end++;
                        break;
                    } else {
                        end++;
                    }
                }
            } else {
                end = body.indexOf(',', valueStart);
                if (end < 0) {
                    end = body.length();
                }
            }
            result.put(key, body.substring(valueStart, end).trim());
            index = end;
            if (index < body.length() && body.charAt(index) == ',') {
                index++;
            }
        }
        return result;
    }

    public record Claims(long userId, Long orgId, String sessionId, int tokenVersion) {
    }
}
