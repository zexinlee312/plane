/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "project_members")
@SQLRestriction("deleted_at IS NULL")
public class ProjectMemberEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "member_id")
    private UUID memberId;

    @Column(name = "comment", columnDefinition = "text")
    private String comment;

    @Column(name = "role", nullable = false)
    private short role = 15;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> defaultProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "preferences", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> preferences = new LinkedHashMap<>();

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getMemberId() { return memberId; }
    public void setMemberId(UUID memberId) { this.memberId = memberId; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public short getRole() { return role; }
    public void setRole(short role) { this.role = role; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
    public Map<String, Object> getDefaultProps() { return defaultProps; }
    public void setDefaultProps(Map<String, Object> defaultProps) { this.defaultProps = defaultProps; }
    public Map<String, Object> getPreferences() { return preferences; }
    public void setPreferences(Map<String, Object> preferences) { this.preferences = preferences; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
