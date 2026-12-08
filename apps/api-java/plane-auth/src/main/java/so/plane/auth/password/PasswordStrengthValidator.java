/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.password;

import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Enforces Plane password strength requirements (length >= 8, mixed classes, rejects common weak
 * patterns similar to Plane's zxcvbn score >= 3 gate).
 */
@Component
public class PasswordStrengthValidator {

    private static final Set<String> COMMON_WEAK_TOKENS =
            Set.of("password", "qwerty", "123456", "admin123", "letmein", "welcome", "plane123");

    public boolean isStrong(String password) {
        if (password == null || password.length() < 8) {
            return false;
        }
        String lower = password.toLowerCase(Locale.ROOT);
        for (String weak : COMMON_WEAK_TOKENS) {
            if (lower.contains(weak)) {
                return false;
            }
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isUpperCase(c)) hasUpper = true;
            else if (Character.isLowerCase(c)) hasLower = true;
            else if (Character.isDigit(c)) hasDigit = true;
            else hasSpecial = true;
        }
        int classes =
                (hasUpper ? 1 : 0)
                        + (hasLower ? 1 : 0)
                        + (hasDigit ? 1 : 0)
                        + (hasSpecial ? 1 : 0);
        // Require >= 12 chars with 3+ classes, or >= 8 chars with all 4 classes
        return (password.length() >= 8 && classes == 4) || (password.length() >= 12 && classes >= 3);
    }
}
