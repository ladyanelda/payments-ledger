package com.anelda.ledger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class PaystackSignatureVerifier {

    private final String secretKey;

    public PaystackSignatureVerifier(@Value("${paystack.secret-key}") String secretKey) {
        this.secretKey = secretKey;
    }

    public boolean isValid(String rawBody, String signature) {
        if (secretKey == null || secretKey.isBlank() || signature == null) {
            return false;
        }
        String expected = sign(rawBody, secretKey);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            signature.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    public static String sign(String body, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not compute signature", e);
        }
    }
}
