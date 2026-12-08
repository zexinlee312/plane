/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.security;

import java.util.Locale;
import java.util.Set;

/**
 * Ports Plane's INLINE_SAFE_MIME_TYPES policy (only safe raster images may be served inline;
 * SVG, HTML, and all other file types must use Content-Disposition: attachment).
 */
public final class AttachmentMimePolicy {

    public static final Set<String> INLINE_SAFE_MIME_TYPES =
            Set.of("image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp");

    private AttachmentMimePolicy() {}

    public static boolean isInlineSafe(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return false;
        }
        String normalized = mimeType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return INLINE_SAFE_MIME_TYPES.contains(normalized);
    }

    public static String contentDispositionFor(String mimeType, boolean inlineRequested) {
        return (inlineRequested && isInlineSafe(mimeType)) ? "inline" : "attachment";
    }
}
