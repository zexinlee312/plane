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
@Table(name = "file_assets")
@SQLRestriction("deleted_at IS NULL")
public class FileAssetEntity extends BaseAuditEntity {

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "issue_id")
    private UUID issueId;

    @Column(name = "page_id")
    private UUID pageId;

    @Column(name = "comment_id")
    private UUID commentId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "draft_issue_id")
    private UUID draftIssueId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attributes", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> attributes = new LinkedHashMap<>();

    @Column(name = "asset", nullable = false, length = 800)
    private String asset;

    @Column(name = "entity_type", length = 255)
    private String entityType;

    @Column(name = "entity_identifier", length = 255)
    private String entityIdentifier;

    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted = false;

    @Column(name = "is_archived", nullable = false)
    private boolean isArchived = false;

    @Column(name = "is_uploaded", nullable = false)
    private boolean isUploaded = false;

    @Column(name = "size", nullable = false)
    private double size = 0.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "storage_metadata", columnDefinition = "jsonb")
    private Map<String, Object> storageMetadata;

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "external_source", length = 255)
    private String externalSource;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getIssueId() { return issueId; }
    public void setIssueId(UUID issueId) { this.issueId = issueId; }
    public UUID getPageId() { return pageId; }
    public void setPageId(UUID pageId) { this.pageId = pageId; }
    public UUID getCommentId() { return commentId; }
    public void setCommentId(UUID commentId) { this.commentId = commentId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getDraftIssueId() { return draftIssueId; }
    public void setDraftIssueId(UUID draftIssueId) { this.draftIssueId = draftIssueId; }
    public Map<String, Object> getAttributes() { return attributes; }
    public void setAttributes(Map<String, Object> attributes) { this.attributes = attributes; }
    public String getAsset() { return asset; }
    public void setAsset(String asset) { this.asset = asset; }
    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public String getEntityIdentifier() { return entityIdentifier; }
    public void setEntityIdentifier(String entityIdentifier) { this.entityIdentifier = entityIdentifier; }
    public boolean isAssetDeleted() { return isDeleted; }
    public void setAssetDeleted(boolean deleted) { isDeleted = deleted; }
    public boolean isArchived() { return isArchived; }
    public void setArchived(boolean archived) { isArchived = archived; }
    public boolean isUploaded() { return isUploaded; }
    public void setUploaded(boolean uploaded) { isUploaded = uploaded; }
    public double getSize() { return size; }
    public void setSize(double size) { this.size = size; }
    public Map<String, Object> getStorageMetadata() { return storageMetadata; }
    public void setStorageMetadata(Map<String, Object> storageMetadata) { this.storageMetadata = storageMetadata; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getExternalSource() { return externalSource; }
    public void setExternalSource(String externalSource) { this.externalSource = externalSource; }
}
