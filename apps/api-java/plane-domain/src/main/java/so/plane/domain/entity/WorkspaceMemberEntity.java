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
@Table(name = "workspace_members")
@SQLRestriction("deleted_at IS NULL")
public class WorkspaceMemberEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "role", nullable = false)
    private short role = 15;

    @Column(name = "company_role", columnDefinition = "text")
    private String companyRole;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> defaultProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "issue_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> issueProps = new LinkedHashMap<>();

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "explored_features", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> exploredFeatures = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "getting_started_checklist", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> gettingStartedChecklist = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tips", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> tips = new LinkedHashMap<>();

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getMemberId() { return memberId; }
    public void setMemberId(UUID memberId) { this.memberId = memberId; }
    public short getRole() { return role; }
    public void setRole(short role) { this.role = role; }
    public String getCompanyRole() { return companyRole; }
    public void setCompanyRole(String companyRole) { this.companyRole = companyRole; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
    public Map<String, Object> getDefaultProps() { return defaultProps; }
    public void setDefaultProps(Map<String, Object> defaultProps) { this.defaultProps = defaultProps; }
    public Map<String, Object> getIssueProps() { return issueProps; }
    public void setIssueProps(Map<String, Object> issueProps) { this.issueProps = issueProps; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public Map<String, Object> getExploredFeatures() { return exploredFeatures; }
    public void setExploredFeatures(Map<String, Object> exploredFeatures) { this.exploredFeatures = exploredFeatures; }
    public Map<String, Object> getGettingStartedChecklist() { return gettingStartedChecklist; }
    public void setGettingStartedChecklist(Map<String, Object> gettingStartedChecklist) { this.gettingStartedChecklist = gettingStartedChecklist; }
    public Map<String, Object> getTips() { return tips; }
    public void setTips(Map<String, Object> tips) { this.tips = tips; }
}
