package com.eaio.iam.infrastructure.security;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

@Component
public class JwtKeyProvider {

    private final TreeMap<String, KeyPair> keys = new TreeMap<>();
    private final String activeKid;

    public JwtKeyProvider(Environment environment) {
        Map<String, String> encoded = new LinkedHashMap<>();
        System.getenv().forEach((name, value) -> {
            if (name.startsWith("EAIO_IAM_JWT_KEY_") && !name.endsWith("_CREATED_AT")) {
                String kid = name.substring("EAIO_IAM_JWT_KEY_".length()).toLowerCase().replace('_', '-');
                encoded.put(kid, value);
            }
        });
        String ids = environment.getProperty("eaio.iam.jwt.key-ids", "");
        for (String raw : ids.split(",")) {
            String kid = raw.trim();
            if (kid.isEmpty()) {
                continue;
            }
            String value = environment.getProperty("eaio.iam.jwt.keys." + kid);
            if (value == null) {
                value = environment.getProperty("eaio.iam.jwt.keys[" + kid + "]");
            }
            if (value != null && !value.isBlank()) {
                encoded.put(kid, value);
            }
        }
        String active = environment.getProperty("eaio.iam.jwt.active-kid", "");
        if (encoded.isEmpty()) {
            String dsUrl = environment.getProperty("spring.datasource.url", "");
            boolean allowEphemeral = Boolean.parseBoolean(environment.getProperty("eaio.iam.jwt.allow-ephemeral", "false"))
                    || dsUrl.isBlank();
            if (!allowEphemeral) {
                throw new IllegalStateException("缺少 JWT 签名密钥：通过环境变量 EAIO_IAM_JWT_KEY_<KID> 提供 PKCS#8 RSA 私钥");
            }
            keys.put("ephemeral", generate());
            this.activeKid = "ephemeral";
            return;
        }
        encoded.forEach((kid, value) -> keys.put(kid, parsePrivateKey(value)));
        if (!active.isBlank() && keys.containsKey(active)) {
            this.activeKid = active;
        } else {
            this.activeKid = keys.firstKey();
        }
    }

    public KeyPair activeKey() {
        return keys.get(activeKid);
    }

    public String activeKid() {
        return activeKid;
    }

    public KeyPair key(String kid) {
        return kid == null ? null : keys.get(kid);
    }

    public Map<String, KeyPair> allKeys() {
        return Map.copyOf(keys);
    }

    private static KeyPair parsePrivateKey(String raw) {
        try {
            String normalized = raw.trim().replace("\\n", "\n");
            String base64 = normalized
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s+", "");
            byte[] der = Base64.getDecoder().decode(base64);
            KeyFactory factory = KeyFactory.getInstance("RSA");
            PrivateKey privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(der));
            java.security.interfaces.RSAPrivateCrtKey crt = (java.security.interfaces.RSAPrivateCrtKey) privateKey;
            PublicKey publicKey = factory.generatePublic(new java.security.spec.RSAPublicKeySpec(
                    crt.getModulus(), crt.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (Exception ex) {
            throw new IllegalStateException("JWT 私钥解析失败（需 PKCS#8 RSA 私钥）", ex);
        }
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("生成 RSA 密钥失败", ex);
        }
    }
}
