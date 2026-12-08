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
@Table(name = "projects")
@SQLRestriction("deleted_at IS NULL")
public class ProjectEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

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

    @Column(name = "network", nullable = false)
    private short network = 2;

    @Column(name = "identifier", nullable = false, length = 12)
    private String identifier;

    @Column(name = "default_assignee_id")
    private UUID defaultAssigneeId;

    @Column(name = "project_lead_id")
    private UUID projectLeadId;

    @Column(name = "emoji", length = 255)
    private String emoji;

    @Column(name = "cycle_view", nullable = false)
    private boolean cycleView = true;

    @Column(name = "module_view", nullable = false)
    private boolean moduleView = true;

    @Column(name = "issue_views_view", nullable = false)
    private boolean issueViewsView = true;

    @Column(name = "page_view", nullable = false)
    private boolean pageView = true;

    @Column(name = "intake_view", nullable = false)
    private boolean intakeView = true;

    @Column(name = "cover_image", columnDefinition = "text")
    private String coverImage;

    @Column(name = "cover_image_asset_id")
    private UUID coverImageAssetId;

    @Column(name = "estimate_id")
    private UUID estimateId;

    @Column(name = "default_state_id")
    private UUID defaultStateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "icon_prop", columnDefinition = "jsonb")
    private Map<String, Object> iconProp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "archive_in", nullable = false)
    private int archiveIn = 0;

    @Column(name = "close_in", nullable = false)
    private int closeIn = 0;

    @Column(name = "archived_at")
    private OffsetDateTime archivedAt;

    @Column(name = "is_time_tracking_enabled", nullable = false)
    private boolean isTimeTrackingEnabled = false;

    @Column(name = "is_issue_type_enabled", nullable = false)
    private boolean isIssueTypeEnabled = false;

    @Column(name = "guest_view_all_features", nullable = false)
    private boolean guestViewAllFeatures = false;

    @Column(name = "timezone", nullable = false, length = 255)
    private String timezone = "UTC";

    @Column(name = "external_id", length = 255)
    private String externalId;

    @Column(name = "external_source", length = 255)
    private String externalSource;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Object getDescriptionText() { return descriptionText; }
    public void setDescriptionText(Object descriptionText) { this.descriptionText = descriptionText; }
    public Object getDescriptionHtml() { return descriptionHtml; }
    public void setDescriptionHtml(Object descriptionHtml) { this.descriptionHtml = descriptionHtml; }
    public short getNetwork() { return network; }
    public void setNetwork(short network) { this.network = network; }
    public String getIdentifier() { return identifier; }
    public void setIdentifier(String identifier) { this.identifier = identifier; }
    public UUID getDefaultAssigneeId() { return defaultAssigneeId; }
    public void setDefaultAssigneeId(UUID defaultAssigneeId) { this.defaultAssigneeId = defaultAssigneeId; }
    public UUID getProjectLeadId() { return projectLeadId; }
    public void setProjectLeadId(UUID projectLeadId) { this.projectLeadId = projectLeadId; }
    public String getEmoji() { return emoji; }
    public void setEmoji(String emoji) { this.emoji = emoji; }
    public boolean isCycleView() { return cycleView; }
    public void setCycleView(boolean cycleView) { this.cycleView = cycleView; }
    public boolean isModuleView() { return moduleView; }
    public void setModuleView(boolean moduleView) { this.moduleView = moduleView; }
    public boolean isIssueViewsView() { return issueViewsView; }
    public void setIssueViewsView(boolean issueViewsView) { this.issueViewsView = issueViewsView; }
    public boolean isPageView() { return pageView; }
    public void setPageView(boolean pageView) { this.pageView = pageView; }
    public boolean isIntakeView() { return intakeView; }
    public void setIntakeView(boolean intakeView) { this.intakeView = intakeView; }
    public String getCoverImage() { return coverImage; }
    public void setCoverImage(String coverImage) { this.coverImage = coverImage; }
    public UUID getCoverImageAssetId() { return coverImageAssetId; }
    public void setCoverImageAssetId(UUID coverImageAssetId) { this.coverImageAssetId = coverImageAssetId; }
    public UUID getEstimateId() { return estimateId; }
    public void setEstimateId(UUID estimateId) { this.estimateId = estimateId; }
    public UUID getDefaultStateId() { return defaultStateId; }
    public void setDefaultStateId(UUID defaultStateId) { this.defaultStateId = defaultStateId; }
    public Map<String, Object> getIconProp() { return iconProp; }
    public void setIconProp(Map<String, Object> iconProp) { this.iconProp = iconProp; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public int getArchiveIn() { return archiveIn; }
    public void setArchiveIn(int archiveIn) { this.archiveIn = archiveIn; }
    public int getCloseIn() { return closeIn; }
    public void setCloseIn(int closeIn) { this.closeIn = closeIn; }
    public OffsetDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(OffsetDateTime archivedAt) { this.archivedAt = archivedAt; }
    public boolean isTimeTrackingEnabled() { return isTimeTrackingEnabled; }
    public void setTimeTrackingEnabled(boolean timeTrackingEnabled) { isTimeTrackingEnabled = timeTrackingEnabled; }
    public boolean isIssueTypeEnabled() { return isIssueTypeEnabled; }
    public void setIssueTypeEnabled(boolean issueTypeEnabled) { isIssueTypeEnabled = issueTypeEnabled; }
    public boolean isGuestViewAllFeatures() { return guestViewAllFeatures; }
    public void setGuestViewAllFeatures(boolean guestViewAllFeatures) { this.guestViewAllFeatures = guestViewAllFeatures; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getExternalSource() { return externalSource; }
    public void setExternalSource(String externalSource) { this.externalSource = externalSource; }
}
