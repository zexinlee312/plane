/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.password;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 100% wire-compatible PasswordEncoder for Django's default PBKDF2PasswordHasher format:
 * {@code pbkdf2_sha256$<iterations>$<salt>$<base64-hash>}.
 *
 * Allows existing Plane accounts created by Django to authenticate seamlessly in Java, and new
 * accounts created by Java to authenticate seamlessly in Django during strangler-fig migration.
 */
@Component
public class DjangoPbkdf2PasswordEncoder implements PasswordEncoder {

    private static final String ALGORITHM_PREFIX = "pbkdf2_sha256";
    // Matches Django 5.2 PBKDF2PasswordHasher.iterations
    private static final int DEFAULT_ITERATIONS = 1_000_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final String SALT_CHARS =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int DEFAULT_SALT_LENGTH = 22;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Override
    public String encode(CharSequence rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("rawPassword cannot be null");
        }
        String salt = generateSalt(DEFAULT_SALT_LENGTH);
        return encodeWithParams(rawPassword, salt, DEFAULT_ITERATIONS);
    }

    public String encodeWithParams(CharSequence rawPassword, String salt, int iterations) {
        byte[] hash = deriveKey(rawPassword.toString().toCharArray(), salt, iterations);
        String encodedHash = Base64.getEncoder().encodeToString(hash);
        return ALGORITHM_PREFIX + "$" + iterations + "$" + salt + "$" + encodedHash;
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        // Django marks unusable passwords with a leading '!'
        if (encodedPassword.startsWith("!")) {
            return false;
        }
        String[] parts = encodedPassword.split("\\$", 4);
        if (parts.length != 4 || !ALGORITHM_PREFIX.equals(parts[0])) {
            return false;
        }
        int iterations;
        try {
            iterations = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (iterations <= 0) {
            return false;
        }
        String salt = parts[2];
        byte[] expectedHash;
        try {
            expectedHash = Base64.getDecoder().decode(parts[3]);
        } catch (IllegalArgumentException e) {
            return false;
        }
        byte[] actualHash = deriveKey(rawPassword.toString().toCharArray(), salt, iterations);
        return MessageDigest.isEqual(actualHash, expectedHash);
    }

    private static byte[] deriveKey(char[] password, String salt, int iterations) {
        try {
            PBEKeySpec spec =
                    new PBEKeySpec(
                            password,
                            salt.getBytes(StandardCharsets.UTF_8),
                            iterations,
                            KEY_LENGTH_BITS);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 derivation failed", e);
        }
    }

    private static String generateSalt(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(SALT_CHARS.charAt(SECURE_RANDOM.nextInt(SALT_CHARS.length())));
        }
        return sb.toString();
    }
}
