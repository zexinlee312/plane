/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import so.plane.auth.session.PlaneSessionService;
import so.plane.common.audit.CurrentUserContext;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.InstanceAdminRepository;
import so.plane.domain.repository.UserRepository;

@Component
public class PlaneSessionAuthenticationFilter extends OncePerRequestFilter {

    private final PlaneSessionService sessionService;
    private final UserRepository userRepository;
    private final InstanceAdminRepository instanceAdminRepository;

    public PlaneSessionAuthenticationFilter(
            PlaneSessionService sessionService,
            UserRepository userRepository,
            InstanceAdminRepository instanceAdminRepository) {
        this.sessionService = sessionService;
        this.userRepository = userRepository;
        this.instanceAdminRepository = instanceAdminRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                Optional<UUID> userIdOpt =
                        sessionService
                                .extractSessionKey(request)
                                .flatMap(sessionService::resolveUserId);
                if (userIdOpt.isPresent()) {
                    Optional<UserEntity> userOpt =
                            userRepository.findById(userIdOpt.get()).filter(UserEntity::isActive);
                    if (userOpt.isPresent()) {
                        UserEntity user = userOpt.get();
                        boolean isAdmin = instanceAdminRepository.existsByUserId(user.getId());
                        PlaneUserPrincipal principal = new PlaneUserPrincipal(user, isAdmin);
                        UsernamePasswordAuthenticationToken auth =
                                new UsernamePasswordAuthenticationToken(
                                        principal, null, principal.getAuthorities());
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                        CurrentUserContext.set(user.getId());
                    }
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            CurrentUserContext.clear();
        }
    }
}
