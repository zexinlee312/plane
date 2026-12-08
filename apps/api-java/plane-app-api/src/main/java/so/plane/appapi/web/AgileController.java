/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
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
import so.plane.appapi.service.IssueQueryService;
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.ProjectAccess;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.CycleEntity;
import so.plane.domain.entity.IssueViewEntity;
import so.plane.domain.entity.ModuleEntity;
import so.plane.domain.entity.NotificationEntity;
import so.plane.domain.repository.CycleRepository;
import so.plane.domain.repository.IssueViewRepository;
import so.plane.domain.repository.ModuleRepository;
import so.plane.domain.repository.NotificationRepository;

/**
 * Mirrors plane.app.urls for Cycles, Modules, Views, Intake, Notifications, and Analytics.
 */
@RestController
@RequestMapping("/api/workspaces/{slug}")
public class AgileController {

    private final CycleRepository cycleRepository;
    private final ModuleRepository moduleRepository;
    private final IssueViewRepository issueViewRepository;
    private final NotificationRepository notificationRepository;
    private final IssueQueryService issueQueryService;
    private final PlaneRbacService rbac;
    private final DSLContext dsl;

    public AgileController(
            CycleRepository cycleRepository,
            ModuleRepository moduleRepository,
            IssueViewRepository issueViewRepository,
            NotificationRepository notificationRepository,
            IssueQueryService issueQueryService,
            PlaneRbacService rbac,
            DSLContext dsl) {
        this.cycleRepository = cycleRepository;
        this.moduleRepository = moduleRepository;
        this.issueViewRepository = issueViewRepository;
        this.notificationRepository = notificationRepository;
        this.issueQueryService = issueQueryService;
        this.rbac = rbac;
        this.dsl = dsl;
    }

    // ==================== CYCLES ====================

    @GetMapping("/cycles")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceCycles(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id FROM public.cycles WHERE workspace_id = ? AND archived_at IS NULL AND deleted_at IS NULL ORDER BY sort_order ASC",
                        access.workspaceId());
        return ResponseEntity.ok(
                rows.stream()
                        .map(r -> cycleRepository.findById(r.get("id", UUID.class)).orElse(null))
                        .filter(c -> c != null)
                        .map(this::toCycleDto)
                        .toList());
    }

    @GetMapping("/projects/{projectId}/cycles")
    public ResponseEntity<List<Map<String, Object>>> listCycles(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                cycleRepository
                        .findAllByProjectIdAndArchivedAtIsNullOrderBySortOrderAsc(access.projectId())
                        .stream()
                        .map(this::toCycleDto)
                        .toList());
    }

    @GetMapping("/projects/{projectId}/cycles/{cycleId}")
    public ResponseEntity<Map<String, Object>> getCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        CycleEntity c =
                cycleRepository
                        .findByIdAndProjectId(cycleId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Cycle not found"));
        return ResponseEntity.ok(toCycleDto(c));
    }

    @PostMapping("/projects/{projectId}/cycles")
    @Transactional
    public ResponseEntity<Map<String, Object>> createCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        if (name.isBlank()) {
            throw PlaneApiException.badRequest("Cycle name is required");
        }
        CycleEntity c = new CycleEntity();
        c.setWorkspaceId(access.workspaceId());
        c.setProjectId(access.projectId());
        c.setOwnedById(principal.getUserId());
        c.setName(name);
        if (body.get("description") != null) c.setDescription(String.valueOf(body.get("description")));
        if (body.get("start_date") != null) {
            c.setStartDate(OffsetDateTime.parse(String.valueOf(body.get("start_date"))));
        }
        if (body.get("end_date") != null) {
            c.setEndDate(OffsetDateTime.parse(String.valueOf(body.get("end_date"))));
        }
        c = cycleRepository.save(c);
        return ResponseEntity.status(HttpStatus.CREATED).body(toCycleDto(c));
    }

    @PatchMapping("/projects/{projectId}/cycles/{cycleId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        CycleEntity c =
                cycleRepository
                        .findByIdAndProjectId(cycleId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Cycle not found"));
        if (body.containsKey("name") && body.get("name") != null) {
            c.setName(String.valueOf(body.get("name")).trim());
        }
        if (body.containsKey("description") && body.get("description") != null) {
            c.setDescription(String.valueOf(body.get("description")));
        }
        c = cycleRepository.save(c);
        return ResponseEntity.ok(toCycleDto(c));
    }

    @DeleteMapping("/projects/{projectId}/cycles/{cycleId}")
    @Transactional
    public ResponseEntity<Void> deleteCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        cycleRepository
                .findByIdAndProjectId(cycleId, access.projectId())
                .ifPresent(
                        c -> {
                            c.softDelete();
                            cycleRepository.save(c);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/projects/{projectId}/cycles/{cycleId}/cycle-issues")
    public ResponseEntity<Map<String, Object>> listCycleIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId,
            @RequestParam Map<String, String> params) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Map<String, String> merged = new HashMap<>(params);
        merged.put("cycle", cycleId.toString());
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(
                        access.workspaceId(), access.projectId(), merged));
    }

    @PostMapping("/projects/{projectId}/cycles/{cycleId}/cycle-issues")
    @Transactional
    public ResponseEntity<Map<String, Object>> addIssuesToCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        if (body.get("issues") instanceof List<?> rawIssues) {
            for (Object item : rawIssues) {
                UUID issueId = UUID.fromString(String.valueOf(item));
                dsl.execute(
                        "UPDATE public.cycle_issues SET deleted_at = NOW(), updated_at = NOW() "
                                + "WHERE issue_id = ? AND deleted_at IS NULL",
                        issueId);
                dsl.execute(
                        "INSERT INTO public.cycle_issues "
                                + "(id, created_at, updated_at, workspace_id, project_id, cycle_id, issue_id, created_by_id, updated_by_id) "
                                + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?)",
                        UUID.randomUUID(),
                        access.workspaceId(),
                        access.projectId(),
                        cycleId,
                        issueId,
                        principal.getUserId(),
                        principal.getUserId());
            }
        }
        return ResponseEntity.ok(Map.of("message", "Issues added to cycle"));
    }

    @DeleteMapping("/projects/{projectId}/cycles/{cycleId}/cycle-issues/{issueId}")
    @Transactional
    public ResponseEntity<Void> removeIssueFromCycle(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        dsl.execute(
                "UPDATE public.cycle_issues SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE cycle_id = ? AND issue_id = ? AND deleted_at IS NULL",
                cycleId,
                issueId);
        return ResponseEntity.noContent().build();
    }

    @RequestMapping(
            path = "/projects/{projectId}/cycles/{cycleId}/user-properties",
            method = {RequestMethod.GET, RequestMethod.PATCH})
    public ResponseEntity<Map<String, Object>> cycleUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID cycleId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(defaultUserFilterProperties());
    }

    // ==================== MODULES ====================

    @GetMapping("/modules")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceModules(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id FROM public.modules WHERE workspace_id = ? AND archived_at IS NULL AND deleted_at IS NULL ORDER BY sort_order ASC",
                        access.workspaceId());
        return ResponseEntity.ok(
                rows.stream()
                        .map(r -> moduleRepository.findById(r.get("id", UUID.class)).orElse(null))
                        .filter(m -> m != null)
                        .map(this::toModuleDto)
                        .toList());
    }

    @GetMapping("/projects/{projectId}/modules")
    public ResponseEntity<List<Map<String, Object>>> listModules(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                moduleRepository
                        .findAllByProjectIdAndArchivedAtIsNullOrderBySortOrderAsc(access.projectId())
                        .stream()
                        .map(this::toModuleDto)
                        .toList());
    }

    @GetMapping("/projects/{projectId}/modules/{moduleId}")
    public ResponseEntity<Map<String, Object>> getModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        ModuleEntity m =
                moduleRepository
                        .findByIdAndProjectId(moduleId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Module not found"));
        return ResponseEntity.ok(toModuleDto(m));
    }

    @PostMapping("/projects/{projectId}/modules")
    @Transactional
    public ResponseEntity<Map<String, Object>> createModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        if (name.isBlank()) {
            throw PlaneApiException.badRequest("Module name is required");
        }
        ModuleEntity m = new ModuleEntity();
        m.setWorkspaceId(access.workspaceId());
        m.setProjectId(access.projectId());
        m.setName(name);
        if (body.get("description") != null) m.setDescription(String.valueOf(body.get("description")));
        if (body.get("status") != null) m.setStatus(String.valueOf(body.get("status")));
        if (body.get("start_date") != null) {
            m.setStartDate(LocalDate.parse(String.valueOf(body.get("start_date"))));
        }
        if (body.get("target_date") != null) {
            m.setTargetDate(LocalDate.parse(String.valueOf(body.get("target_date"))));
        }
        m = moduleRepository.save(m);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModuleDto(m));
    }

    @PatchMapping("/projects/{projectId}/modules/{moduleId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        ModuleEntity m =
                moduleRepository
                        .findByIdAndProjectId(moduleId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Module not found"));
        if (body.containsKey("name") && body.get("name") != null) {
            m.setName(String.valueOf(body.get("name")).trim());
        }
        if (body.containsKey("description")) {
            m.setDescription(
                    body.get("description") != null
                            ? String.valueOf(body.get("description"))
                            : null);
        }
        if (body.containsKey("status") && body.get("status") != null) {
            m.setStatus(String.valueOf(body.get("status")));
        }
        m = moduleRepository.save(m);
        return ResponseEntity.ok(toModuleDto(m));
    }

    @DeleteMapping("/projects/{projectId}/modules/{moduleId}")
    @Transactional
    public ResponseEntity<Void> deleteModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        moduleRepository
                .findByIdAndProjectId(moduleId, access.projectId())
                .ifPresent(
                        m -> {
                            m.softDelete();
                            moduleRepository.save(m);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/projects/{projectId}/modules/{moduleId}/issues")
    public ResponseEntity<Map<String, Object>> listModuleIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId,
            @RequestParam Map<String, String> params) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Map<String, String> merged = new HashMap<>(params);
        merged.put("module", moduleId.toString());
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(
                        access.workspaceId(), access.projectId(), merged));
    }

    @PostMapping({
        "/projects/{projectId}/modules/{moduleId}/module-issues",
        "/projects/{projectId}/modules/{moduleId}/issues"
    })
    @Transactional
    public ResponseEntity<Map<String, Object>> addIssuesToModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        if (body.get("issues") instanceof List<?> rawIssues) {
            for (Object item : rawIssues) {
                UUID issueId = UUID.fromString(String.valueOf(item));
                Long exists =
                        dsl.fetchOne(
                                        "SELECT count(*) FROM public.module_issues WHERE module_id = ? AND issue_id = ? AND deleted_at IS NULL",
                                        moduleId,
                                        issueId)
                                .into(Long.class);
                if (exists == null || exists == 0) {
                    dsl.execute(
                            "INSERT INTO public.module_issues "
                                    + "(id, created_at, updated_at, workspace_id, project_id, module_id, issue_id, created_by_id, updated_by_id) "
                                    + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?)",
                            UUID.randomUUID(),
                            access.workspaceId(),
                            access.projectId(),
                            moduleId,
                            issueId,
                            principal.getUserId(),
                            principal.getUserId());
                }
            }
        }
        return ResponseEntity.ok(Map.of("message", "Issues added to module"));
    }

    @DeleteMapping("/projects/{projectId}/modules/{moduleId}/issues/{issueId}")
    @Transactional
    public ResponseEntity<Void> removeIssueFromModule(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        dsl.execute(
                "UPDATE public.module_issues SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE module_id = ? AND issue_id = ? AND deleted_at IS NULL",
                moduleId,
                issueId);
        return ResponseEntity.noContent().build();
    }

    @RequestMapping(
            path = "/projects/{projectId}/modules/{moduleId}/user-properties",
            method = {RequestMethod.GET, RequestMethod.PATCH})
    public ResponseEntity<Map<String, Object>> moduleUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID moduleId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(defaultUserFilterProperties());
    }

    // ==================== VIEWS ====================

    @GetMapping("/projects/{projectId}/views")
    public ResponseEntity<List<Map<String, Object>>> listProjectViews(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                issueViewRepository
                        .findAllByProjectIdAndArchivedAtIsNullOrderBySortOrderAsc(access.projectId())
                        .stream()
                        .map(this::toViewDto)
                        .toList());
    }

    @GetMapping("/projects/{projectId}/views/{viewId}")
    public ResponseEntity<Map<String, Object>> getProjectView(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID viewId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        IssueViewEntity v =
                issueViewRepository
                        .findById(viewId)
                        .filter(
                                view ->
                                        access.projectId().equals(view.getProjectId())
                                                && view.getDeletedAt() == null)
                        .orElseThrow(() -> PlaneApiException.notFound("View not found"));
        return ResponseEntity.ok(toViewDto(v));
    }

    @GetMapping("/projects/{projectId}/views/{viewId}/issues")
    public ResponseEntity<Map<String, Object>> listProjectViewIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID viewId,
            @RequestParam Map<String, String> params) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        issueViewRepository
                .findById(viewId)
                .filter(
                        view ->
                                access.projectId().equals(view.getProjectId())
                                        && view.getDeletedAt() == null)
                .orElseThrow(() -> PlaneApiException.notFound("View not found"));
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(
                        access.workspaceId(), access.projectId(), params));
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/projects/{projectId}/views")
    @Transactional
    public ResponseEntity<Map<String, Object>> createProjectView(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        IssueViewEntity v = new IssueViewEntity();
        v.setWorkspaceId(access.workspaceId());
        v.setProjectId(access.projectId());
        v.setOwnedById(principal.getUserId());
        v.setName(body.get("name") != null ? String.valueOf(body.get("name")) : "Untitled View");
        if (body.get("description") != null) v.setDescription(String.valueOf(body.get("description")));
        if (body.get("filters") instanceof Map<?, ?> m) v.setFilters((Map<String, Object>) m);
        if (body.get("display_filters") instanceof Map<?, ?> m) {
            v.setDisplayFilters((Map<String, Object>) m);
        }
        if (body.get("display_properties") instanceof Map<?, ?> m) {
            v.setDisplayProperties((Map<String, Object>) m);
        }
        v = issueViewRepository.save(v);
        return ResponseEntity.status(HttpStatus.CREATED).body(toViewDto(v));
    }

    @SuppressWarnings("unchecked")
    @PatchMapping("/projects/{projectId}/views/{viewId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateProjectView(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID viewId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        IssueViewEntity v =
                issueViewRepository
                        .findById(viewId)
                        .filter(view -> access.projectId().equals(view.getProjectId()))
                        .orElseThrow(() -> PlaneApiException.notFound("View not found"));
        if (body.containsKey("name") && body.get("name") != null) {
            v.setName(String.valueOf(body.get("name")));
        }
        if (body.containsKey("description")) {
            v.setDescription(
                    body.get("description") != null
                            ? String.valueOf(body.get("description"))
                            : null);
        }
        if (body.get("filters") instanceof Map<?, ?> m) v.setFilters((Map<String, Object>) m);
        if (body.get("display_filters") instanceof Map<?, ?> m) {
            v.setDisplayFilters((Map<String, Object>) m);
        }
        if (body.get("display_properties") instanceof Map<?, ?> m) {
            v.setDisplayProperties((Map<String, Object>) m);
        }
        v = issueViewRepository.save(v);
        return ResponseEntity.ok(toViewDto(v));
    }

    @DeleteMapping("/projects/{projectId}/views/{viewId}")
    @Transactional
    public ResponseEntity<Void> deleteProjectView(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID viewId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        issueViewRepository
                .findById(viewId)
                .filter(view -> access.projectId().equals(view.getProjectId()))
                .ifPresent(
                        v -> {
                            v.softDelete();
                            issueViewRepository.save(v);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/views")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceViews(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                issueViewRepository
                        .findAllByWorkspaceIdAndProjectIdIsNullAndArchivedAtIsNullOrderBySortOrderAsc(
                                access.workspaceId())
                        .stream()
                        .map(this::toViewDto)
                        .toList());
    }

    @GetMapping("/views/{viewId}")
    public ResponseEntity<Map<String, Object>> getWorkspaceView(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID viewId) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        IssueViewEntity v =
                issueViewRepository
                        .findById(viewId)
                        .filter(
                                view ->
                                        access.workspaceId().equals(view.getWorkspaceId())
                                                && view.getDeletedAt() == null)
                        .orElseThrow(() -> PlaneApiException.notFound("View not found"));
        return ResponseEntity.ok(toViewDto(v));
    }

    @GetMapping("/projects/{projectId}/inbox-issues")
    public ResponseEntity<Map<String, Object>> listInboxIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                so.plane.common.pagination.CursorPageResponse.envelope(
                        List.of(), 0L, 0, 100, 0, null, null));
    }

    // ==================== NOTIFICATIONS ====================

    @GetMapping("/users/notifications")
    public ResponseEntity<List<Map<String, Object>>> listNotifications(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                notificationRepository
                        .findAllByWorkspaceIdAndReceiverIdAndArchivedAtIsNullOrderByCreatedAtDesc(
                                access.workspaceId(), principal.getUserId())
                        .stream()
                        .map(this::toNotificationDto)
                        .toList());
    }

    @GetMapping("/users/notifications/unread")
    public ResponseEntity<Map<String, Long>> unreadNotificationsCount(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        long unread =
                notificationRepository
                        .countByWorkspaceIdAndReceiverIdAndReadAtIsNullAndArchivedAtIsNull(
                                access.workspaceId(), principal.getUserId());
        return ResponseEntity.ok(
                Map.of(
                        "total_unread_notifications_count",
                        unread,
                        "mention_unread_notifications_count",
                        0L));
    }

    @PostMapping("/users/notifications/{pk}/read")
    @Transactional
    public ResponseEntity<Map<String, Object>> markNotificationRead(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        NotificationEntity n =
                notificationRepository
                        .findByIdAndWorkspaceIdAndReceiverId(
                                pk, access.workspaceId(), principal.getUserId())
                        .orElseThrow(() -> PlaneApiException.notFound("Notification not found"));
        n.setReadAt(OffsetDateTime.now(ZoneOffset.UTC));
        n = notificationRepository.save(n);
        return ResponseEntity.ok(toNotificationDto(n));
    }

    // ==================== ANALYTICS ====================

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> workspaceAnalytics(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam(name = "x_axis", defaultValue = "state_group") String xAxis) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        String sql =
                switch (xAxis) {
                    case "priority" ->
                            "SELECT i.priority AS dimension, count(*) AS count FROM public.issues i "
                                    + "WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.is_draft = false "
                                    + "GROUP BY i.priority";
                    default ->
                            "SELECT COALESCE(s.\"group\", 'unknown') AS dimension, count(*) AS count "
                                    + "FROM public.issues i LEFT JOIN public.states s ON s.id = i.state_id "
                                    + "WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.is_draft = false "
                                    + "GROUP BY s.\"group\"";
                };
        List<Record> rows = dsl.fetch(sql, access.workspaceId());
        Map<String, Long> distribution = new LinkedHashMap<>();
        long total = 0L;
        for (Record r : rows) {
            long c = r.get("count", Long.class);
            distribution.put(String.valueOf(r.get("dimension")), c);
            total += c;
        }
        return ResponseEntity.ok(
                Map.of("total", total, "x_axis", xAxis, "distribution", distribution));
    }

    @GetMapping("/advance-analytics")
    public ResponseEntity<Map<String, Object>> workspaceAdvanceAnalytics(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam(name = "tab", defaultValue = "overview") String tab,
            @RequestParam(name = "project_ids", required = false) String projectIdsCsv) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        UUID filterProjectId = parseFirstUuid(projectIdsCsv);
        if ("work-items".equals(tab) || "custom-work-items".equals(tab)) {
            return ResponseEntity.ok(computeWorkItemsStats(access.workspaceId(), filterProjectId));
        }
        Long totalUsers =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspace_members WHERE workspace_id = ? AND is_active = true AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Long totalAdmins =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspace_members WHERE workspace_id = ? AND role = 20 AND is_active = true AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Long totalMembers =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspace_members WHERE workspace_id = ? AND role = 15 AND is_active = true AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Long totalGuests =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspace_members WHERE workspace_id = ? AND role = 5 AND is_active = true AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Long totalProjects =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.projects WHERE workspace_id = ? AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Long totalCycles =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.cycles WHERE workspace_id = ? AND deleted_at IS NULL",
                                access.workspaceId())
                        .into(Long.class);
        Map<String, Object> workItemStats =
                computeWorkItemsStats(access.workspaceId(), filterProjectId);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total_users", Map.of("count", totalUsers != null ? totalUsers : 0L));
        resp.put("total_admins", Map.of("count", totalAdmins != null ? totalAdmins : 0L));
        resp.put("total_members", Map.of("count", totalMembers != null ? totalMembers : 0L));
        resp.put("total_guests", Map.of("count", totalGuests != null ? totalGuests : 0L));
        resp.put("total_projects", Map.of("count", totalProjects != null ? totalProjects : 0L));
        resp.put("total_work_items", workItemStats.get("total_work_items"));
        resp.put("total_cycles", Map.of("count", totalCycles != null ? totalCycles : 0L));
        resp.put("total_intake", Map.of("count", 0L));
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/projects/{projectId}/advance-analytics")
    public ResponseEntity<Map<String, Object>> projectAdvanceAnalytics(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                computeWorkItemsStats(access.workspaceId(), access.projectId()));
    }

    @GetMapping({
        "/advance-analytics-stats",
        "/projects/{projectId}/advance-analytics-stats"
    })
    public ResponseEntity<List<Map<String, Object>>> advanceAnalyticsStats(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable(required = false) UUID projectId) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT p.id AS project_id, p.name AS project__name, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'cancelled') AS cancelled_work_items, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'completed') AS completed_work_items, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'backlog') AS backlog_work_items, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'unstarted') AS un_started_work_items, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'started') AS started_work_items "
                                + "FROM public.projects p "
                                + "LEFT JOIN public.issues i ON i.project_id = p.id AND i.deleted_at IS NULL AND i.is_draft = false AND i.archived_at IS NULL "
                                + "LEFT JOIN public.states s ON s.id = i.state_id "
                                + "WHERE p.workspace_id = ? AND p.deleted_at IS NULL "
                                + (projectId != null ? "AND p.id = ? " : "")
                                + "GROUP BY p.id, p.name",
                        projectId != null
                                ? new Object[] {ws.workspaceId(), projectId}
                                : new Object[] {ws.workspaceId()});
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("project_id", r.get("project_id"));
                                    m.put("project__name", r.get("project__name"));
                                    m.put("cancelled_work_items", r.get("cancelled_work_items"));
                                    m.put("completed_work_items", r.get("completed_work_items"));
                                    m.put("backlog_work_items", r.get("backlog_work_items"));
                                    m.put("un_started_work_items", r.get("un_started_work_items"));
                                    m.put("started_work_items", r.get("started_work_items"));
                                    return m;
                                })
                        .toList());
    }

    @GetMapping({
        "/advance-analytics-charts",
        "/projects/{projectId}/advance-analytics-charts"
    })
    public ResponseEntity<Map<String, Object>> advanceAnalyticsCharts(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable(required = false) UUID projectId) {
        rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(Map.of("data", List.of(), "schema", Map.of()));
    }

    private Map<String, Object> computeWorkItemsStats(UUID workspaceId, UUID projectId) {
        String filter =
                "WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.is_draft = false AND i.archived_at IS NULL"
                        + (projectId != null ? " AND i.project_id = ?" : "");
        Object[] args =
                projectId != null
                        ? new Object[] {workspaceId, projectId}
                        : new Object[] {workspaceId};
        Record r =
                dsl.fetchOne(
                        "SELECT "
                                + "count(i.id) AS total_cnt, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'started') AS started_cnt, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'backlog') AS backlog_cnt, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'unstarted') AS unstarted_cnt, "
                                + "count(i.id) FILTER (WHERE s.\"group\" = 'completed') AS completed_cnt "
                                + "FROM public.issues i LEFT JOIN public.states s ON s.id = i.state_id "
                                + filter,
                        args);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total_work_items", Map.of("count", r != null ? r.get("total_cnt", Long.class) : 0L));
        resp.put(
                "started_work_items",
                Map.of("count", r != null ? r.get("started_cnt", Long.class) : 0L));
        resp.put(
                "backlog_work_items",
                Map.of("count", r != null ? r.get("backlog_cnt", Long.class) : 0L));
        resp.put(
                "un_started_work_items",
                Map.of("count", r != null ? r.get("unstarted_cnt", Long.class) : 0L));
        resp.put(
                "completed_work_items",
                Map.of("count", r != null ? r.get("completed_cnt", Long.class) : 0L));
        return resp;
    }

    private static UUID parseFirstUuid(String csv) {
        if (csv == null || csv.isBlank()) return null;
        String first = csv.split(",")[0].trim();
        try {
            return UUID.fromString(first);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Map<String, Object> defaultUserFilterProperties() {
        return Map.of(
                "filters",
                Map.of(),
                "display_filters",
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
                        true),
                "display_properties",
                Map.of("key", true, "state", true, "priority", true, "assignee", true),
                "rich_filters",
                Map.of());
    }

    private Map<String, Object> toCycleDto(CycleEntity c) {
        Long totalIssues =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.cycle_issues WHERE cycle_id = ? AND deleted_at IS NULL",
                                c.getId())
                        .into(Long.class);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("created_at", c.getCreatedAt());
        m.put("updated_at", c.getUpdatedAt());
        m.put("workspace", c.getWorkspaceId());
        m.put("workspace_id", c.getWorkspaceId());
        m.put("project", c.getProjectId());
        m.put("project_id", c.getProjectId());
        m.put("owned_by", c.getOwnedById());
        m.put("name", c.getName());
        m.put("description", c.getDescription());
        m.put("start_date", c.getStartDate());
        m.put("end_date", c.getEndDate());
        m.put("sort_order", c.getSortOrder());
        m.put("archived_at", c.getArchivedAt());
        m.put("total_issues", totalIssues != null ? totalIssues : 0L);
        return m;
    }

    private Map<String, Object> toModuleDto(ModuleEntity mod) {
        Long totalIssues =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.module_issues WHERE module_id = ? AND deleted_at IS NULL",
                                mod.getId())
                        .into(Long.class);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", mod.getId());
        m.put("created_at", mod.getCreatedAt());
        m.put("updated_at", mod.getUpdatedAt());
        m.put("workspace", mod.getWorkspaceId());
        m.put("workspace_id", mod.getWorkspaceId());
        m.put("project", mod.getProjectId());
        m.put("project_id", mod.getProjectId());
        m.put("lead", mod.getLeadId());
        m.put("name", mod.getName());
        m.put("description", mod.getDescription());
        m.put("status", mod.getStatus());
        m.put("start_date", mod.getStartDate());
        m.put("target_date", mod.getTargetDate());
        m.put("sort_order", mod.getSortOrder());
        m.put("archived_at", mod.getArchivedAt());
        m.put("total_issues", totalIssues != null ? totalIssues : 0L);
        return m;
    }

    private Map<String, Object> toViewDto(IssueViewEntity v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.getId());
        m.put("created_at", v.getCreatedAt());
        m.put("updated_at", v.getUpdatedAt());
        m.put("workspace", v.getWorkspaceId());
        m.put("workspace_id", v.getWorkspaceId());
        m.put("project", v.getProjectId());
        m.put("project_id", v.getProjectId());
        m.put("owned_by", v.getOwnedById());
        m.put("name", v.getName());
        m.put("description", v.getDescription());
        m.put("access", v.getAccess());
        m.put("filters", v.getFilters());
        m.put("display_filters", v.getDisplayFilters());
        m.put("display_properties", v.getDisplayProperties());
        m.put("sort_order", v.getSortOrder());
        m.put("is_locked", v.isLocked());
        return m;
    }

    private Map<String, Object> toNotificationDto(NotificationEntity n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", n.getId());
        m.put("created_at", n.getCreatedAt());
        m.put("workspace", n.getWorkspaceId());
        m.put("workspace_id", n.getWorkspaceId());
        m.put("project", n.getProjectId());
        m.put("project_id", n.getProjectId());
        m.put("receiver", n.getReceiverId());
        m.put("triggered_by", n.getTriggeredById());
        m.put("entity_identifier", n.getEntityIdentifier());
        m.put("entity_name", n.getEntityName());
        m.put("title", n.getTitle());
        m.put("message_html", n.getMessageHtml());
        m.put("read_at", n.getReadAt());
        return m;
    }
}
