/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AttachmentMimePolicyTest {

    @Test
    void allowsOnlySafeRasterImagesInline() {
        assertThat(AttachmentMimePolicy.isInlineSafe("image/png")).isTrue();
        assertThat(AttachmentMimePolicy.isInlineSafe("image/jpeg; charset=utf-8")).isTrue();
        assertThat(AttachmentMimePolicy.isInlineSafe("image/webp")).isTrue();

        assertThat(AttachmentMimePolicy.isInlineSafe("image/svg+xml")).isFalse();
        assertThat(AttachmentMimePolicy.isInlineSafe("text/html")).isFalse();
        assertThat(AttachmentMimePolicy.isInlineSafe("application/pdf")).isFalse();
    }

    @Test
    void computesContentDispositionSafely() {
        assertThat(AttachmentMimePolicy.contentDispositionFor("image/png", true))
                .isEqualTo("inline");
        assertThat(AttachmentMimePolicy.contentDispositionFor("image/png", false))
                .isEqualTo("attachment");
        assertThat(AttachmentMimePolicy.contentDispositionFor("image/svg+xml", true))
                .isEqualTo("attachment");
    }
}
