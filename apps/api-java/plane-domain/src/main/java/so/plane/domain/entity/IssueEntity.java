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
@Table(name = "issues")
@SQLRestriction("deleted_at IS NULL")
public class IssueEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "state_id")
    private UUID stateId;

    @Column(name = "estimate_point_id")
    private UUID estimatePointId;

    @Column(name = "type_id")
    private UUID typeId;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> descriptionJson = new LinkedHashMap<>();

    @Column(name = "description_html", nullable = false, columnDefinition = "text")
    private String descriptionHtml = "<p></p>";

    @Column(name = "description_stripped", columnDefinition = "text")
    private String descriptionStripped = "";

    @Column(name = "description_binary")
    private byte[] descriptionBinary;

    @Column(name = "priority", nullable = false, length = 30)
    private String priority = "none";

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "sequence_id", nullable = false)
    private int sequenceId = 1;

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "archived_at")
    private LocalDate archivedAt;

    @Column(name = "point")
    private Integer point;

    @Column(name = "is_draft", nullable = false)
    private boolean isDraft = false;

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "external_source", length = 255)
    private String externalSource;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
    public UUID getStateId() { return stateId; }
    public void setStateId(UUID stateId) { this.stateId = stateId; }
    public UUID getEstimatePointId() { return estimatePointId; }
    public void setEstimatePointId(UUID estimatePointId) { this.estimatePointId = estimatePointId; }
    public UUID getTypeId() { return typeId; }
    public void setTypeId(UUID typeId) { this.typeId = typeId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Map<String, Object> getDescriptionJson() { return descriptionJson; }
    public void setDescriptionJson(Map<String, Object> descriptionJson) { this.descriptionJson = descriptionJson; }
    public String getDescriptionHtml() { return descriptionHtml; }
    public void setDescriptionHtml(String descriptionHtml) { this.descriptionHtml = descriptionHtml; }
    public String getDescriptionStripped() { return descriptionStripped; }
    public void setDescriptionStripped(String descriptionStripped) { this.descriptionStripped = descriptionStripped; }
    public byte[] getDescriptionBinary() { return descriptionBinary; }
    public void setDescriptionBinary(byte[] descriptionBinary) { this.descriptionBinary = descriptionBinary; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getTargetDate() { return targetDate; }
    public void setTargetDate(LocalDate targetDate) { this.targetDate = targetDate; }
    public int getSequenceId() { return sequenceId; }
    public void setSequenceId(int sequenceId) { this.sequenceId = sequenceId; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
    public OffsetDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(OffsetDateTime completedAt) { this.completedAt = completedAt; }
    public LocalDate getArchivedAt() { return archivedAt; }
    public void setArchivedAt(LocalDate archivedAt) { this.archivedAt = archivedAt; }
    public Integer getPoint() { return point; }
    public void setPoint(Integer point) { this.point = point; }
    public boolean isDraft() { return isDraft; }
    public void setDraft(boolean draft) { isDraft = draft; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getExternalSource() { return externalSource; }
    public void setExternalSource(String externalSource) { this.externalSource = externalSource; }
}
