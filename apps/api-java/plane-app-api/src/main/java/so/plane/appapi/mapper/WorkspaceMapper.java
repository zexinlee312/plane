/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.mapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import so.plane.domain.entity.EstimateEntity;
import so.plane.domain.entity.EstimatePointEntity;
import so.plane.domain.entity.FileAssetEntity;
import so.plane.domain.entity.LabelEntity;
import so.plane.domain.entity.ProjectEntity;
import so.plane.domain.entity.ProjectMemberEntity;
import so.plane.domain.entity.StateEntity;
import so.plane.domain.entity.StickyEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.entity.UserFavoriteEntity;
import so.plane.domain.entity.WorkspaceEntity;
import so.plane.domain.entity.WorkspaceMemberEntity;
import so.plane.domain.entity.WorkspaceMemberInviteEntity;

@Component
public class WorkspaceMapper {

    private final UserMapper userMapper;

    public WorkspaceMapper(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public Map<String, Object> toWorkspace(WorkspaceEntity ws, Integer role) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", ws.getId());
        m.put("created_at", ws.getCreatedAt());
        m.put("updated_at", ws.getUpdatedAt());
        m.put("name", ws.getName());
        m.put("slug", ws.getSlug());
        m.put("logo", ws.getLogo());
        m.put("logo_url", ws.getLogo());
        m.put("logo_asset", ws.getLogoAssetId());
        m.put("owner", ws.getOwnerId());
        m.put("organization_size", ws.getOrganizationSize());
        m.put("timezone", ws.getTimezone());
        m.put("background_color", ws.getBackgroundColor());
        if (role != null) {
            m.put("role", role);
        }
        return m;
    }

    public Map<String, Object> toWorkspaceMember(WorkspaceMemberEntity wm, UserEntity user) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", wm.getId());
        m.put("created_at", wm.getCreatedAt());
        m.put("updated_at", wm.getUpdatedAt());
        m.put("workspace", wm.getWorkspaceId());
        m.put("member", user != null ? userMapper.toUserLite(user) : wm.getMemberId());
        m.put("role", wm.getRole());
        m.put("company_role", wm.getCompanyRole());
        m.put("view_props", wm.getViewProps());
        m.put("default_props", wm.getDefaultProps());
        m.put("issue_props", wm.getIssueProps());
        m.put("is_active", wm.isActive());
        m.put("explored_features", wm.getExploredFeatures());
        m.put("getting_started_checklist", wm.getGettingStartedChecklist());
        m.put("tips", wm.getTips());
        return m;
    }

    public Map<String, Object> toWorkspaceInvite(WorkspaceMemberInviteEntity inv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", inv.getId());
        m.put("created_at", inv.getCreatedAt());
        m.put("updated_at", inv.getUpdatedAt());
        m.put("workspace", inv.getWorkspaceId());
        m.put("email", inv.getEmail());
        m.put("accepted", inv.isAccepted());
        m.put("token", inv.getToken());
        m.put("message", inv.getMessage());
        m.put("responded_at", inv.getRespondedAt());
        m.put("role", inv.getRole());
        return m;
    }

    public Map<String, Object> toProject(
            ProjectEntity p,
            Integer memberRole,
            Long totalMembers,
            Long totalCycles,
            Long totalModules) {
        return toProject(p, memberRole, totalMembers, totalCycles, totalModules, List.of(), false, 1L);
    }

    public Map<String, Object> toProject(
            ProjectEntity p,
            Integer memberRole,
            Long totalMembers,
            Long totalCycles,
            Long totalModules,
            List<UUID> memberIds,
            boolean isFavorite,
            long nextWorkItemSequence) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("created_at", p.getCreatedAt());
        m.put("updated_at", p.getUpdatedAt());
        m.put("workspace", p.getWorkspaceId());
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("description_text", p.getDescriptionText());
        m.put("description_html", p.getDescriptionHtml());
        m.put("network", p.getNetwork());
        m.put("identifier", p.getIdentifier());
        m.put("default_assignee", p.getDefaultAssigneeId());
        m.put("project_lead", p.getProjectLeadId());
        m.put("emoji", p.getEmoji());
        m.put("cycle_view", p.isCycleView());
        m.put("module_view", p.isModuleView());
        m.put("issue_views_view", p.isIssueViewsView());
        m.put("page_view", p.isPageView());
        m.put("intake_view", p.isIntakeView());
        m.put("inbox_view", p.isIntakeView());
        m.put("cover_image", p.getCoverImage());
        m.put("cover_image_url", p.getCoverImage());
        m.put("cover_image_asset", p.getCoverImageAssetId());
        m.put("estimate", p.getEstimateId());
        m.put("default_state", p.getDefaultStateId());
        m.put("icon_prop", p.getIconProp());
        m.put("logo_props", p.getLogoProps());
        m.put("archive_in", p.getArchiveIn());
        m.put("close_in", p.getCloseIn());
        m.put("archived_at", p.getArchivedAt());
        m.put("is_time_tracking_enabled", p.isTimeTrackingEnabled());
        m.put("is_issue_type_enabled", p.isIssueTypeEnabled());
        m.put("guest_view_all_features", p.isGuestViewAllFeatures());
        m.put("timezone", p.getTimezone());
        m.put("member_role", memberRole);
        m.put("is_member", memberRole != null);
        m.put("is_favorite", isFavorite);
        m.put("members", memberIds != null ? memberIds : List.of());
        m.put("next_work_item_sequence", nextWorkItemSequence);
        m.put("total_members", totalMembers != null ? totalMembers : 0L);
        m.put("total_cycles", totalCycles != null ? totalCycles : 0L);
        m.put("total_modules", totalModules != null ? totalModules : 0L);
        return m;
    }

    public Map<String, Object> toProjectMemberRole(ProjectMemberEntity pm) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", pm.getId());
        m.put("member", pm.getMemberId());
        m.put("role", pm.getRole());
        m.put("original_role", pm.getRole());
        m.put("created_at", pm.getCreatedAt());
        m.put("project", pm.getProjectId());
        return m;
    }

    public Map<String, Object> toProjectMember(ProjectMemberEntity pm, UserEntity user) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", pm.getId());
        m.put("created_at", pm.getCreatedAt());
        m.put("updated_at", pm.getUpdatedAt());
        m.put("workspace", pm.getWorkspaceId());
        m.put("project", pm.getProjectId());
        m.put("member", user != null ? userMapper.toUserLite(user) : pm.getMemberId());
        m.put("comment", pm.getComment());
        m.put("role", pm.getRole());
        m.put("original_role", pm.getRole());
        m.put("view_props", pm.getViewProps());
        m.put("default_props", pm.getDefaultProps());
        m.put("preferences", pm.getPreferences());
        m.put("sort_order", pm.getSortOrder());
        m.put("is_active", pm.isActive());
        return m;
    }

    public Map<String, Object> toState(StateEntity s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("created_at", s.getCreatedAt());
        m.put("updated_at", s.getUpdatedAt());
        m.put("workspace", s.getWorkspaceId());
        m.put("workspace_id", s.getWorkspaceId());
        m.put("project", s.getProjectId());
        m.put("project_id", s.getProjectId());
        m.put("name", s.getName());
        m.put("description", s.getDescription());
        m.put("color", s.getColor());
        m.put("slug", s.getSlug());
        m.put("sequence", s.getSequence());
        m.put("group", s.getGroup());
        m.put("default", s.isDefault());
        m.put("is_triage", s.isTriage());
        return m;
    }

    public Map<String, Object> toLabel(LabelEntity l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.getId());
        m.put("created_at", l.getCreatedAt());
        m.put("updated_at", l.getUpdatedAt());
        m.put("workspace", l.getWorkspaceId());
        m.put("workspace_id", l.getWorkspaceId());
        m.put("project", l.getProjectId());
        m.put("project_id", l.getProjectId());
        m.put("parent", l.getParentId());
        m.put("name", l.getName());
        m.put("description", l.getDescription());
        m.put("color", l.getColor());
        m.put("sort_order", l.getSortOrder());
        return m;
    }

    public Map<String, Object> toEstimate(EstimateEntity e, List<EstimatePointEntity> points) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("created_at", e.getCreatedAt());
        m.put("updated_at", e.getUpdatedAt());
        m.put("workspace", e.getWorkspaceId());
        m.put("workspace_id", e.getWorkspaceId());
        m.put("project", e.getProjectId());
        m.put("project_id", e.getProjectId());
        m.put("name", e.getName());
        m.put("description", e.getDescription());
        m.put("type", e.getType());
        m.put("last_used", e.isLastUsed());
        m.put(
                "points",
                points.stream()
                        .map(
                                pt -> {
                                    Map<String, Object> pm = new LinkedHashMap<>();
                                    pm.put("id", pt.getId());
                                    pm.put("key", pt.getKey());
                                    pm.put("value", pt.getValue());
                                    pm.put("description", pt.getDescription());
                                    return pm;
                                })
                        .toList());
        return m;
    }

    public Map<String, Object> toFavorite(UserFavoriteEntity fav) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", fav.getId());
        m.put("created_at", fav.getCreatedAt());
        m.put("updated_at", fav.getUpdatedAt());
        m.put("workspace", fav.getWorkspaceId());
        m.put("workspace_id", fav.getWorkspaceId());
        m.put("project", fav.getProjectId());
        m.put("project_id", fav.getProjectId());
        m.put("user", fav.getUserId());
        m.put("user_id", fav.getUserId());
        m.put("entity_type", fav.getEntityType());
        m.put("entity_identifier", fav.getEntityIdentifier());
        m.put("name", fav.getName());
        m.put("is_folder", fav.isFolder());
        m.put("sequence", fav.getSequence());
        m.put("parent", fav.getParentId());
        return m;
    }

    public Map<String, Object> toSticky(StickyEntity st) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", st.getId());
        m.put("created_at", st.getCreatedAt());
        m.put("updated_at", st.getUpdatedAt());
        m.put("workspace", st.getWorkspaceId());
        m.put("workspace_id", st.getWorkspaceId());
        m.put("owner", st.getOwnerId());
        m.put("name", st.getName());
        m.put("description", st.getDescription());
        m.put("description_html", st.getDescriptionHtml());
        m.put("description_stripped", st.getDescriptionStripped());
        m.put("logo_props", st.getLogoProps());
        m.put("color", st.getColor());
        m.put("background_color", st.getBackgroundColor());
        m.put("sort_order", st.getSortOrder());
        return m;
    }

    public Map<String, Object> toFileAsset(FileAssetEntity fa, String uploadUrl) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("asset_id", fa.getId());
        m.put("id", fa.getId());
        m.put("asset", fa.getAsset());
        m.put("entity_type", fa.getEntityType());
        m.put("entity_identifier", fa.getEntityIdentifier());
        m.put("attributes", fa.getAttributes());
        m.put("size", fa.getSize());
        m.put("is_uploaded", fa.isUploaded());
        if (uploadUrl != null) {
            m.put("upload_data", Map.of("url", uploadUrl));
        }
        return m;
    }
}
