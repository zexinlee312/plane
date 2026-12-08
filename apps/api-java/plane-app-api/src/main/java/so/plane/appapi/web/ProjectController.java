/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.mapper.WorkspaceMapper;
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.ProjectAccess;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.EstimateEntity;
import so.plane.domain.entity.EstimatePointEntity;
import so.plane.domain.entity.LabelEntity;
import so.plane.domain.entity.ProjectEntity;
import so.plane.domain.entity.ProjectMemberEntity;
import so.plane.domain.entity.StateEntity;
import so.plane.domain.entity.UserFavoriteEntity;
import so.plane.domain.repository.EstimatePointRepository;
import so.plane.domain.repository.EstimateRepository;
import so.plane.domain.repository.LabelRepository;
import so.plane.domain.repository.ProjectMemberRepository;
import so.plane.domain.repository.ProjectRepository;
import so.plane.domain.repository.StateRepository;
import so.plane.domain.repository.UserFavoriteRepository;
import so.plane.domain.repository.UserRepository;

/**
 * Mirrors plane.app.urls.project, state, estimate, and label endpoints.
 */
@RestController
@RequestMapping("/api/workspaces/{slug}")
public class ProjectController {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final StateRepository stateRepository;
    private final LabelRepository labelRepository;
    private final EstimateRepository estimateRepository;
    private final EstimatePointRepository estimatePointRepository;
    private final UserFavoriteRepository favoriteRepository;
    private final UserRepository userRepository;
    private final PlaneRbacService rbac;
    private final WorkspaceMapper mapper;
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public ProjectController(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            StateRepository stateRepository,
            LabelRepository labelRepository,
            EstimateRepository estimateRepository,
            EstimatePointRepository estimatePointRepository,
            UserFavoriteRepository favoriteRepository,
            UserRepository userRepository,
            PlaneRbacService rbac,
            WorkspaceMapper mapper,
            DSLContext dsl,
            ObjectMapper objectMapper) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.stateRepository = stateRepository;
        this.labelRepository = labelRepository;
        this.estimateRepository = estimateRepository;
        this.estimatePointRepository = estimatePointRepository;
        this.favoriteRepository = favoriteRepository;
        this.userRepository = userRepository;
        this.rbac = rbac;
        this.mapper = mapper;
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/project-identifiers")
    public ResponseEntity<Map<String, Boolean>> checkIdentifier(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam String name) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        boolean exists =
                projectRepository.existsByWorkspaceIdAndIdentifierIgnoreCase(
                        ws.workspaceId(), name.trim());
        return ResponseEntity.ok(Map.of("exists", exists));
    }

    @GetMapping({"/projects", "/projects/details"})
    public ResponseEntity<List<Map<String, Object>>> listProjects(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<ProjectEntity> projects =
                projectRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(ws.workspaceId());
        List<Map<String, Object>> result =
                projects.stream()
                        .map(
                                p -> {
                                    Integer role =
                                            projectMemberRepository
                                                    .findByProjectIdAndMemberIdAndIsActiveTrue(
                                                            p.getId(), principal.getUserId())
                                                    .map(pm -> (int) pm.getRole())
                                                    .orElse(null);
                                    if (role == null && p.getNetwork() == 0) {
                                        return null;
                                    }
                                    return toProjectDto(p, role, principal.getUserId());
                                })
                        .filter(m -> m != null)
                        .toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/project-stats")
    public ResponseEntity<List<Map<String, Object>>> projectStats(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT p.id AS project_id, "
                                + "count(i.id) AS total_issues, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'completed') AS completed_issues, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'started') AS started_issues, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'unstarted') AS unstarted_issues, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'backlog') AS backlog_issues, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'cancelled') AS cancelled_issues "
                                + "FROM public.projects p "
                                + "LEFT JOIN public.issues i ON i.project_id = p.id AND i.deleted_at IS NULL AND i.is_draft = false AND i.archived_at IS NULL "
                                + "LEFT JOIN public.states s ON s.id = i.state_id "
                                + "WHERE p.workspace_id = ? AND p.deleted_at IS NULL "
                                + "GROUP BY p.id",
                        ws.workspaceId());
        List<Map<String, Object>> result = new ArrayList<>();
        for (Record r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("project_id", r.get("project_id"));
            m.put("total_issues", r.get("total_issues"));
            m.put("completed_issues", r.get("completed_issues"));
            m.put("started_issues", r.get("started_issues"));
            m.put("unstarted_issues", r.get("unstarted_issues"));
            m.put("backlog_issues", r.get("backlog_issues"));
            m.put("cancelled_issues", r.get("cancelled_issues"));
            result.add(m);
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/user-favorite-projects")
    public ResponseEntity<List<Map<String, Object>>> listFavoriteProjects(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> favs =
                favoriteRepository
                        .findAllByWorkspaceIdAndUserIdOrderBySequenceAsc(
                                ws.workspaceId(), principal.getUserId())
                        .stream()
                        .filter(f -> "project".equals(f.getEntityType()))
                        .map(mapper::toFavorite)
                        .toList();
        return ResponseEntity.ok(favs);
    }

    @PostMapping("/user-favorite-projects")
    @Transactional
    public ResponseEntity<Map<String, Object>> addFavoriteProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        if (body.get("project") == null) {
            throw PlaneApiException.badRequest("project is required");
        }
        UUID projectId = UUID.fromString(String.valueOf(body.get("project")));
        UserFavoriteEntity fav = new UserFavoriteEntity();
        fav.setWorkspaceId(ws.workspaceId());
        fav.setUserId(principal.getUserId());
        fav.setProjectId(projectId);
        fav.setEntityType("project");
        fav.setEntityIdentifier(projectId);
        fav = favoriteRepository.save(fav);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toFavorite(fav));
    }

    @DeleteMapping("/user-favorite-projects/{projectId}")
    @Transactional
    public ResponseEntity<Void> removeFavoriteProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        dsl.execute(
                "UPDATE public.user_favorites SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE workspace_id = ? AND user_id = ? AND entity_type = 'project' "
                        + "AND (project_id = ? OR entity_identifier = ?) AND deleted_at IS NULL",
                ws.workspaceId(),
                principal.getUserId(),
                projectId,
                projectId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/projects")
    @Transactional
    public ResponseEntity<Map<String, Object>> createProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        String identifier =
                body.get("identifier") != null
                        ? String.valueOf(body.get("identifier")).trim().toUpperCase(Locale.ROOT)
                        : "";
        if (name.isBlank() || identifier.isBlank()) {
            throw PlaneApiException.badRequest("Project name and identifier are required");
        }
        if (projectRepository.existsByWorkspaceIdAndIdentifierIgnoreCase(
                ws.workspaceId(), identifier)) {
            throw PlaneApiException.badRequest("Project identifier is already taken");
        }

        ProjectEntity project = new ProjectEntity();
        project.setWorkspaceId(ws.workspaceId());
        project.setName(name);
        project.setIdentifier(identifier);
        if (body.get("description") != null) {
            project.setDescription(String.valueOf(body.get("description")));
        }
        if (body.get("network") != null) {
            project.setNetwork(Short.parseShort(String.valueOf(body.get("network"))));
        }
        if (body.get("project_lead") != null) {
            project.setProjectLeadId(UUID.fromString(String.valueOf(body.get("project_lead"))));
        }
        if (body.get("timezone") != null) {
            project.setTimezone(String.valueOf(body.get("timezone")));
        }
        project = projectRepository.save(project);

        ProjectMemberEntity pm = new ProjectMemberEntity();
        pm.setWorkspaceId(ws.workspaceId());
        pm.setProjectId(project.getId());
        pm.setMemberId(principal.getUserId());
        pm.setRole((short) PlaneRbacService.ROLE_ADMIN);
        pm.setActive(true);
        projectMemberRepository.save(pm);

        // Seed Plane's 5 canonical default workflow states
        StateEntity defaultState = seedDefaultStates(ws.workspaceId(), project.getId());
        project.setDefaultStateId(defaultState.getId());
        project = projectRepository.save(project);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toProjectDto(project, PlaneRbacService.ROLE_ADMIN, principal.getUserId()));
    }

    @GetMapping("/projects/{projectId}")
    public ResponseEntity<Map<String, Object>> getProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Integer role =
                access.projectMember() != null ? (int) access.projectMember().getRole() : null;
        return ResponseEntity.ok(toProjectDto(access.project(), role, principal.getUserId()));
    }

    @PatchMapping("/projects/{projectId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        ProjectEntity p = access.project();
        if (body.containsKey("name") && body.get("name") != null) {
            p.setName(String.valueOf(body.get("name")).trim());
        }
        if (body.containsKey("description") && body.get("description") != null) {
            p.setDescription(String.valueOf(body.get("description")));
        }
        if (body.containsKey("network") && body.get("network") != null) {
            p.setNetwork(Short.parseShort(String.valueOf(body.get("network"))));
        }
        if (body.containsKey("cycle_view") && body.get("cycle_view") != null) {
            p.setCycleView(Boolean.parseBoolean(String.valueOf(body.get("cycle_view"))));
        }
        if (body.containsKey("module_view") && body.get("module_view") != null) {
            p.setModuleView(Boolean.parseBoolean(String.valueOf(body.get("module_view"))));
        }
        if (body.containsKey("page_view") && body.get("page_view") != null) {
            p.setPageView(Boolean.parseBoolean(String.valueOf(body.get("page_view"))));
        }
        if (body.containsKey("intake_view") && body.get("intake_view") != null) {
            p.setIntakeView(Boolean.parseBoolean(String.valueOf(body.get("intake_view"))));
        }
        if (body.containsKey("issue_views_view") && body.get("issue_views_view") != null) {
            p.setIssueViewsView(Boolean.parseBoolean(String.valueOf(body.get("issue_views_view"))));
        }
        if (body.containsKey("estimate")) {
            p.setEstimateId(
                    body.get("estimate") != null
                            ? UUID.fromString(String.valueOf(body.get("estimate")))
                            : null);
        }
        p = projectRepository.save(p);
        return ResponseEntity.ok(toProjectDto(p, access.effectiveRole(), principal.getUserId()));
    }

    @DeleteMapping("/projects/{projectId}")
    @Transactional
    public ResponseEntity<Void> deleteProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        ProjectEntity p = access.project();
        p.softDelete();
        projectRepository.save(p);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/projects/{projectId}/archive")
    @Transactional
    public ResponseEntity<Map<String, Object>> archiveProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        ProjectEntity p = access.project();
        p.setArchivedAt(OffsetDateTime.now(ZoneOffset.UTC));
        p = projectRepository.save(p);
        return ResponseEntity.ok(Map.of("archived_at", p.getArchivedAt()));
    }

    @DeleteMapping("/projects/{projectId}/archive")
    @Transactional
    public ResponseEntity<Void> unarchiveProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        ProjectEntity p = access.project();
        p.setArchivedAt(null);
        projectRepository.save(p);
        return ResponseEntity.noContent().build();
    }

    // ---- Project Members ----

    @GetMapping("/projects/{projectId}/members")
    public ResponseEntity<List<Map<String, Object>>> listProjectMembers(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> result =
                projectMemberRepository
                        .findAllByProjectIdAndIsActiveTrueOrderBySortOrderAsc(access.projectId())
                        .stream()
                        .map(mapper::toProjectMemberRole)
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/projects/{projectId}/members")
    @Transactional
    public ResponseEntity<List<Map<String, Object>>> addProjectMembers(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        Object rawMembers = body.get("members");
        if (!(rawMembers instanceof List<?> list) || list.isEmpty()) {
            throw PlaneApiException.badRequest("members list is required");
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> entry && entry.get("member_id") != null) {
                UUID memberId = UUID.fromString(String.valueOf(entry.get("member_id")));
                short role =
                        entry.get("role") != null
                                ? Short.parseShort(String.valueOf(entry.get("role")))
                                : (short) PlaneRbacService.ROLE_MEMBER;
                ProjectMemberEntity pm =
                        projectMemberRepository
                                .findByProjectIdAndMemberId(access.projectId(), memberId)
                                .orElseGet(
                                        () -> {
                                            ProjectMemberEntity created = new ProjectMemberEntity();
                                            created.setWorkspaceId(access.workspaceId());
                                            created.setProjectId(access.projectId());
                                            created.setMemberId(memberId);
                                            return created;
                                        });
                pm.setRole(role);
                pm.setActive(true);
                pm.setDeletedAt(null);
                projectMemberRepository.save(pm);
            }
        }
        return listProjectMembers(principal, slug, projectId);
    }

    @GetMapping("/projects/{projectId}/members/{pk}")
    public ResponseEntity<Map<String, Object>> getProjectMember(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        ProjectMemberEntity pm =
                projectMemberRepository
                        .findByIdAndProjectId(pk, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Project member not found"));
        return ResponseEntity.ok(
                mapper.toProjectMember(
                        pm,
                        pm.getMemberId() != null
                                ? userRepository.findById(pm.getMemberId()).orElse(null)
                                : null));
    }

    @PatchMapping("/projects/{projectId}/members/{pk}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateProjectMember(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        ProjectMemberEntity pm =
                projectMemberRepository
                        .findByIdAndProjectId(pk, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Project member not found"));
        if (body.containsKey("role") && body.get("role") != null) {
            pm.setRole(Short.parseShort(String.valueOf(body.get("role"))));
        }
        pm = projectMemberRepository.save(pm);
        return ResponseEntity.ok(mapper.toProjectMemberRole(pm));
    }

    @DeleteMapping("/projects/{projectId}/members/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteProjectMember(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        projectMemberRepository
                .findByIdAndProjectId(pk, access.projectId())
                .ifPresent(
                        pm -> {
                            pm.setActive(false);
                            pm.softDelete();
                            projectMemberRepository.save(pm);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/projects/{projectId}/project-members/me")
    public ResponseEntity<Map<String, Object>> getMyProjectMembership(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        if (access.projectMember() == null) {
            throw PlaneApiException.notFound("Not a direct member of this project");
        }
        return ResponseEntity.ok(
                mapper.toProjectMember(
                        access.projectMember(),
                        userRepository.findById(principal.getUserId()).orElse(null)));
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/projects/{projectId}/project-views")
    @Transactional
    public ResponseEntity<Void> updateMyProjectViews(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        ProjectMemberEntity pm = access.projectMember();
        if (pm == null) {
            throw PlaneApiException.forbidden("Forbidden");
        }
        if (body.get("view_props") instanceof Map<?, ?> m) {
            pm.setViewProps((Map<String, Object>) m);
        }
        if (body.get("default_props") instanceof Map<?, ?> m) {
            pm.setDefaultProps((Map<String, Object>) m);
        }
        if (body.get("preferences") instanceof Map<?, ?> m) {
            pm.setPreferences((Map<String, Object>) m);
        }
        if (body.get("sort_order") != null) {
            pm.setSortOrder(Double.parseDouble(String.valueOf(body.get("sort_order"))));
        }
        projectMemberRepository.save(pm);
        return ResponseEntity.noContent().build();
    }

    // ---- Project User Properties ----

    @GetMapping({
        "/projects/{projectId}/user-properties",
        "/projects/{projectId}/issue-display-properties"
    })
    @Transactional
    public ResponseEntity<Map<String, Object>> getProjectUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId)
            throws Exception {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                loadOrCreateProjectUserProperties(
                        access.workspaceId(), access.projectId(), principal.getUserId()));
    }

    @PatchMapping("/projects/{projectId}/user-properties")
    @Transactional
    public ResponseEntity<Map<String, Object>> patchProjectUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body)
            throws Exception {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                updateProjectUserPropertiesRow(
                        access.workspaceId(), access.projectId(), principal.getUserId(), body));
    }

    @PostMapping("/projects/{projectId}/issue-display-properties")
    @Transactional
    public ResponseEntity<Map<String, Object>> postIssueDisplayProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body)
            throws Exception {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Map<String, Object> updateBody =
                body.containsKey("properties")
                                && body.get("properties") instanceof Map<?, ?> propsMap
                        ? Map.of("display_properties", propsMap)
                        : body;
        return ResponseEntity.ok(
                updateProjectUserPropertiesRow(
                        access.workspaceId(),
                        access.projectId(),
                        principal.getUserId(),
                        updateBody));
    }

    // ---- States ----

    @GetMapping("/projects/{projectId}/states")
    public ResponseEntity<Object> listStates(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam(name = "grouped", required = false) String grouped) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> states =
                stateRepository.findAllByProjectIdOrderBySequenceAsc(access.projectId()).stream()
                        .map(mapper::toState)
                        .toList();
        Map<String, List<Map<String, Object>>> byGroup = new LinkedHashMap<>();
        for (Map<String, Object> st : states) {
            byGroup.computeIfAbsent(String.valueOf(st.get("group")), k -> new ArrayList<>()).add(st);
        }
        for (List<Map<String, Object>> list : byGroup.values()) {
            int count = list.size();
            for (int i = 0; i < count; i++) {
                list.get(i).put("order", (double) (i + 1) / count);
            }
        }
        if ("true".equalsIgnoreCase(grouped)) {
            return ResponseEntity.ok(byGroup);
        }
        return ResponseEntity.ok(states);
    }

    @GetMapping("/projects/{projectId}/intake-state")
    public ResponseEntity<Map<String, Object>> getIntakeState(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return stateRepository.findAllByProjectIdOrderBySequenceAsc(access.projectId()).stream()
                .filter(StateEntity::isTriage)
                .findFirst()
                .map(st -> ResponseEntity.ok(mapper.toState(st)))
                .orElseGet(
                        () ->
                                ResponseEntity.status(HttpStatus.NOT_FOUND)
                                        .body(Map.of("error", "Triage state not found")));
    }

    @PostMapping("/projects/{projectId}/states")
    @Transactional
    public ResponseEntity<Map<String, Object>> createState(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        if (name.isBlank()) {
            throw PlaneApiException.badRequest("State name is required");
        }
        StateEntity st = new StateEntity();
        st.setWorkspaceId(access.workspaceId());
        st.setProjectId(access.projectId());
        st.setName(name);
        st.setSlug(toSlug(name));
        st.setColor(body.get("color") != null ? String.valueOf(body.get("color")) : "#a3a3a3");
        st.setGroup(body.get("group") != null ? String.valueOf(body.get("group")) : "backlog");
        if (body.get("description") != null) {
            st.setDescription(String.valueOf(body.get("description")));
        }
        if (body.get("sequence") != null) {
            st.setSequence(Double.parseDouble(String.valueOf(body.get("sequence"))));
        }
        st = stateRepository.save(st);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toState(st));
    }

    @GetMapping("/projects/{projectId}/states/{pk}")
    public ResponseEntity<Map<String, Object>> getState(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        StateEntity st =
                stateRepository
                        .findByIdAndProjectId(pk, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("State not found"));
        return ResponseEntity.ok(mapper.toState(st));
    }

    @RequestMapping(
            path = "/projects/{projectId}/states/{pk}",
            method = {RequestMethod.PATCH, RequestMethod.PUT})
    @Transactional
    public ResponseEntity<Map<String, Object>> updateState(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        StateEntity st =
                stateRepository
                        .findByIdAndProjectId(pk, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("State not found"));
        if (body.containsKey("name") && body.get("name") != null) {
            st.setName(String.valueOf(body.get("name")).trim());
            st.setSlug(toSlug(st.getName()));
        }
        if (body.containsKey("color") && body.get("color") != null) {
            st.setColor(String.valueOf(body.get("color")));
        }
        if (body.containsKey("group") && body.get("group") != null) {
            st.setGroup(String.valueOf(body.get("group")));
        }
        if (body.containsKey("description")) {
            st.setDescription(
                    body.get("description") != null
                            ? String.valueOf(body.get("description"))
                            : null);
        }
        if (body.containsKey("sequence") && body.get("sequence") != null) {
            st.setSequence(Double.parseDouble(String.valueOf(body.get("sequence"))));
        }
        st = stateRepository.save(st);
        return ResponseEntity.ok(mapper.toState(st));
    }

    @PostMapping("/projects/{projectId}/states/{pk}/mark-default")
    @Transactional
    public ResponseEntity<Void> markStateAsDefault(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        dsl.execute(
                "UPDATE public.states SET \"default\" = (id = ?), updated_at = NOW() WHERE project_id = ? AND deleted_at IS NULL",
                pk,
                access.projectId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/projects/{projectId}/states/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteState(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        stateRepository
                .findByIdAndProjectId(pk, access.projectId())
                .ifPresent(
                        st -> {
                            st.softDelete();
                            stateRepository.save(st);
                        });
        return ResponseEntity.noContent().build();
    }

    // ---- Labels (supports both /labels and /issue-labels) ----

    @GetMapping({"/projects/{projectId}/labels", "/projects/{projectId}/issue-labels"})
    public ResponseEntity<List<Map<String, Object>>> listLabels(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                labelRepository.findAllByProjectIdOrderBySortOrderAsc(access.projectId()).stream()
                        .map(mapper::toLabel)
                        .toList());
    }

    @PostMapping({"/projects/{projectId}/labels", "/projects/{projectId}/issue-labels"})
    @Transactional
    public ResponseEntity<Map<String, Object>> createLabel(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        if (name.isBlank()) {
            throw PlaneApiException.badRequest("Label name is required");
        }
        LabelEntity l = new LabelEntity();
        l.setWorkspaceId(access.workspaceId());
        l.setProjectId(access.projectId());
        l.setName(name);
        if (body.get("color") != null) l.setColor(String.valueOf(body.get("color")));
        if (body.get("description") != null) l.setDescription(String.valueOf(body.get("description")));
        if (body.get("parent") != null) {
            l.setParentId(UUID.fromString(String.valueOf(body.get("parent"))));
        }
        l = labelRepository.save(l);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toLabel(l));
    }

    @RequestMapping(
            path = {"/projects/{projectId}/labels/{pk}", "/projects/{projectId}/issue-labels/{pk}"},
            method = {RequestMethod.PATCH, RequestMethod.PUT})
    @Transactional
    public ResponseEntity<Map<String, Object>> updateLabel(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        LabelEntity l =
                labelRepository
                        .findByIdAndProjectId(pk, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Label not found"));
        if (body.containsKey("name") && body.get("name") != null) {
            l.setName(String.valueOf(body.get("name")).trim());
        }
        if (body.containsKey("color") && body.get("color") != null) {
            l.setColor(String.valueOf(body.get("color")));
        }
        if (body.containsKey("description") && body.get("description") != null) {
            l.setDescription(String.valueOf(body.get("description")));
        }
        l = labelRepository.save(l);
        return ResponseEntity.ok(mapper.toLabel(l));
    }

    @DeleteMapping({"/projects/{projectId}/labels/{pk}", "/projects/{projectId}/issue-labels/{pk}"})
    @Transactional
    public ResponseEntity<Void> deleteLabel(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        labelRepository
                .findByIdAndProjectId(pk, access.projectId())
                .ifPresent(
                        l -> {
                            l.softDelete();
                            labelRepository.save(l);
                        });
        return ResponseEntity.noContent().build();
    }

    // ---- Estimates ----

    @GetMapping("/projects/{projectId}/estimates")
    public ResponseEntity<List<Map<String, Object>>> listEstimates(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> result =
                estimateRepository.findAllByProjectIdOrderByCreatedAtDesc(access.projectId())
                        .stream()
                        .map(
                                e ->
                                        mapper.toEstimate(
                                                e,
                                                estimatePointRepository
                                                        .findAllByEstimateIdOrderByKeyAsc(
                                                                e.getId())))
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/projects/{projectId}/estimates")
    @Transactional
    public ResponseEntity<Map<String, Object>> createEstimate(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        EstimateEntity est = new EstimateEntity();
        est.setWorkspaceId(access.workspaceId());
        est.setProjectId(access.projectId());
        est.setName(body.get("name") != null ? String.valueOf(body.get("name")) : "Points");
        est.setType(body.get("type") != null ? String.valueOf(body.get("type")) : "points");
        if (body.get("description") != null) {
            est.setDescription(String.valueOf(body.get("description")));
        }
        est = estimateRepository.save(est);

        if (body.get("points") instanceof List<?> pts) {
            for (Object item : pts) {
                if (item instanceof Map<?, ?> pm) {
                    EstimatePointEntity pt = new EstimatePointEntity();
                    pt.setWorkspaceId(access.workspaceId());
                    pt.setProjectId(access.projectId());
                    pt.setEstimateId(est.getId());
                    pt.setKey(Integer.parseInt(String.valueOf(pm.get("key"))));
                    pt.setValue(String.valueOf(pm.get("value")));
                    if (pm.get("description") != null) {
                        pt.setDescription(String.valueOf(pm.get("description")));
                    }
                    estimatePointRepository.save(pt);
                }
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toEstimate(
                                est,
                                estimatePointRepository.findAllByEstimateIdOrderByKeyAsc(
                                        est.getId())));
    }

    @DeleteMapping("/projects/{projectId}/estimates/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteEstimate(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pk) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        estimateRepository
                .findByIdAndProjectId(pk, access.projectId())
                .ifPresent(
                        e -> {
                            e.softDelete();
                            estimateRepository.save(e);
                        });
        return ResponseEntity.noContent().build();
    }

    private StateEntity seedDefaultStates(UUID workspaceId, UUID projectId) {
        record DefaultState(String name, String color, String group, double seq, boolean isDefault) {}
        List<DefaultState> defaults =
                List.of(
                        new DefaultState("Backlog", "#a3a3a3", "backlog", 15000.0, true),
                        new DefaultState("Todo", "#3a3a3a", "unstarted", 25000.0, false),
                        new DefaultState("In Progress", "#f59e0b", "started", 35000.0, false),
                        new DefaultState("Done", "#16a34a", "completed", 45000.0, false),
                        new DefaultState("Cancelled", "#ef4444", "cancelled", 55000.0, false));
        StateEntity defaultState = null;
        for (DefaultState ds : defaults) {
            StateEntity st = new StateEntity();
            st.setWorkspaceId(workspaceId);
            st.setProjectId(projectId);
            st.setName(ds.name());
            st.setSlug(toSlug(ds.name()));
            st.setColor(ds.color());
            st.setGroup(ds.group());
            st.setSequence(ds.seq());
            st.setDefault(ds.isDefault());
            st = stateRepository.save(st);
            if (ds.isDefault()) {
                defaultState = st;
            }
        }
        return defaultState;
    }

    private Map<String, Object> toProjectDto(ProjectEntity p, Integer memberRole, UUID userId) {
        List<UUID> memberIds =
                dsl.fetch(
                                "SELECT pm.member_id FROM public.project_members pm "
                                        + "JOIN public.users u ON u.id = pm.member_id "
                                        + "WHERE pm.project_id = ? AND pm.is_active = true AND pm.deleted_at IS NULL AND u.is_bot = false",
                                p.getId())
                        .stream()
                        .map(r -> r.get("member_id", UUID.class))
                        .toList();
        Long totalCycles =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.cycles WHERE project_id = ? AND deleted_at IS NULL",
                                p.getId())
                        .into(Long.class);
        Long totalModules =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.modules WHERE project_id = ? AND deleted_at IS NULL",
                                p.getId())
                        .into(Long.class);
        Long maxSeq =
                dsl.fetchOne(
                                "SELECT COALESCE(MAX(sequence_id), 0) + 1 FROM public.issues WHERE project_id = ?",
                                p.getId())
                        .into(Long.class);
        Long favCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.user_favorites "
                                        + "WHERE user_id = ? AND entity_type = 'project' AND (project_id = ? OR entity_identifier = ?) AND deleted_at IS NULL",
                                userId,
                                p.getId(),
                                p.getId())
                        .into(Long.class);
        return mapper.toProject(
                p,
                memberRole,
                (long) memberIds.size(),
                totalCycles,
                totalModules,
                memberIds,
                favCount != null && favCount > 0,
                maxSeq != null ? maxSeq : 1L);
    }

    private Map<String, Object> loadOrCreateProjectUserProperties(
            UUID workspaceId, UUID projectId, UUID userId) throws Exception {
        Record row =
                dsl.fetchOne(
                        "SELECT id, created_at, updated_at, workspace_id, project_id, user_id, "
                                + "filters::text AS filters_json, display_filters::text AS display_filters_json, "
                                + "display_properties::text AS display_properties_json, "
                                + "rich_filters::text AS rich_filters_json, preferences::text AS preferences_json, sort_order "
                                + "FROM public.project_user_properties "
                                + "WHERE user_id = ? AND project_id = ? AND deleted_at IS NULL LIMIT 1",
                        userId,
                        projectId);
        if (row == null) {
            UUID id = UUID.randomUUID();
            String filtersJson =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "priority",
                                    "",
                                    "state",
                                    "",
                                    "state_group",
                                    "",
                                    "assignees",
                                    "",
                                    "created_by",
                                    "",
                                    "labels",
                                    "",
                                    "start_date",
                                    "",
                                    "target_date",
                                    "",
                                    "subscriber",
                                    ""));
            String displayFiltersJson =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "layout",
                                    "list",
                                    "group_by",
                                    "state",
                                    "order_by",
                                    "-created_at",
                                    "sub_issue",
                                    true,
                                    "show_empty_groups",
                                    true));
            String displayPropsJson =
                    objectMapper.writeValueAsString(
                            Map.ofEntries(
                                    Map.entry("assignee", true),
                                    Map.entry("attachment_count", true),
                                    Map.entry("created_on", true),
                                    Map.entry("due_date", true),
                                    Map.entry("estimate", true),
                                    Map.entry("key", true),
                                    Map.entry("labels", true),
                                    Map.entry("link", true),
                                    Map.entry("priority", true),
                                    Map.entry("start_date", true),
                                    Map.entry("state", true),
                                    Map.entry("sub_issue_count", true),
                                    Map.entry("updated_on", true)));
            dsl.execute(
                    "INSERT INTO public.project_user_properties "
                            + "(id, created_at, updated_at, workspace_id, project_id, user_id, created_by_id, updated_by_id, "
                            + "filters, display_filters, display_properties, rich_filters, preferences, sort_order) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, '{}'::jsonb, '{}'::jsonb, 65535)",
                    id,
                    workspaceId,
                    projectId,
                    userId,
                    userId,
                    userId,
                    filtersJson,
                    displayFiltersJson,
                    displayPropsJson);
            row =
                    dsl.fetchOne(
                            "SELECT id, created_at, updated_at, workspace_id, project_id, user_id, "
                                    + "filters::text AS filters_json, display_filters::text AS display_filters_json, "
                                    + "display_properties::text AS display_properties_json, "
                                    + "rich_filters::text AS rich_filters_json, preferences::text AS preferences_json, sort_order "
                                    + "FROM public.project_user_properties WHERE id = ?",
                            id);
        }
        return toProjectUserPropertyDto(row);
    }

    private Map<String, Object> updateProjectUserPropertiesRow(
            UUID workspaceId, UUID projectId, UUID userId, Map<String, Object> body)
            throws Exception {
        Map<String, Object> current =
                loadOrCreateProjectUserProperties(workspaceId, projectId, userId);
        UUID id = (UUID) current.get("id");
        Object filters = body.containsKey("filters") ? body.get("filters") : current.get("filters");
        Object displayFilters =
                body.containsKey("display_filters")
                        ? body.get("display_filters")
                        : current.get("display_filters");
        Object displayProps =
                body.containsKey("display_properties")
                        ? body.get("display_properties")
                        : current.get("display_properties");
        Object richFilters =
                body.containsKey("rich_filters")
                        ? body.get("rich_filters")
                        : current.get("rich_filters");
        Object preferences =
                body.containsKey("preferences")
                        ? body.get("preferences")
                        : current.get("preferences");
        dsl.execute(
                "UPDATE public.project_user_properties "
                        + "SET filters = ?::jsonb, display_filters = ?::jsonb, display_properties = ?::jsonb, "
                        + "rich_filters = ?::jsonb, preferences = ?::jsonb, updated_at = NOW(), updated_by_id = ? "
                        + "WHERE id = ?",
                objectMapper.writeValueAsString(filters != null ? filters : Map.of()),
                objectMapper.writeValueAsString(displayFilters != null ? displayFilters : Map.of()),
                objectMapper.writeValueAsString(displayProps != null ? displayProps : Map.of()),
                objectMapper.writeValueAsString(richFilters != null ? richFilters : Map.of()),
                objectMapper.writeValueAsString(preferences != null ? preferences : Map.of()),
                userId,
                id);
        return loadOrCreateProjectUserProperties(workspaceId, projectId, userId);
    }

    private Map<String, Object> toProjectUserPropertyDto(Record r) throws Exception {
        TypeReference<Map<String, Object>> mapType = new TypeReference<>() {};
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("created_at", r.get("created_at"));
        m.put("updated_at", r.get("updated_at"));
        m.put("workspace", r.get("workspace_id"));
        m.put("project", r.get("project_id"));
        m.put("user", r.get("user_id"));
        m.put("filters", objectMapper.readValue(r.get("filters_json", String.class), mapType));
        m.put(
                "display_filters",
                objectMapper.readValue(r.get("display_filters_json", String.class), mapType));
        m.put(
                "display_properties",
                objectMapper.readValue(r.get("display_properties_json", String.class), mapType));
        m.put(
                "rich_filters",
                objectMapper.readValue(r.get("rich_filters_json", String.class), mapType));
        m.put(
                "preferences",
                objectMapper.readValue(r.get("preferences_json", String.class), mapType));
        m.put("sort_order", r.get("sort_order"));
        return m;
    }

    private static String toSlug(String raw) {
        return raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }
}
