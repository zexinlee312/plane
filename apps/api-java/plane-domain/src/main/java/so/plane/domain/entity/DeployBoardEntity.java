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
@Table(name = "deploy_boards")
@SQLRestriction("deleted_at IS NULL")
public class DeployBoardEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "entity_identifier")
    private UUID entityIdentifier;

    @Column(name = "entity_name", length = 30)
    private String entityName = "project";

    @Column(name = "anchor", nullable = false, length = 255)
    private String anchor;

    @Column(name = "is_comments_enabled", nullable = false)
    private boolean isCommentsEnabled = false;

    @Column(name = "is_reactions_enabled", nullable = false)
    private boolean isReactionsEnabled = false;

    @Column(name = "is_votes_enabled", nullable = false)
    private boolean isVotesEnabled = false;

    @Column(name = "is_activity_enabled", nullable = false)
    private boolean isActivityEnabled = false;

    @Column(name = "is_disabled", nullable = false)
    private boolean isDisabled = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getEntityIdentifier() { return entityIdentifier; }
    public void setEntityIdentifier(UUID entityIdentifier) { this.entityIdentifier = entityIdentifier; }
    public String getEntityName() { return entityName; }
    public void setEntityName(String entityName) { this.entityName = entityName; }
    public String getAnchor() { return anchor; }
    public void setAnchor(String anchor) { this.anchor = anchor; }
    public boolean isCommentsEnabled() { return isCommentsEnabled; }
    public void setCommentsEnabled(boolean commentsEnabled) { isCommentsEnabled = commentsEnabled; }
    public boolean isReactionsEnabled() { return isReactionsEnabled; }
    public void setReactionsEnabled(boolean reactionsEnabled) { isReactionsEnabled = reactionsEnabled; }
    public boolean isVotesEnabled() { return isVotesEnabled; }
    public void setVotesEnabled(boolean votesEnabled) { isVotesEnabled = votesEnabled; }
    public boolean isActivityEnabled() { return isActivityEnabled; }
    public void setActivityEnabled(boolean activityEnabled) { isActivityEnabled = activityEnabled; }
    public boolean isDisabled() { return isDisabled; }
    public void setDisabled(boolean disabled) { isDisabled = disabled; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
}
