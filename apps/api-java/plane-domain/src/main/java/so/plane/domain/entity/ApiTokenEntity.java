/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "api_tokens")
@SQLRestriction("deleted_at IS NULL")
public class ApiTokenEntity extends BaseAuditEntity {

    @Column(name = "token", nullable = false, unique = true, length = 255)
    private String token;

    @Column(name = "label", nullable = false, length = 255)
    private String label;

    @Column(name = "user_type", nullable = false)
    private short userType = 0;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description = "";

    @Column(name = "expired_at")
    private OffsetDateTime expiredAt;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(name = "last_used")
    private OffsetDateTime lastUsed;

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public short getUserType() { return userType; }
    public void setUserType(short userType) { this.userType = userType; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public OffsetDateTime getExpiredAt() { return expiredAt; }
    public void setExpiredAt(OffsetDateTime expiredAt) { this.expiredAt = expiredAt; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public OffsetDateTime getLastUsed() { return lastUsed; }
    public void setLastUsed(OffsetDateTime lastUsed) { this.lastUsed = lastUsed; }
}
