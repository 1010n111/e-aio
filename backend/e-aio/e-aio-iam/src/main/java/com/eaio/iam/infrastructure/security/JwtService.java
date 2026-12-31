package com.eaio.iam.infrastructure.security;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.IamErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class JwtService {

    private final JwtKeyProvider keyProvider;
    private final long accessTtlSeconds;
    private final String issuer;
    private final String audience;
    private final long clockSkewSeconds;

    public JwtService(JwtKeyProvider keyProvider,
                      @Value("${eaio.iam.jwt.access-ttl:30m}") Duration accessTtl,
                      @Value("${eaio.iam.jwt.issuer:http://localhost:8080}") String issuer,
                      @Value("${eaio.iam.jwt.audience:e-aio-api}") String audience,
                      @Value("${eaio.iam.jwt.clock-skew:60s}") Duration clockSkewDuration) {
        this.keyProvider = keyProvider;
        this.accessTtlSeconds = accessTtl.toSeconds();
        this.issuer = issuer;
        this.audience = audience;
        this.clockSkewSeconds = clockSkewDuration.toSeconds();
    }

    public String issue(long userId, Long orgId, String sid, int tokenVersion) {
        return issue(userId, orgId, sid, tokenVersion, null, List.of("pwd"), "access", "openid profile");
    }

    public String issue(long userId, Long orgId, String sid, int tokenVersion, String orgPath,
                        List<String> amr, String typ, String scope) {
        return issue(userId, orgId, sid, tokenVersion, orgPath, amr, typ, scope, null);
    }

    public String issue(long userId, Long orgId, String sid, int tokenVersion, String orgPath,
                        List<String> amr, String typ, String scope, Map<String, Object> extraClaims) {
        Instant now = Instant.now();
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "RS256");
        header.put("typ", "JWT");
        header.put("kid", keyProvider.activeKid());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", issuer);
        payload.put("sub", String.valueOf(userId));
        payload.put("aud", audience);
        payload.put("jti", UUID.randomUUID().toString());
        payload.put("sid", sid);
        payload.put("org_id", orgId);
        payload.put("ver", tokenVersion);
        payload.put("tv", tokenVersion);
        payload.put("typ", typ == null ? "access" : typ);
        payload.put("amr", amr == null || amr.isEmpty() ? List.of("pwd") : amr);
        payload.put("scope", scope == null ? "openid profile" : scope);
        if (orgPath != null) {
            payload.put("org_path", orgPath);
        }
        if (extraClaims != null) {
            payload.putAll(extraClaims);
        }
        long iat = now.getEpochSecond();
        payload.put("iat", iat);
        payload.put("nbf", iat);
        payload.put("exp", iat + accessTtlSeconds);
        String signingInput = b64(JsonUtils.toJson(header).getBytes(StandardCharsets.UTF_8)) + "."
                + b64(JsonUtils.toJson(payload).getBytes(StandardCharsets.UTF_8));
        try {
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(keyProvider.activeKey().getPrivate());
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
            Map<String, Object> header = JsonUtils.toMap(new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8));
            if (header == null || !"RS256".equals(header.get("alg"))) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            String kid = header.get("kid") == null ? null : String.valueOf(header.get("kid"));
            KeyPair key = keyProvider.key(kid);
            if (key == null) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key.getPublic());
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(Base64.getUrlDecoder().decode(parts[2]))) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            Map<String, Object> payload = JsonUtils.toMap(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
            if (payload == null) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            long exp = number(payload.get("exp"));
            long now = Instant.now().getEpochSecond();
            if (now >= exp + clockSkewSeconds) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            long nbf = number(payload.get("nbf"));
            if (nbf > 0 && now + clockSkewSeconds < nbf) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            if (!issuer.equals(stringValue(payload.get("iss")))) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            Object aud = payload.get("aud");
            if (aud instanceof String s && !audience.equals(s)
                    || aud instanceof List<?> list && !list.contains(audience)) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            if (!"access".equals(stringValue(payload.get("typ")))) {
                throw new BusinessException(IamErrorCode.TOKEN_INVALID);
            }
            Object orgValue = payload.get("org_id");
            Long orgId = orgValue == null || "null".equals(String.valueOf(orgValue))
                    ? null : Long.parseLong(String.valueOf(orgValue));
            List<String> amr = payload.get("amr") instanceof List<?> list
                    ? list.stream().map(String::valueOf).toList() : List.of();
            return new Claims(Long.parseLong(stringValue(payload.get("sub"))), orgId,
                    stringValue(payload.get("sid")),
                    (int) number(payload.get("tv") != null ? payload.get("tv") : payload.get("ver")),
                    stringValue(payload.get("iss")), stringValue(payload.get("jti")),
                    stringValue(payload.get("typ")), stringValue(payload.get("org_path")),
                    amr, number(payload.get("iat")), exp,
                    payload.get("scope") == null ? "openid profile" : String.valueOf(payload.get("scope")));
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(IamErrorCode.TOKEN_INVALID, ex);
        }
    }

    public Map<String, Object> jwks() {
        Map<String, Object> body = new LinkedHashMap<>();
        List<Map<String, Object>> list = new java.util.ArrayList<>();
        keyProvider.allKeys().forEach((kid, pair) -> {
            RSAPublicKey pub = (RSAPublicKey) pair.getPublic();
            Map<String, Object> jwk = new LinkedHashMap<>();
            jwk.put("kty", "RSA");
            jwk.put("use", "sig");
            jwk.put("alg", "RS256");
            jwk.put("kid", kid);
            jwk.put("n", b64(unsigned(pub.getModulus())));
            jwk.put("e", b64(unsigned(pub.getPublicExponent())));
            list.add(jwk);
        });
        body.put("keys", list);
        return body;
    }

    public long accessTtlSeconds() {
        return accessTtlSeconds;
    }

    public String issuer() {
        return issuer;
    }

    public String audience() {
        return audience;
    }

    public List<String> activeKids() {
        return List.of(keyProvider.activeKid());
    }

    private static byte[] unsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            return Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return bytes;
    }

    private static long number(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value == null) {
            return 0;
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record Claims(long userId, Long orgId, String sessionId, int tokenVersion,
                         String issuer, String jwtId, String tokenType, String orgPath,
                         List<String> amr, long issuedAt, long expiresAt, String scope) {
        public Claims(long userId, Long orgId, String sessionId, int tokenVersion) {
            this(userId, orgId, sessionId, tokenVersion, null, null, "access", null, List.of(), 0, 0, null);
        }
    }
}
