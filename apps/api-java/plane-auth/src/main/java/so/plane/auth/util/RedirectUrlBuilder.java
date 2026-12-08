/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Mirrors Plane's get_safe_redirect_url(): rejects protocol-relative or external URLs and builds
 * clean redirect targets against baseUrl + nextPath + query parameters.
 */
public final class RedirectUrlBuilder {

    private RedirectUrlBuilder() {}

    public static String build(String baseUrl, String nextPath, Map<String, Object> params) {
        String cleanBase =
                (baseUrl == null || baseUrl.isBlank())
                        ? "http://localhost:3000"
                        : baseUrl.replaceAll("/+$", "");
        String safePath = sanitizePath(nextPath);
        StringBuilder sb = new StringBuilder(cleanBase);
        if (!safePath.isEmpty()) {
            if (!safePath.startsWith("/")) {
                sb.append('/');
            }
            sb.append(safePath);
        } else {
            sb.append('/');
        }
        if (params != null && !params.isEmpty()) {
            StringJoiner joiner = new StringJoiner("&");
            params.forEach(
                    (k, v) -> {
                        if (v != null) {
                            joiner.add(encode(k) + "=" + encode(String.valueOf(v)));
                        }
                    });
            if (joiner.length() > 0) {
                sb.append(sb.indexOf("?") >= 0 ? '&' : '?').append(joiner);
            }
        }
        return sb.toString();
    }

    private static String sanitizePath(String nextPath) {
        if (nextPath == null || nextPath.isBlank()) {
            return "";
        }
        String trimmed = nextPath.trim();
        // Prevent open redirects (http://, https://, //evil.com, backslashes)
        if (trimmed.startsWith("//")
                || trimmed.startsWith("http://")
                || trimmed.startsWith("https://")
                || trimmed.contains("\\")) {
            return "";
        }
        return trimmed;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
