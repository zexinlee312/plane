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
@Table(name = "estimate_points")
@SQLRestriction("deleted_at IS NULL")
public class EstimatePointEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "estimate_id", nullable = false)
    private UUID estimateId;

    @Column(name = "key", nullable = false)
    private int key;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description = "";

    @Column(name = "value", nullable = false, length = 255)
    private String value;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getEstimateId() { return estimateId; }
    public void setEstimateId(UUID estimateId) { this.estimateId = estimateId; }
    public int getKey() { return key; }
    public void setKey(int key) { this.key = key; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}
