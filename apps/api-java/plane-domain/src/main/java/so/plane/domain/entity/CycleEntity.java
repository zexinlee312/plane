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
@Table(name = "cycles")
@SQLRestriction("deleted_at IS NULL")
public class CycleEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "owned_by_id", nullable = false)
    private UUID ownedById;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description = "";

    @Column(name = "start_date")
    private OffsetDateTime startDate;

    @Column(name = "end_date")
    private OffsetDateTime endDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "progress_snapshot", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> progressSnapshot = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    @Column(name = "timezone", nullable = false, length = 255)
    private String timezone = "UTC";

    @Column(name = "version", nullable = false)
    private int version = 1;

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "external_source", length = 255)
    private String externalSource;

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
    public OffsetDateTime getStartDate() { return startDate; }
    public void setStartDate(OffsetDateTime startDate) { this.startDate = startDate; }
    public OffsetDateTime getEndDate() { return endDate; }
    public void setEndDate(OffsetDateTime endDate) { this.endDate = endDate; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
    public Map<String, Object> getProgressSnapshot() { return progressSnapshot; }
    public void setProgressSnapshot(Map<String, Object> progressSnapshot) { this.progressSnapshot = progressSnapshot; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(OffsetDateTime archivedAt) { this.archivedAt = archivedAt; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getExternalSource() { return externalSource; }
    public void setExternalSource(String externalSource) { this.externalSource = externalSource; }
}
