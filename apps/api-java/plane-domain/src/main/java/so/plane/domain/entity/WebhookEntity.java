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
@Table(name = "webhooks")
@SQLRestriction("deleted_at IS NULL")
public class WebhookEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "url", nullable = false, length = 1024)
    private String url;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(name = "secret_key", nullable = false, length = 255)
    private String secretKey;

    @Column(name = "project", nullable = false)
    private boolean project = false;

    @Column(name = "issue", nullable = false)
    private boolean issue = false;

    @Column(name = "module", nullable = false)
    private boolean module = false;

    @Column(name = "cycle", nullable = false)
    private boolean cycle = false;

    @Column(name = "issue_comment", nullable = false)
    private boolean issueComment = false;

    @Column(name = "is_internal", nullable = false)
    private boolean isInternal = false;

    @Column(name = "version", nullable = false, length = 50)
    private String version = "v1";

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public String getSecretKey() { return secretKey; }
    public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
    public boolean isProject() { return project; }
    public void setProject(boolean project) { this.project = project; }
    public boolean isIssue() { return issue; }
    public void setIssue(boolean issue) { this.issue = issue; }
    public boolean isModule() { return module; }
    public void setModule(boolean module) { this.module = module; }
    public boolean isCycle() { return cycle; }
    public void setCycle(boolean cycle) { this.cycle = cycle; }
    public boolean isIssueComment() { return issueComment; }
    public void setIssueComment(boolean issueComment) { this.issueComment = issueComment; }
    public boolean isInternal() { return isInternal; }
    public void setInternal(boolean internal) { isInternal = internal; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
}
