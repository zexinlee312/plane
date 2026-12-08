/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import so.plane.domain.entity.UserEntity;

public class PlaneUserPrincipal implements UserDetails {

    private final UUID userId;
    private final String email;
    private final String username;
    private final boolean active;
    private final boolean instanceAdmin;
    private final List<GrantedAuthority> authorities;

    public PlaneUserPrincipal(UserEntity user, boolean instanceAdmin) {
        this.userId = user.getId();
        this.email = user.getEmail();
        this.username = user.getUsername();
        this.active = user.isActive();
        this.instanceAdmin = instanceAdmin;
        List<GrantedAuthority> auths = new ArrayList<>();
        auths.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (instanceAdmin) {
            auths.add(new SimpleGrantedAuthority("ROLE_INSTANCE_ADMIN"));
        }
        if (user.isSuperuser()) {
            auths.add(new SimpleGrantedAuthority("ROLE_SUPERUSER"));
        }
        this.authorities = List.copyOf(auths);
    }

    public UUID getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public boolean isInstanceAdmin() {
        return instanceAdmin;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return "";
    }

    @Override
    public String getUsername() {
        return email != null ? email : username;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
