/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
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
    private final PlaneRbacService rbac;
    private final DSLContext dsl;

    public AgileController(
            CycleRepository cycleRepository,
            ModuleRepository moduleRepository,
            IssueViewRepository issueViewRepository,
            NotificationRepository notificationRepository,
            PlaneRbacService rbac,
            DSLContext dsl) {
        this.cycleRepository = cycleRepository;
        this.moduleRepository = moduleRepository;
        this.issueViewRepository = issueViewRepository;
        this.notificationRepository = notificationRepository;
        this.rbac = rbac;
        this.dsl = dsl;
    }

    // ==================== CYCLES ====================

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

    // ==================== MODULES ====================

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

    @PostMapping("/projects/{projectId}/modules/{moduleId}/module-issues")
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
        return ResponseEntity.ok(Map.of("total_unread_notifications_count", unread));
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
        m.put("project", c.getProjectId());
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
        m.put("project", mod.getProjectId());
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
        m.put("project", v.getProjectId());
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
        m.put("project", n.getProjectId());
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
