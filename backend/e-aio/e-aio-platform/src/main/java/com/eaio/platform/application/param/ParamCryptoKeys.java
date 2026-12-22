package com.eaio.platform.application.param;

import java.security.SecureRandom;
import java.util.Base64;

import com.eaio.platform.domain.param.ParamValueCipher;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class ParamCryptoKeys {

    private static final String PROPERTY = "eaio.param.crypto-key";

    private final Environment environment;
    private volatile byte[] key;

    public ParamCryptoKeys(Environment environment) {
        this.environment = environment;
    }

    public byte[] key() {
        byte[] cached = key;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (key == null) {
                key = ParamValueCipher.keyOf(environment.getProperty(PROPERTY));
            }
            return key;
        }
    }

    public static String generate() {
        byte[] material = new byte[32];
        new SecureRandom().nextBytes(material);
        return Base64.getEncoder().encodeToString(material);
    }

    public static String propertyName() {
        return PROPERTY;
    }
}
