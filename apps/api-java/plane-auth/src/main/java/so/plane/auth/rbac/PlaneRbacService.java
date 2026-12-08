/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.rbac;

import java.util.UUID;
import org.springframework.stereotype.Service;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.ProjectEntity;
import so.plane.domain.entity.ProjectMemberEntity;
import so.plane.domain.entity.WorkspaceEntity;
import so.plane.domain.entity.WorkspaceMemberEntity;
import so.plane.domain.repository.ProjectMemberRepository;
import so.plane.domain.repository.ProjectRepository;
import so.plane.domain.repository.WorkspaceMemberRepository;
import so.plane.domain.repository.WorkspaceRepository;

/**
 * Centralized RBAC guard mirroring Plane's Workspace/Project role hierarchy:
 * ADMIN = 20, MEMBER = 15, GUEST = 5.
 */
@Service
public class PlaneRbacService {

    public static final int ROLE_ADMIN = 20;
    public static final int ROLE_MEMBER = 15;
    public static final int ROLE_GUEST = 5;

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public PlaneRbacService(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository workspaceMemberRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
    }

    public record WorkspaceAccess(WorkspaceEntity workspace, WorkspaceMemberEntity membership) {
        public UUID workspaceId() {
            return workspace.getId();
        }

        public int role() {
            return membership.getRole();
        }
    }

    public record ProjectAccess(
            WorkspaceEntity workspace,
            ProjectEntity project,
            WorkspaceMemberEntity workspaceMember,
            ProjectMemberEntity projectMember) {
        public UUID workspaceId() {
            return workspace.getId();
        }

        public UUID projectId() {
            return project.getId();
        }

        public int effectiveRole() {
            if (projectMember != null) {
                return projectMember.getRole();
            }
            return workspaceMember.getRole();
        }
    }

    public WorkspaceAccess requireWorkspaceRole(UUID userId, String slug, int minRole) {
        WorkspaceEntity workspace =
                workspaceRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> PlaneApiException.notFound("Workspace does not exist"));
        WorkspaceMemberEntity member =
                workspaceMemberRepository
                        .findByWorkspaceIdAndMemberIdAndIsActiveTrue(workspace.getId(), userId)
                        .orElseThrow(
                                () ->
                                        PlaneApiException.forbidden(
                                                "You do not have permission to access this workspace"));
        if (member.getRole() < minRole) {
            throw PlaneApiException.forbidden("Insufficient workspace role permissions");
        }
        return new WorkspaceAccess(workspace, member);
    }

    public ProjectAccess requireProjectRole(
            UUID userId, String slug, UUID projectId, int minRole) {
        WorkspaceAccess ws = requireWorkspaceRole(userId, slug, ROLE_GUEST);
        ProjectEntity project =
                projectRepository
                        .findByIdAndWorkspaceId(projectId, ws.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Project does not exist"));
        ProjectMemberEntity pm =
                projectMemberRepository
                        .findByProjectIdAndMemberIdAndIsActiveTrue(project.getId(), userId)
                        .orElse(null);

        if (pm != null) {
            if (pm.getRole() < minRole) {
                throw PlaneApiException.forbidden("Insufficient project role permissions");
            }
            return new ProjectAccess(ws.workspace(), project, ws.membership(), pm);
        }

        // Public projects (network == 2) allow workspace admins/members to view; secret (0) requires membership
        if (project.getNetwork() == 2 && ws.role() >= ROLE_ADMIN && ws.role() >= minRole) {
            return new ProjectAccess(ws.workspace(), project, ws.membership(), null);
        }
        if (project.getNetwork() == 2 && minRole <= ROLE_GUEST && ws.role() >= ROLE_MEMBER) {
            return new ProjectAccess(ws.workspace(), project, ws.membership(), null);
        }
        throw PlaneApiException.forbidden("You are not a member of this project");
    }
}
