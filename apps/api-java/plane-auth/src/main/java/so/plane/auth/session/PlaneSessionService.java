/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.session;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import so.plane.domain.entity.SessionEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.SessionRepository;

/**
 * Manages Plane sessions in {@code public.sessions} with full compatibility for both Django-issued
 * and Java-issued cookies ({@code session-id} and {@code admin-session-id}).
 */
@Service
public class PlaneSessionService {

    private static final String KEY_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int SESSION_KEY_LENGTH = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SessionRepository sessionRepository;
    private final String appCookieName;
    private final String adminCookieName;
    private final long appCookieAgeSeconds;
    private final long adminCookieAgeSeconds;
    private final String cookieDomain;
    private final boolean cookieSecure;

    public PlaneSessionService(
            SessionRepository sessionRepository,
            @Value("${plane.session.cookie-name:session-id}") String appCookieName,
            @Value("${plane.session.admin-cookie-name:admin-session-id}") String adminCookieName,
            @Value("${plane.session.cookie-age-seconds:604800}") long appCookieAgeSeconds,
            @Value("${plane.session.admin-cookie-age-seconds:3600}") long adminCookieAgeSeconds,
            @Value("${plane.session.cookie-domain:}") String cookieDomain,
            @Value("${plane.urls.web-url:http://localhost:8000}") String webUrl,
            @Value("${plane.urls.app-base-url:http://localhost:3000}") String appBaseUrl) {
        this.sessionRepository = sessionRepository;
        this.appCookieName = appCookieName;
        this.adminCookieName = adminCookieName;
        this.appCookieAgeSeconds = appCookieAgeSeconds;
        this.adminCookieAgeSeconds = adminCookieAgeSeconds;
        this.cookieDomain = (cookieDomain == null || cookieDomain.isBlank()) ? null : cookieDomain;
        String effectiveUrl = (webUrl != null && !webUrl.isBlank()) ? webUrl : appBaseUrl;
        this.cookieSecure =
                effectiveUrl != null && effectiveUrl.trim().toLowerCase().startsWith("https://");
    }

    public String resolveCookieName(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return (uri != null && uri.contains("instances")) ? adminCookieName : appCookieName;
    }

    public Optional<String> extractSessionKey(HttpServletRequest request) {
        String targetCookie = resolveCookieName(request);
        return extractCookieValue(request, targetCookie);
    }

    public Optional<String> extractCookieValue(HttpServletRequest request, String cookieName) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue());
            }
        }
        return Optional.empty();
    }

    public Optional<UUID> resolveUserId(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) {
            return Optional.empty();
        }
        return sessionRepository
                .findBySessionKeyAndExpireDateAfter(sessionKey, OffsetDateTime.now(ZoneOffset.UTC))
                .map(SessionEntity::getUserId)
                .filter(uid -> uid != null && !uid.isBlank())
                .flatMap(PlaneSessionService::parseUuidSafely);
    }

    @Transactional
    public String createSession(
            UserEntity user,
            HttpServletRequest request,
            HttpServletResponse response,
            boolean isAdmin) {
        String sessionKey = generateUniqueSessionKey();
        long maxAge = isAdmin ? adminCookieAgeSeconds : appCookieAgeSeconds;
        OffsetDateTime expireDate = OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(maxAge);

        Map<String, Object> deviceInfo = new LinkedHashMap<>();
        deviceInfo.put("user_agent", request.getHeader("User-Agent"));
        deviceInfo.put("ip", extractClientIp(request));

        SessionEntity entity = new SessionEntity();
        entity.setSessionKey(sessionKey);
        entity.setUserId(user.getId().toString());
        entity.setExpireDate(expireDate);
        entity.setDeviceInfo(deviceInfo);
        entity.setSessionData("{}");
        sessionRepository.save(entity);

        String cookieName = isAdmin ? adminCookieName : appCookieName;
        ResponseCookie.ResponseCookieBuilder cookieBuilder =
                ResponseCookie.from(cookieName, sessionKey)
                        .httpOnly(true)
                        .secure(cookieSecure)
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(Duration.ofSeconds(maxAge));
        if (cookieDomain != null) {
            cookieBuilder.domain(cookieDomain);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookieBuilder.build().toString());
        return sessionKey;
    }

    @Transactional
    public void destroySession(
            HttpServletRequest request, HttpServletResponse response, boolean isAdmin) {
        String cookieName = isAdmin ? adminCookieName : appCookieName;
        extractCookieValue(request, cookieName)
                .ifPresent(key -> sessionRepository.deleteById(key));

        ResponseCookie.ResponseCookieBuilder cookieBuilder =
                ResponseCookie.from(cookieName, "")
                        .httpOnly(true)
                        .secure(cookieSecure)
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(Duration.ZERO);
        if (cookieDomain != null) {
            cookieBuilder.domain(cookieDomain);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookieBuilder.build().toString());
    }

    public static String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "";
    }

    private String generateUniqueSessionKey() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(SESSION_KEY_LENGTH);
            for (int i = 0; i < SESSION_KEY_LENGTH; i++) {
                sb.append(KEY_CHARS.charAt(SECURE_RANDOM.nextInt(KEY_CHARS.length())));
            }
            String key = sb.toString();
            if (!sessionRepository.existsById(key)) {
                return key;
            }
        }
        throw new IllegalStateException("Failed to generate unique session key");
    }

    private static Optional<UUID> parseUuidSafely(String raw) {
        try {
            return Optional.of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
