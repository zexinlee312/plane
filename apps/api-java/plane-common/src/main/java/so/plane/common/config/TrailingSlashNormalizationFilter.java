/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Strips trailing slashes on non-root API paths internally so controllers defined without trailing
 * slashes match both `/api/users/me` and `/api/users/me/` seamlessly (Django APPEND_SLASH parity
 * without breaking POST/PATCH/DELETE via 301 redirects).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TrailingSlashNormalizationFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri != null && uri.length() > 1 && uri.endsWith("/")) {
            String normalizedUri = uri.substring(0, uri.length() - 1);
            String servletPath = request.getServletPath();
            String normalizedServletPath =
                    (servletPath != null && servletPath.length() > 1 && servletPath.endsWith("/"))
                            ? servletPath.substring(0, servletPath.length() - 1)
                            : servletPath;
            HttpServletRequest wrapped =
                    new HttpServletRequestWrapper(request) {
                        @Override
                        public String getRequestURI() {
                            return normalizedUri;
                        }

                        @Override
                        public String getServletPath() {
                            return normalizedServletPath;
                        }
                    };
            filterChain.doFilter(wrapped, response);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
