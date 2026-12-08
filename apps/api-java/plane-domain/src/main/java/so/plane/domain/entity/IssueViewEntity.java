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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "issue_views")
@SQLRestriction("deleted_at IS NULL")
public class IssueViewEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "owned_by_id", nullable = false)
    private UUID ownedById;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "query", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> query = new LinkedHashMap<>();

    @Column(name = "access", nullable = false)
    private short access = 1;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "filters", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> filters = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "display_filters", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> displayFilters = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "display_properties", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> displayProperties = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "rich_filters", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> richFilters = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    @Column(name = "is_locked", nullable = false)
    private boolean isLocked = false;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getOwnedById() { return ownedById; }
    public void setOwnedById(UUID ownedById) { this.ownedById = ownedById; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Map<String, Object> getQuery() { return query; }
    public void setQuery(Map<String, Object> query) { this.query = query; }
    public short getAccess() { return access; }
    public void setAccess(short access) { this.access = access; }
    public Map<String, Object> getFilters() { return filters; }
    public void setFilters(Map<String, Object> filters) { this.filters = filters; }
    public Map<String, Object> getDisplayFilters() { return displayFilters; }
    public void setDisplayFilters(Map<String, Object> displayFilters) { this.displayFilters = displayFilters; }
    public Map<String, Object> getDisplayProperties() { return displayProperties; }
    public void setDisplayProperties(Map<String, Object> displayProperties) { this.displayProperties = displayProperties; }
    public Map<String, Object> getRichFilters() { return richFilters; }
    public void setRichFilters(Map<String, Object> richFilters) { this.richFilters = richFilters; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
    public boolean isLocked() { return isLocked; }
    public void setLocked(boolean locked) { isLocked = locked; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(OffsetDateTime archivedAt) { this.archivedAt = archivedAt; }
}
