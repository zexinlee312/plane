/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "modules")
@SQLRestriction("deleted_at IS NULL")
public class ModuleEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "lead_id")
    private UUID leadId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_text", columnDefinition = "jsonb")
    private Object descriptionText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_html", columnDefinition = "jsonb")
    private Object descriptionHtml;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "backlog";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "external_source", length = 255)
    private String externalSource;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getLeadId() { return leadId; }
    public void setLeadId(UUID leadId) { this.leadId = leadId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Object getDescriptionText() { return descriptionText; }
    public void setDescriptionText(Object descriptionText) { this.descriptionText = descriptionText; }
    public Object getDescriptionHtml() { return descriptionHtml; }
    public void setDescriptionHtml(Object descriptionHtml) { this.descriptionHtml = descriptionHtml; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getTargetDate() { return targetDate; }
    public void setTargetDate(LocalDate targetDate) { this.targetDate = targetDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(OffsetDateTime archivedAt) { this.archivedAt = archivedAt; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getExternalSource() { return externalSource; }
    public void setExternalSource(String externalSource) { this.externalSource = externalSource; }
}
