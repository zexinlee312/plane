/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import so.plane.appapi.service.IssueQueryService;
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.ProjectAccess;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.IssueEntity;
import so.plane.domain.entity.StateEntity;
import so.plane.domain.repository.IssueRepository;
import so.plane.domain.repository.StateRepository;

/**
 * Mirrors plane.app.urls.issue and plane.app.urls.search.
 */
@RestController
@RequestMapping("/api/workspaces/{slug}")
public class IssueController {

    private final IssueRepository issueRepository;
    private final StateRepository stateRepository;
    private final IssueQueryService issueQueryService;
    private final PlaneRbacService rbac;
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public IssueController(
            IssueRepository issueRepository,
            StateRepository stateRepository,
            IssueQueryService issueQueryService,
            PlaneRbacService rbac,
            DSLContext dsl,
            ObjectMapper objectMapper) {
        this.issueRepository = issueRepository;
        this.stateRepository = stateRepository;
        this.issueQueryService = issueQueryService;
        this.rbac = rbac;
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @GetMapping({
        "/projects/{projectId}/issues",
        "/projects/{projectId}/issues-detail",
        "/projects/{projectId}/v2/issues"
    })
    public ResponseEntity<Map<String, Object>> listProjectIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam Map<String, String> params) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(
                        access.workspaceId(), access.projectId(), params));
    }

    @GetMapping("/projects/{projectId}/issues/list")
    public ResponseEntity<List<Map<String, Object>>> listProjectIssuesByIds(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam(name = "issues", required = false) String issuesCsv) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        if (issuesCsv == null || issuesCsv.isBlank()) {
            return ResponseEntity.ok(List.of());
        }
        List<UUID> ids =
                java.util.Arrays.stream(issuesCsv.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(UUID::fromString)
                        .toList();
        return ResponseEntity.ok(
                issueQueryService.fetchIssuesByIds(
                        access.workspaceId(), access.projectId(), ids));
    }

    @GetMapping({"/issues", "/issues-detail"})
    public ResponseEntity<Map<String, Object>> listWorkspaceIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam Map<String, String> params) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(access.workspaceId(), null, params));
    }

    @GetMapping("/my-issues")
    public ResponseEntity<Map<String, Object>> listMyIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam Map<String, String> params) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        Map<String, String> merged = new LinkedHashMap<>(params);
        merged.putIfAbsent("assignees", principal.getUserId().toString());
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(access.workspaceId(), null, merged));
    }

    @GetMapping("/user-issues/{userId}")
    public ResponseEntity<Map<String, Object>> listUserIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID userId,
            @RequestParam Map<String, String> params) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        Map<String, String> merged = new LinkedHashMap<>(params);
        merged.putIfAbsent("assignees", userId.toString());
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(access.workspaceId(), null, merged));
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/projects/{projectId}/issues")
    @Transactional
    public ResponseEntity<Map<String, Object>> createIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        if (name.isBlank()) {
            throw PlaneApiException.badRequest("Issue name is required");
        }

        IssueEntity issue = new IssueEntity();
        issue.setWorkspaceId(access.workspaceId());
        issue.setProjectId(access.projectId());
        issue.setName(name);
        issue.setSequenceId(issueQueryService.allocateNextSequenceId(access.projectId()));

        if (body.get("state") != null) {
            issue.setStateId(UUID.fromString(String.valueOf(body.get("state"))));
        } else if (body.get("state_id") != null) {
            issue.setStateId(UUID.fromString(String.valueOf(body.get("state_id"))));
        } else {
            stateRepository
                    .findFirstByProjectIdAndIsDefaultTrue(access.projectId())
                    .map(StateEntity::getId)
                    .ifPresent(issue::setStateId);
        }

        if (body.get("priority") != null) {
            issue.setPriority(String.valueOf(body.get("priority")));
        }
        if (body.get("description_html") != null) {
            String html = String.valueOf(body.get("description_html"));
            issue.setDescriptionHtml(html);
            issue.setDescriptionStripped(IssueQueryService.stripHtml(html));
        }
        if (body.get("description_json") instanceof Map<?, ?> m) {
            issue.setDescriptionJson((Map<String, Object>) m);
        }
        if (body.get("parent") != null) {
            issue.setParentId(UUID.fromString(String.valueOf(body.get("parent"))));
        }
        if (body.get("start_date") != null && !String.valueOf(body.get("start_date")).isBlank()) {
            issue.setStartDate(LocalDate.parse(String.valueOf(body.get("start_date"))));
        }
        if (body.get("target_date") != null && !String.valueOf(body.get("target_date")).isBlank()) {
            issue.setTargetDate(LocalDate.parse(String.valueOf(body.get("target_date"))));
        }
        if (body.get("sort_order") != null) {
            issue.setSortOrder(Double.parseDouble(String.valueOf(body.get("sort_order"))));
        }
        if (body.get("estimate_point") != null) {
            issue.setEstimatePointId(UUID.fromString(String.valueOf(body.get("estimate_point"))));
        }
        if (body.get("is_draft") != null) {
            issue.setDraft(Boolean.parseBoolean(String.valueOf(body.get("is_draft"))));
        }

        issue = issueRepository.save(issue);

        if (body.get("assignee_ids") instanceof List<?> rawAssignees) {
            List<UUID> ids =
                    rawAssignees.stream().map(o -> UUID.fromString(String.valueOf(o))).toList();
            issueQueryService.syncAssignees(
                    access.workspaceId(), access.projectId(), issue.getId(), ids, principal.getUserId());
        }
        if (body.get("label_ids") instanceof List<?> rawLabels) {
            List<UUID> ids =
                    rawLabels.stream().map(o -> UUID.fromString(String.valueOf(o))).toList();
            issueQueryService.syncLabels(
                    access.workspaceId(), access.projectId(), issue.getId(), ids, principal.getUserId());
        }

        issueQueryService.recordActivity(
                access.workspaceId(),
                access.projectId(),
                issue.getId(),
                principal.getUserId(),
                "created",
                null,
                null,
                issue.getName(),
                "created the issue");

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(issueQueryService.toIssueDetail(issue));
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}")
    public ResponseEntity<Map<String, Object>> getIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        IssueEntity issue =
                issueRepository
                        .findByIdAndProjectId(issueId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Issue not found"));
        return ResponseEntity.ok(issueQueryService.toIssueDetail(issue));
    }

    @SuppressWarnings("unchecked")
    @PatchMapping("/projects/{projectId}/issues/{issueId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        IssueEntity issue =
                issueRepository
                        .findByIdAndProjectId(issueId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Issue not found"));

        if (body.containsKey("name") && body.get("name") != null) {
            String oldName = issue.getName();
            String newName = String.valueOf(body.get("name")).trim();
            issue.setName(newName);
            issueQueryService.recordActivity(
                    access.workspaceId(),
                    access.projectId(),
                    issue.getId(),
                    principal.getUserId(),
                    "updated",
                    "name",
                    oldName,
                    newName,
                    "updated the name");
        }
        if (body.containsKey("state") || body.containsKey("state_id")) {
            Object rawState = body.containsKey("state") ? body.get("state") : body.get("state_id");
            String oldState = issue.getStateId() != null ? issue.getStateId().toString() : null;
            UUID newStateId = rawState != null ? UUID.fromString(String.valueOf(rawState)) : null;
            issue.setStateId(newStateId);
            if (newStateId != null) {
                StateEntity targetState = stateRepository.findById(newStateId).orElse(null);
                if (targetState != null) {
                    if ("completed".equals(targetState.getGroup())) {
                        issue.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
                    } else {
                        issue.setCompletedAt(null);
                    }
                }
            }
            issueQueryService.recordActivity(
                    access.workspaceId(),
                    access.projectId(),
                    issue.getId(),
                    principal.getUserId(),
                    "updated",
                    "state",
                    oldState,
                    newStateId != null ? newStateId.toString() : null,
                    "updated the state");
        }
        if (body.containsKey("priority") && body.get("priority") != null) {
            String oldPriority = issue.getPriority();
            issue.setPriority(String.valueOf(body.get("priority")));
            issueQueryService.recordActivity(
                    access.workspaceId(),
                    access.projectId(),
                    issue.getId(),
                    principal.getUserId(),
                    "updated",
                    "priority",
                    oldPriority,
                    issue.getPriority(),
                    "updated the priority");
        }
        if (body.containsKey("description_html") && body.get("description_html") != null) {
            String html = String.valueOf(body.get("description_html"));
            issue.setDescriptionHtml(html);
            issue.setDescriptionStripped(IssueQueryService.stripHtml(html));
        }
        if (body.get("description_json") instanceof Map<?, ?> m) {
            issue.setDescriptionJson((Map<String, Object>) m);
        }
        if (body.containsKey("parent")) {
            issue.setParentId(
                    body.get("parent") != null
                            ? UUID.fromString(String.valueOf(body.get("parent")))
                            : null);
        }
        if (body.containsKey("sort_order") && body.get("sort_order") != null) {
            issue.setSortOrder(Double.parseDouble(String.valueOf(body.get("sort_order"))));
        }
        if (body.containsKey("start_date")) {
            issue.setStartDate(
                    body.get("start_date") != null && !String.valueOf(body.get("start_date")).isBlank()
                            ? LocalDate.parse(String.valueOf(body.get("start_date")))
                            : null);
        }
        if (body.containsKey("target_date")) {
            issue.setTargetDate(
                    body.get("target_date") != null && !String.valueOf(body.get("target_date")).isBlank()
                            ? LocalDate.parse(String.valueOf(body.get("target_date")))
                            : null);
        }

        issue = issueRepository.save(issue);

        if (body.get("assignee_ids") instanceof List<?> rawAssignees) {
            List<UUID> ids =
                    rawAssignees.stream().map(o -> UUID.fromString(String.valueOf(o))).toList();
            issueQueryService.syncAssignees(
                    access.workspaceId(), access.projectId(), issue.getId(), ids, principal.getUserId());
        }
        if (body.get("label_ids") instanceof List<?> rawLabels) {
            List<UUID> ids =
                    rawLabels.stream().map(o -> UUID.fromString(String.valueOf(o))).toList();
            issueQueryService.syncLabels(
                    access.workspaceId(), access.projectId(), issue.getId(), ids, principal.getUserId());
        }

        return ResponseEntity.ok(issueQueryService.toIssueDetail(issue));
    }

    @DeleteMapping("/projects/{projectId}/issues/{issueId}")
    @Transactional
    public ResponseEntity<Void> deleteIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        IssueEntity issue =
                issueRepository
                        .findByIdAndProjectId(issueId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Issue not found"));
        issue.softDelete();
        issueRepository.save(issue);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/projects/{projectId}/bulk-delete-issues")
    @Transactional
    public ResponseEntity<Void> bulkDeleteIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        if (body.get("issue_ids") instanceof List<?> rawIds && !rawIds.isEmpty()) {
            UUID[] ids =
                    rawIds.stream()
                            .map(o -> UUID.fromString(String.valueOf(o)))
                            .toArray(UUID[]::new);
            dsl.execute(
                    "UPDATE public.issues SET deleted_at = NOW(), updated_at = NOW() "
                            + "WHERE project_id = ? AND id = ANY(?) AND deleted_at IS NULL",
                    access.projectId(),
                    ids);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/projects/{projectId}/issues/{issueId}/archive")
    @Transactional
    public ResponseEntity<Map<String, Object>> archiveIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        IssueEntity issue =
                issueRepository
                        .findByIdAndProjectId(issueId, access.projectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Issue not found"));
        issue.setArchivedAt(LocalDate.now(ZoneOffset.UTC));
        issueRepository.save(issue);
        return ResponseEntity.ok(Map.of("archived_at", issue.getArchivedAt()));
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/sub-issues")
    public ResponseEntity<Map<String, Object>> listSubIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> subs =
                issueRepository
                        .findAllByProjectIdAndParentIdOrderBySortOrderAsc(
                                access.projectId(), issueId)
                        .stream()
                        .map(issueQueryService::toIssueDetail)
                        .toList();
        return ResponseEntity.ok(Map.of("sub_issues", subs));
    }

    // ---- Comments ----

    @GetMapping("/projects/{projectId}/issues/{issueId}/comments")
    public ResponseEntity<List<Map<String, Object>>> listComments(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, created_at, updated_at, comment_html, comment_stripped, "
                                + "access, actor_id, issue_id, project_id, workspace_id, edited_at "
                                + "FROM public.issue_comments "
                                + "WHERE project_id = ? AND issue_id = ? AND deleted_at IS NULL "
                                + "ORDER BY created_at ASC",
                        access.projectId(),
                        issueId);
        List<Map<String, Object>> result =
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    m.put("comment_html", r.get("comment_html"));
                                    m.put("comment_stripped", r.get("comment_stripped"));
                                    m.put("access", r.get("access"));
                                    m.put("actor", r.get("actor_id"));
                                    m.put("issue", r.get("issue_id"));
                                    m.put("project", r.get("project_id"));
                                    m.put("workspace", r.get("workspace_id"));
                                    m.put("edited_at", r.get("edited_at"));
                                    return m;
                                })
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/projects/{projectId}/issues/{issueId}/comments")
    @Transactional
    public ResponseEntity<Map<String, Object>> createComment(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @RequestBody Map<String, Object> body) throws Exception {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        String html =
                body.get("comment_html") != null ? String.valueOf(body.get("comment_html")) : "<p></p>";
        String stripped = IssueQueryService.stripHtml(html);
        String accessType =
                body.get("access") != null ? String.valueOf(body.get("access")) : "INTERNAL";
        String jsonStr =
                body.get("comment_json") != null
                        ? objectMapper.writeValueAsString(body.get("comment_json"))
                        : "{}";
        UUID commentId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        dsl.execute(
                "INSERT INTO public.issue_comments "
                        + "(id, created_at, updated_at, workspace_id, project_id, issue_id, actor_id, "
                        + "created_by_id, updated_by_id, comment_html, comment_stripped, comment_json, "
                        + "attachments, access) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ARRAY[]::varchar[], ?)",
                commentId,
                access.workspaceId(),
                access.projectId(),
                issueId,
                principal.getUserId(),
                principal.getUserId(),
                principal.getUserId(),
                html,
                stripped,
                jsonStr,
                accessType);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", commentId);
        m.put("created_at", now);
        m.put("updated_at", now);
        m.put("comment_html", html);
        m.put("comment_stripped", stripped);
        m.put("access", accessType);
        m.put("actor", principal.getUserId());
        m.put("issue", issueId);
        return ResponseEntity.status(HttpStatus.CREATED).body(m);
    }

    @DeleteMapping("/projects/{projectId}/issues/{issueId}/comments/{commentId}")
    @Transactional
    public ResponseEntity<Void> deleteComment(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @PathVariable UUID commentId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        dsl.execute(
                "UPDATE public.issue_comments SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE id = ? AND project_id = ? AND issue_id = ? AND deleted_at IS NULL",
                commentId,
                access.projectId(),
                issueId);
        return ResponseEntity.noContent().build();
    }

    // ---- Links, Relations & History ----

    @GetMapping("/projects/{projectId}/issues/{issueId}/issue-links")
    public ResponseEntity<List<Map<String, Object>>> listLinks(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, created_at, updated_at, title, url, issue_id FROM public.issue_links "
                                + "WHERE project_id = ? AND issue_id = ? AND deleted_at IS NULL ORDER BY created_at DESC",
                        access.projectId(),
                        issueId);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    m.put("title", r.get("title"));
                                    m.put("url", r.get("url"));
                                    m.put("issue", r.get("issue_id"));
                                    return m;
                                })
                        .toList());
    }

    @PostMapping("/projects/{projectId}/issues/{issueId}/issue-links")
    @Transactional
    public ResponseEntity<Map<String, Object>> createLink(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        String url = body.get("url") != null ? String.valueOf(body.get("url")).trim() : "";
        if (url.isBlank()) {
            throw PlaneApiException.badRequest("URL is required");
        }
        String title = body.get("title") != null ? String.valueOf(body.get("title")) : null;
        UUID linkId = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO public.issue_links "
                        + "(id, created_at, updated_at, workspace_id, project_id, issue_id, "
                        + "created_by_id, updated_by_id, title, url, metadata) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?, ?, '{}'::jsonb)",
                linkId,
                access.workspaceId(),
                access.projectId(),
                issueId,
                principal.getUserId(),
                principal.getUserId(),
                title,
                url);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", linkId);
        m.put("title", title);
        m.put("url", url);
        m.put("issue", issueId);
        return ResponseEntity.status(HttpStatus.CREATED).body(m);
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/history")
    public ResponseEntity<List<Map<String, Object>>> listHistory(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT a.id, a.created_at, a.verb, a.field, a.old_value, a.new_value, "
                                + "a.comment, a.actor_id, a.epoch, "
                                + "u.display_name, u.first_name, u.last_name, u.avatar, u.email "
                                + "FROM public.issue_activities a "
                                + "LEFT JOIN public.users u ON u.id = a.actor_id "
                                + "WHERE a.project_id = ? AND a.issue_id = ? AND a.deleted_at IS NULL "
                                + "ORDER BY a.created_at ASC",
                        access.projectId(),
                        issueId);
        Map<String, Object> wsDetail =
                Map.of(
                        "id",
                        access.workspaceId(),
                        "slug",
                        slug,
                        "name",
                        slug);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("verb", r.get("verb"));
                                    m.put("field", r.get("field"));
                                    m.put("old_value", r.get("old_value"));
                                    m.put("new_value", r.get("new_value"));
                                    m.put("comment", r.get("comment"));
                                    m.put("actor", r.get("actor_id"));
                                    m.put("epoch", r.get("epoch"));
                                    m.put("workspace_detail", wsDetail);
                                    if (r.get("actor_id") != null) {
                                        Map<String, Object> actor = new LinkedHashMap<>();
                                        actor.put("id", r.get("actor_id"));
                                        actor.put("display_name", r.get("display_name"));
                                        actor.put("first_name", r.get("first_name"));
                                        actor.put("last_name", r.get("last_name"));
                                        actor.put("avatar", r.get("avatar"));
                                        actor.put("avatar_url", r.get("avatar"));
                                        actor.put("email", r.get("email"));
                                        m.put("actor_detail", actor);
                                    }
                                    return m;
                                })
                        .toList());
    }

    // ---- Global Workspace Search ----

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> globalSearch(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestParam(name = "search", defaultValue = "") String search) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        String like = "%" + search.trim() + "%";
        List<Map<String, Object>> projects =
                dsl.fetch(
                                "SELECT id, name, identifier FROM public.projects "
                                        + "WHERE workspace_id = ? AND deleted_at IS NULL AND name ILIKE ? LIMIT 20",
                                access.workspaceId(),
                                like)
                        .stream()
                        .map(r -> Map.<String, Object>of("id", r.get("id"), "name", r.get("name"), "identifier", r.get("identifier")))
                        .toList();
        List<Map<String, Object>> issues =
                dsl.fetch(
                                "SELECT id, name, sequence_id, project_id FROM public.issues "
                                        + "WHERE workspace_id = ? AND deleted_at IS NULL AND name ILIKE ? LIMIT 20",
                                access.workspaceId(),
                                like)
                        .stream()
                        .map(r -> Map.<String, Object>of("id", r.get("id"), "name", r.get("name"), "sequence_id", r.get("sequence_id"), "project_id", r.get("project_id")))
                        .toList();
        List<Map<String, Object>> cycles =
                dsl.fetch(
                                "SELECT id, name, project_id FROM public.cycles "
                                        + "WHERE workspace_id = ? AND deleted_at IS NULL AND name ILIKE ? LIMIT 20",
                                access.workspaceId(),
                                like)
                        .stream()
                        .map(r -> Map.<String, Object>of("id", r.get("id"), "name", r.get("name"), "project_id", r.get("project_id")))
                        .toList();
        List<Map<String, Object>> modules =
                dsl.fetch(
                                "SELECT id, name, project_id FROM public.modules "
                                        + "WHERE workspace_id = ? AND deleted_at IS NULL AND name ILIKE ? LIMIT 20",
                                access.workspaceId(),
                                like)
                        .stream()
                        .map(r -> Map.<String, Object>of("id", r.get("id"), "name", r.get("name"), "project_id", r.get("project_id")))
                        .toList();

        Map<String, Object> results = new LinkedHashMap<>();
        results.put("project", projects);
        results.put("issue", issues);
        results.put("cycle", cycles);
        results.put("module", modules);
        return ResponseEntity.ok(Map.of("results", results));
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/meta")
    public ResponseEntity<Map<String, Object>> getIssueMeta(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Long subCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issues WHERE parent_id = ? AND project_id = ? AND deleted_at IS NULL",
                                issueId,
                                access.projectId())
                        .into(Long.class);
        Long subscribersCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issue_subscribers WHERE issue_id = ? AND deleted_at IS NULL",
                                issueId)
                        .into(Long.class);
        return ResponseEntity.ok(
                Map.of(
                        "sub_issues_count",
                        subCount != null ? subCount : 0L,
                        "subscribers_count",
                        subscribersCount != null ? subscribersCount : 0L));
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/subscribe")
    public ResponseEntity<Map<String, Boolean>> getSubscriptionStatus(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Long cnt =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issue_subscribers WHERE issue_id = ? AND subscriber_id = ? AND deleted_at IS NULL",
                                issueId,
                                principal.getUserId())
                        .into(Long.class);
        return ResponseEntity.ok(Map.of("subscribed", cnt != null && cnt > 0));
    }

    @PostMapping("/projects/{projectId}/issues/{issueId}/subscribe")
    @Transactional
    public ResponseEntity<Map<String, Object>> subscribeIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Long cnt =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issue_subscribers WHERE issue_id = ? AND subscriber_id = ? AND deleted_at IS NULL",
                                issueId,
                                principal.getUserId())
                        .into(Long.class);
        if (cnt == null || cnt == 0) {
            dsl.execute(
                    "INSERT INTO public.issue_subscribers "
                            + "(id, created_at, updated_at, workspace_id, project_id, issue_id, subscriber_id, created_by_id, updated_by_id) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    access.workspaceId(),
                    access.projectId(),
                    issueId,
                    principal.getUserId(),
                    principal.getUserId(),
                    principal.getUserId());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("subscribed", true));
    }

    @DeleteMapping("/projects/{projectId}/issues/{issueId}/subscribe")
    @Transactional
    public ResponseEntity<Void> unsubscribeIssue(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        dsl.execute(
                "UPDATE public.issue_subscribers SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE issue_id = ? AND subscriber_id = ? AND deleted_at IS NULL",
                issueId,
                principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/issue-subscribers")
    public ResponseEntity<List<Map<String, Object>>> listSubscribers(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, subscriber_id, created_at FROM public.issue_subscribers WHERE issue_id = ? AND deleted_at IS NULL",
                        issueId);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r ->
                                        Map.<String, Object>of(
                                                "id",
                                                r.get("id"),
                                                "subscriber",
                                                r.get("subscriber_id"),
                                                "created_at",
                                                r.get("created_at")))
                        .toList());
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/reactions")
    public ResponseEntity<List<Map<String, Object>>> listReactions(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, reaction, actor_id, created_at FROM public.issue_reactions WHERE issue_id = ? AND deleted_at IS NULL",
                        issueId);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r ->
                                        Map.<String, Object>of(
                                                "id",
                                                r.get("id"),
                                                "reaction",
                                                r.get("reaction"),
                                                "actor",
                                                r.get("actor_id"),
                                                "created_at",
                                                r.get("created_at")))
                        .toList());
    }

    @PostMapping("/projects/{projectId}/issues/{issueId}/reactions")
    @Transactional
    public ResponseEntity<Map<String, Object>> addReaction(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        String reaction = body.get("reaction") != null ? String.valueOf(body.get("reaction")) : "";
        UUID id = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO public.issue_reactions "
                        + "(id, created_at, updated_at, workspace_id, project_id, issue_id, actor_id, reaction, created_by_id, updated_by_id) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?, ?)",
                id,
                access.workspaceId(),
                access.projectId(),
                issueId,
                principal.getUserId(),
                reaction,
                principal.getUserId(),
                principal.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        Map.of(
                                "id",
                                id,
                                "reaction",
                                reaction,
                                "actor",
                                principal.getUserId()));
    }

    @GetMapping("/projects/{projectId}/issues/{issueId}/issue-relation")
    public ResponseEntity<Map<String, Object>> listIssueRelations(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("blocking", List.of());
        resp.put("blocked_by", List.of());
        resp.put("duplicate", List.of());
        resp.put("relates_to", List.of());
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/projects/{projectId}/archived-issues")
    public ResponseEntity<Map<String, Object>> listArchivedIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam Map<String, String> params) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        Map<String, String> merged = new LinkedHashMap<>(params);
        merged.put("archived", "true");
        return ResponseEntity.ok(
                issueQueryService.queryIssuesEnvelope(
                        access.workspaceId(), access.projectId(), merged));
    }

    @GetMapping("/projects/{projectId}/deleted-issues")
    public ResponseEntity<Map<String, Object>> listDeletedIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        rbac.requireProjectRole(
                principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(Map.of("results", List.of()));
    }

    @GetMapping("/projects/{projectId}/search-issues")
    public ResponseEntity<List<Map<String, Object>>> searchProjectIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam(name = "search", defaultValue = "") String search) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        String like = "%" + search.trim() + "%";
        List<Record> rows =
                dsl.fetch(
                        "SELECT i.id, i.name, i.sequence_id, i.project_id, p.identifier AS project__identifier "
                                + "FROM public.issues i JOIN public.projects p ON p.id = i.project_id "
                                + "WHERE i.project_id = ? AND i.deleted_at IS NULL AND i.archived_at IS NULL "
                                + "AND (i.name ILIKE ? OR CAST(i.sequence_id AS text) ILIKE ?) LIMIT 25",
                        access.projectId(),
                        like,
                        like);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r ->
                                        Map.<String, Object>of(
                                                "id",
                                                r.get("id"),
                                                "name",
                                                r.get("name"),
                                                "sequence_id",
                                                r.get("sequence_id"),
                                                "project_id",
                                                r.get("project_id"),
                                                "project__identifier",
                                                r.get("project__identifier")))
                        .toList());
    }

    @GetMapping("/work-items/{projectIdentifier}-{issueIdentifier}")
    public ResponseEntity<Map<String, Object>> getIssueByIdentifier(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable String projectIdentifier,
            @PathVariable int issueIdentifier) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        Record rec =
                dsl.fetchOne(
                        "SELECT i.id FROM public.issues i JOIN public.projects p ON p.id = i.project_id "
                                + "WHERE i.workspace_id = ? AND UPPER(p.identifier) = UPPER(?) AND i.sequence_id = ? AND i.deleted_at IS NULL LIMIT 1",
                        ws.workspaceId(),
                        projectIdentifier,
                        issueIdentifier);
        if (rec == null) {
            throw PlaneApiException.notFound("Issue not found");
        }
        IssueEntity issue =
                issueRepository
                        .findById(rec.get("id", UUID.class))
                        .orElseThrow(() -> PlaneApiException.notFound("Issue not found"));
        return ResponseEntity.ok(issueQueryService.toIssueDetail(issue));
    }
}
