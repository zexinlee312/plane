/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "user_favorites")
@SQLRestriction("deleted_at IS NULL")
public class UserFavoriteEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "entity_type", nullable = false, length = 100)
    private String entityType;

    @Column(name = "entity_identifier")
    private UUID entityIdentifier;

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "is_folder", nullable = false)
    private boolean isFolder = false;

    @Column(name = "sequence", nullable = false)
    private double sequence = 65535.0;

    @Column(name = "parent_id")
    private UUID parentId;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public UUID getEntityIdentifier() { return entityIdentifier; }
    public void setEntityIdentifier(UUID entityIdentifier) { this.entityIdentifier = entityIdentifier; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isFolder() { return isFolder; }
    public void setFolder(boolean folder) { isFolder = folder; }
    public double getSequence() { return sequence; }
    public void setSequence(double sequence) { this.sequence = sequence; }
    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
}
