package com.peraerp.identity.auth;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.apache.commons.codec.binary.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

@Component
class FactorKeys {
    private final SecureRandom rng = new SecureRandom();
    private final SecretKeySpec key;
    private static final Base32 BASE32 = new Base32();

    FactorKeys(@Value("${PERA_MFA_KEY}") String encoded) {
        byte[] raw = Base64.getDecoder().decode(encoded);
        if (raw.length < 32) throw new IllegalArgumentException("PERA_MFA_KEY requiere 32 bytes aleatorios");
        key = new SecretKeySpec(raw,0,32,"AES");
    }

    String random(int size) {
        byte[] bytes = new byte[size];
        rng.nextBytes(bytes);
        return BASE32.encodeToString(bytes);
    }

    String encrypt(UUID user, String secret) {
        byte[] iv = new byte[12];
        rng.nextBytes(iv);
        return Base64.getEncoder().encodeToString(iv) + "." + Base64.getEncoder().encodeToString(
                transform(user,Cipher.ENCRYPT_MODE,iv,secret.getBytes(StandardCharsets.US_ASCII)));
    }

    private byte[] transform(UUID user, int mode, byte[] iv, byte[] data) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,key,new GCMParameterSpec(128,iv));
            cipher.updateAAD(user.toString().getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("No se pudo procesar el segundo factor",error);
        }
    }

    long match(UUID user, String encrypted, String code, Instant now) {
        if (code == null || !code.matches("[0-9]{6}")) return -1;
        var decoder = Base64.getDecoder();
        byte[] secret = transform(user,Cipher.DECRYPT_MODE,decoder.decode(encrypted.substring(0,16)),
                decoder.decode(encrypted.substring(17)));
        var generator = new TimeBasedOneTimePasswordGenerator();
        var otpKey = new SecretKeySpec(BASE32.decode(secret),generator.getAlgorithm());
        long step = now.getEpochSecond()/30;
        try {
            for (long n=step-1; n<=step+1; n++) {
                String expected = generator.generateOneTimePasswordString(otpKey,Instant.ofEpochSecond(n*30),Locale.ROOT);
                if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                        code.getBytes(StandardCharsets.US_ASCII))) return n;
            }
            return -1;
        } catch (InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }
}
