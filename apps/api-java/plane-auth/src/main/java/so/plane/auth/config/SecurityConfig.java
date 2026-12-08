/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.config;

import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import so.plane.auth.security.PlaneSessionAuthenticationFilter;

/**
 * Spring Security configuration wiring Plane's PostgreSQL-backed Session authentication filter,
 * CORS, and JSON 401/403 responses matching DRF.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value(
            "${plane.cors.allowed-origins:http://localhost:3000,http://localhost:3001,http://localhost:3002,http://localhost:3100}")
    private String allowedOriginsCsv;

    private final PlaneSessionAuthenticationFilter sessionAuthenticationFilter;
    private final so.plane.auth.security.ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;

    public SecurityConfig(
            PlaneSessionAuthenticationFilter sessionAuthenticationFilter,
            so.plane.auth.security.ApiKeyAuthenticationFilter apiKeyAuthenticationFilter) {
        this.sessionAuthenticationFilter = sessionAuthenticationFilter;
        this.apiKeyAuthenticationFilter = apiKeyAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        ex ->
                                ex.authenticationEntryPoint(
                                                (req, res, authEx) -> {
                                                    res.setStatus(
                                                            HttpServletResponse.SC_UNAUTHORIZED);
                                                    res.setContentType(
                                                            MediaType.APPLICATION_JSON_VALUE);
                                                    res.getWriter()
                                                            .write(
                                                                    "{\"detail\":\"Authentication credentials were not provided.\"}");
                                                })
                                        .accessDeniedHandler(
                                                (req, res, deniedEx) -> {
                                                    res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                                                    res.setContentType(
                                                            MediaType.APPLICATION_JSON_VALUE);
                                                    res.getWriter()
                                                            .write(
                                                                    "{\"detail\":\"You do not have permission to perform this action.\"}");
                                                }))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers(HttpMethod.OPTIONS, "/**")
                                        .permitAll()
                                        .requestMatchers(
                                                "/",
                                                "/robots.txt",
                                                "/actuator/health",
                                                "/actuator/info",
                                                "/api/schema",
                                                "/api/schema/**",
                                                "/swagger-ui/**",
                                                "/v3/api-docs/**")
                                        .permitAll()
                                        // Public authentication endpoints
                                        .requestMatchers(
                                                "/auth/get-csrf-token",
                                                "/auth/email-check",
                                                "/auth/sign-in",
                                                "/auth/sign-up",
                                                "/auth/sign-out",
                                                "/auth/magic-generate",
                                                "/auth/magic-sign-in",
                                                "/auth/magic-sign-up",
                                                "/auth/forgot-password",
                                                "/auth/reset-password/**",
                                                "/auth/spaces/**")
                                        .permitAll()
                                        // Public instance & session inspection endpoints
                                        .requestMatchers(HttpMethod.GET, "/api/instances")
                                        .permitAll()
                                        .requestMatchers(
                                                "/api/instances/admins/sign-in",
                                                "/api/instances/admins/sign-up",
                                                "/api/instances/admins/sign-up-screen-visited",
                                                "/api/instances/admins/session",
                                                "/api/users/session")
                                        .permitAll()
                                        // Public space endpoints (Phase 4)
                                        .requestMatchers("/api/public/**")
                                        .permitAll()
                                        .anyRequest()
                                        .authenticated())
                .addFilterBefore(
                        apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(
                        sessionAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins =
                Arrays.stream(allowedOriginsCsv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(
                List.of(
                        "Accept",
                        "Authorization",
                        "Content-Type",
                        "Origin",
                        "X-Requested-With",
                        "X-CSRFToken",
                        "X-API-Key"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
