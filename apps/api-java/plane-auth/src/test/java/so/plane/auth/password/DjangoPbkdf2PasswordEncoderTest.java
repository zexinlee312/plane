/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.password;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DjangoPbkdf2PasswordEncoderTest {

    private final DjangoPbkdf2PasswordEncoder encoder = new DjangoPbkdf2PasswordEncoder();

    @Test
    void matchesRealDjango52Pbkdf2Hash() {
        // Generated directly by Django 5.2 make_password('Pl@neDev!2026#Zx9', salt='PlaneTestSalt2026')
        String djangoHash =
                "pbkdf2_sha256$1000000$PlaneTestSalt2026$KBFdjkghvT1Y4l629nQnAhqmTGrpN0uzDUajahv91lA=";

        assertThat(encoder.matches("Pl@neDev!2026#Zx9", djangoHash)).isTrue();
        assertThat(encoder.matches("WrongPassword123!", djangoHash)).isFalse();
    }

    @Test
    void encodesAndVerifiesRoundTrip() {
        String encoded = encoder.encode("StrongPass#2026");

        assertThat(encoded).startsWith("pbkdf2_sha256$1000000$");
        assertThat(encoder.matches("StrongPass#2026", encoded)).isTrue();
        assertThat(encoder.matches("OtherPass#2026", encoded)).isFalse();
        assertThat(encoder.matches("StrongPass#2026", "!unusable")).isFalse();
    }
}
