/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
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
import so.plane.domain.repository.EstimatePointRepository;
import so.plane.domain.repository.EstimateRepository;
import so.plane.domain.repository.LabelRepository;
import so.plane.domain.repository.ProjectMemberRepository;
import so.plane.domain.repository.ProjectRepository;
import so.plane.domain.repository.StateRepository;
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
    private final UserRepository userRepository;
    private final PlaneRbacService rbac;
    private final WorkspaceMapper mapper;
    private final DSLContext dsl;

    public ProjectController(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            StateRepository stateRepository,
            LabelRepository labelRepository,
            EstimateRepository estimateRepository,
            EstimatePointRepository estimatePointRepository,
            UserRepository userRepository,
            PlaneRbacService rbac,
            WorkspaceMapper mapper,
            DSLContext dsl) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.stateRepository = stateRepository;
        this.labelRepository = labelRepository;
        this.estimateRepository = estimateRepository;
        this.estimatePointRepository = estimatePointRepository;
        this.userRepository = userRepository;
        this.rbac = rbac;
        this.mapper = mapper;
        this.dsl = dsl;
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

    @GetMapping("/projects")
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
                                    return toProjectDto(p, role);
                                })
                        .filter(m -> m != null)
                        .toList();
        return ResponseEntity.ok(result);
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
                .body(toProjectDto(project, PlaneRbacService.ROLE_ADMIN));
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
        return ResponseEntity.ok(toProjectDto(access.project(), role));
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
        return ResponseEntity.ok(toProjectDto(p, access.effectiveRole()));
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
                        .map(
                                pm ->
                                        mapper.toProjectMember(
                                                pm,
                                                pm.getMemberId() != null
                                                        ? userRepository
                                                                .findById(pm.getMemberId())
                                                                .orElse(null)
                                                        : null))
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

    // ---- States ----

    @GetMapping("/projects/{projectId}/states")
    public ResponseEntity<List<Map<String, Object>>> listStates(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                stateRepository.findAllByProjectIdOrderBySequenceAsc(access.projectId()).stream()
                        .map(mapper::toState)
                        .toList());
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

    @PatchMapping("/projects/{projectId}/states/{pk}")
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
        if (body.containsKey("sequence") && body.get("sequence") != null) {
            st.setSequence(Double.parseDouble(String.valueOf(body.get("sequence"))));
        }
        st = stateRepository.save(st);
        return ResponseEntity.ok(mapper.toState(st));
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

    // ---- Labels ----

    @GetMapping("/projects/{projectId}/labels")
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

    @PostMapping("/projects/{projectId}/labels")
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

    @PatchMapping("/projects/{projectId}/labels/{pk}")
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

    @DeleteMapping("/projects/{projectId}/labels/{pk}")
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

    private Map<String, Object> toProjectDto(ProjectEntity p, Integer memberRole) {
        Long totalMembers =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.project_members WHERE project_id = ? AND is_active = true AND deleted_at IS NULL",
                                p.getId())
                        .into(Long.class);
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
        return mapper.toProject(p, memberRole, totalMembers, totalCycles, totalModules);
    }

    private static String toSlug(String raw) {
        return raw.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }
}
