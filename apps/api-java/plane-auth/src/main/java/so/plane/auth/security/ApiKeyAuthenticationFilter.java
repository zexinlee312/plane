/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import so.plane.auth.session.PlaneSessionService;
import so.plane.common.audit.CurrentUserContext;
import so.plane.domain.entity.ApiTokenEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.ApiTokenRepository;
import so.plane.domain.repository.InstanceAdminRepository;
import so.plane.domain.repository.UserRepository;

/**
 * Authenticates external REST API v1 requests carrying the {@code X-API-Key} header, enforces
 * per-token Bucket4j rate limiting (default 60/minute), and writes {@code api_activity_logs}.
 */
@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiTokenRepository apiTokenRepository;
    private final UserRepository userRepository;
    private final InstanceAdminRepository instanceAdminRepository;
    private final DSLContext dsl;
    private final int requestsPerMinute;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public ApiKeyAuthenticationFilter(
            ApiTokenRepository apiTokenRepository,
            UserRepository userRepository,
            InstanceAdminRepository instanceAdminRepository,
            DSLContext dsl,
            @Value("${plane.security.api-key-rpm:60}") int requestsPerMinute) {
        this.apiTokenRepository = apiTokenRepository;
        this.userRepository = userRepository;
        this.instanceAdminRepository = instanceAdminRepository;
        this.dsl = dsl;
        this.requestsPerMinute = Math.max(1, requestsPerMinute);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String apiKey = request.getHeader("X-API-Key");
        if (apiKey == null || apiKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<ApiTokenEntity> tokenOpt = apiTokenRepository.findByTokenAndIsActiveTrue(apiKey.trim());
        if (tokenOpt.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Invalid API key\"}");
            return;
        }
        ApiTokenEntity token = tokenOpt.get();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (token.getExpiredAt() != null && token.getExpiredAt().isBefore(now)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"API key has expired\"}");
            return;
        }

        Bucket bucket =
                buckets.computeIfAbsent(
                        token.getId().toString(),
                        k ->
                                Bucket.builder()
                                        .addLimit(
                                                Bandwidth.simple(
                                                        requestsPerMinute, Duration.ofMinutes(1)))
                                        .build());
        if (!bucket.tryConsume(1)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"API rate limit exceeded\"}");
            return;
        }

        Optional<UserEntity> userOpt =
                userRepository.findById(token.getUserId()).filter(UserEntity::isActive);
        if (userOpt.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"User associated with API key is inactive\"}");
            return;
        }

        UserEntity user = userOpt.get();
        boolean isAdmin = instanceAdminRepository.existsByUserId(user.getId());
        PlaneUserPrincipal principal = new PlaneUserPrincipal(user, isAdmin);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);
        CurrentUserContext.set(user.getId());

        try {
            filterChain.doFilter(request, response);
        } finally {
            CurrentUserContext.clear();
            recordApiAudit(token, user.getId(), request, response.getStatus());
        }
    }

    private void recordApiAudit(
            ApiTokenEntity token, UUID userId, HttpServletRequest request, int statusCode) {
        try {
            dsl.execute(
                    "UPDATE public.api_tokens SET last_used = NOW(), updated_at = NOW() WHERE id = ?",
                    token.getId());
            String path = request.getRequestURI();
            if (path != null && path.length() > 255) {
                path = path.substring(0, 255);
            }
            String ua = request.getHeader("User-Agent");
            if (ua != null && ua.length() > 512) {
                ua = ua.substring(0, 512);
            }
            String ip = PlaneSessionService.extractClientIp(request);
            dsl.execute(
                    "INSERT INTO public.api_activity_logs "
                            + "(id, created_at, updated_at, token_identifier, path, method, query_params, "
                            + "response_code, ip_address, user_agent, created_by_id, updated_by_id) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, NULLIF(?, '')::inet, ?, ?, ?)",
                    UUID.randomUUID(),
                    token.getId().toString(),
                    path != null ? path : "/",
                    request.getMethod(),
                    request.getQueryString(),
                    statusCode,
                    ip,
                    ua,
                    userId,
                    userId);
        } catch (Exception ignored) {
            // Audit log failures must never break API responses
        }
    }
}
