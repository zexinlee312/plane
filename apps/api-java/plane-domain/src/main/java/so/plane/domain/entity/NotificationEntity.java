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
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "notifications")
@SQLRestriction("deleted_at IS NULL")
public class NotificationEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "receiver_id", nullable = false)
    private UUID receiverId;

    @Column(name = "triggered_by_id")
    private UUID triggeredById;

    @Column(name = "entity_identifier")
    private UUID entityIdentifier;

    @Column(name = "entity_name", nullable = false, length = 255)
    private String entityName = "issue";

    @Column(name = "title", nullable = false, columnDefinition = "text")
    private String title;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data", columnDefinition = "jsonb")
    private Map<String, Object> data;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "message", columnDefinition = "jsonb")
    private Map<String, Object> message;

    @Column(name = "message_html", nullable = false, columnDefinition = "text")
    private String messageHtml = "<p></p>";

    @Column(name = "message_stripped", columnDefinition = "text")
    private String messageStripped;

    @Column(name = "sender", nullable = false, length = 255)
    private String sender = "in_app";

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "snoozed_till")
    private OffsetDateTime snoozedTill;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }
    public UUID getReceiverId() { return receiverId; }
    public void setReceiverId(UUID receiverId) { this.receiverId = receiverId; }
    public UUID getTriggeredById() { return triggeredById; }
    public void setTriggeredById(UUID triggeredById) { this.triggeredById = triggeredById; }
    public UUID getEntityIdentifier() { return entityIdentifier; }
    public void setEntityIdentifier(UUID entityIdentifier) { this.entityIdentifier = entityIdentifier; }
    public String getEntityName() { return entityName; }
    public void setEntityName(String entityName) { this.entityName = entityName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Map<String, Object> getData() { return data; }
    public void setData(Map<String, Object> data) { this.data = data; }
    public Map<String, Object> getMessage() { return message; }
    public void setMessage(Map<String, Object> message) { this.message = message; }
    public String getMessageHtml() { return messageHtml; }
    public void setMessageHtml(String messageHtml) { this.messageHtml = messageHtml; }
    public String getMessageStripped() { return messageStripped; }
    public void setMessageStripped(String messageStripped) { this.messageStripped = messageStripped; }
    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }
    public OffsetDateTime getReadAt() { return readAt; }
    public void setReadAt(OffsetDateTime readAt) { this.readAt = readAt; }
    public OffsetDateTime getSnoozedTill() { return snoozedTill; }
    public void setSnoozedTill(OffsetDateTime snoozedTill) { this.snoozedTill = snoozedTill; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(OffsetDateTime archivedAt) { this.archivedAt = archivedAt; }
}
