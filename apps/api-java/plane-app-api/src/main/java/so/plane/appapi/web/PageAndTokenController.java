/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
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
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.service.IssueQueryService;
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.ProjectAccess;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.ApiTokenEntity;
import so.plane.domain.entity.DeployBoardEntity;
import so.plane.domain.entity.PageEntity;
import so.plane.domain.repository.ApiTokenRepository;
import so.plane.domain.repository.DeployBoardRepository;
import so.plane.domain.repository.PageRepository;

/**
 * Covers Pages + apps/live collaboration endpoints, Workspace API Token management, and Project
 * Deploy Boards (for apps/space public publishing).
 */
@RestController
@RequestMapping("/api/workspaces/{slug}")
public class PageAndTokenController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PageRepository pageRepository;
    private final ApiTokenRepository apiTokenRepository;
    private final DeployBoardRepository deployBoardRepository;
    private final PlaneRbacService rbac;
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public PageAndTokenController(
            PageRepository pageRepository,
            ApiTokenRepository apiTokenRepository,
            DeployBoardRepository deployBoardRepository,
            PlaneRbacService rbac,
            DSLContext dsl,
            ObjectMapper objectMapper) {
        this.pageRepository = pageRepository;
        this.apiTokenRepository = apiTokenRepository;
        this.deployBoardRepository = deployBoardRepository;
        this.rbac = rbac;
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    // ==================== PAGES & APPS/LIVE COLLABORATION ====================

    @GetMapping("/projects/{projectId}/pages")
    public ResponseEntity<List<Map<String, Object>>> listProjectPages(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT p.id FROM public.pages p "
                                + "JOIN public.project_pages pp ON pp.page_id = p.id "
                                + "WHERE pp.project_id = ? AND pp.deleted_at IS NULL AND p.deleted_at IS NULL "
                                + "ORDER BY p.sort_order ASC",
                        access.projectId());
        List<UUID> ids = rows.stream().map(r -> r.get("id", UUID.class)).toList();
        List<Map<String, Object>> pages =
                pageRepository.findAllById(ids).stream()
                        .filter(p -> p.getAccess() == 0 || p.getOwnedById().equals(principal.getUserId()))
                        .map(p -> toPageDto(p, false))
                        .toList();
        return ResponseEntity.ok(pages);
    }

    @PostMapping("/projects/{projectId}/pages")
    @Transactional
    public ResponseEntity<Map<String, Object>> createProjectPage(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        PageEntity page = new PageEntity();
        page.setWorkspaceId(access.workspaceId());
        page.setOwnedById(principal.getUserId());
        page.setName(body.get("name") != null ? String.valueOf(body.get("name")) : "Untitled");
        if (body.get("description_html") != null) {
            String html = String.valueOf(body.get("description_html"));
            page.setDescriptionHtml(html);
            page.setDescriptionStripped(IssueQueryService.stripHtml(html));
        }
        if (body.get("access") != null) {
            page.setAccess(Short.parseShort(String.valueOf(body.get("access"))));
        }
        page = pageRepository.save(page);

        dsl.execute(
                "INSERT INTO public.project_pages "
                        + "(id, created_at, updated_at, workspace_id, project_id, page_id, created_by_id, updated_by_id) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                access.workspaceId(),
                access.projectId(),
                page.getId(),
                principal.getUserId(),
                principal.getUserId());

        return ResponseEntity.status(HttpStatus.CREATED).body(toPageDto(page, false));
    }

    @GetMapping("/projects/{projectId}/pages/{pageId}")
    public ResponseEntity<Map<String, Object>> getPage(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pageId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        PageEntity page =
                pageRepository
                        .findByIdAndWorkspaceId(pageId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Page not found"));
        return ResponseEntity.ok(toPageDto(page, false));
    }

    @GetMapping("/projects/{projectId}/pages/{pageId}/description")
    public ResponseEntity<Map<String, Object>> getPageDescription(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pageId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        PageEntity page =
                pageRepository
                        .findByIdAndWorkspaceId(pageId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Page not found"));
        return ResponseEntity.ok(toPageDto(page, true));
    }

    @SuppressWarnings("unchecked")
    @PatchMapping("/projects/{projectId}/pages/{pageId}/description")
    @Transactional
    public ResponseEntity<Map<String, Object>> updatePageDescription(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pageId,
            @RequestBody Map<String, Object> body) throws Exception {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        PageEntity page =
                pageRepository
                        .findByIdAndWorkspaceId(pageId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Page not found"));
        if (page.isLocked()) {
            throw PlaneApiException.forbidden("Page is locked");
        }
        if (body.get("description_binary") != null) {
            page.setDescriptionBinary(
                    Base64.getDecoder().decode(String.valueOf(body.get("description_binary"))));
        }
        if (body.get("description_html") != null) {
            String html = String.valueOf(body.get("description_html"));
            page.setDescriptionHtml(html);
            page.setDescriptionStripped(IssueQueryService.stripHtml(html));
        }
        if (body.get("description_json") instanceof Map<?, ?> m) {
            page.setDescriptionJson((Map<String, Object>) m);
        }
        page = pageRepository.save(page);

        // Save snapshot into page_versions (matching Hocuspocus Database extension persistence)
        dsl.execute(
                "INSERT INTO public.page_versions "
                        + "(id, created_at, updated_at, last_saved_at, workspace_id, page_id, owned_by_id, "
                        + "created_by_id, updated_by_id, description_binary, description_html, description_stripped, "
                        + "description_json, sub_pages_data) "
                        + "VALUES (?, NOW(), NOW(), NOW(), ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, '{}'::jsonb)",
                UUID.randomUUID(),
                access.workspaceId(),
                page.getId(),
                page.getOwnedById(),
                principal.getUserId(),
                principal.getUserId(),
                page.getDescriptionBinary(),
                page.getDescriptionHtml(),
                page.getDescriptionStripped(),
                objectMapper.writeValueAsString(page.getDescriptionJson()));

        return ResponseEntity.ok(toPageDto(page, true));
    }

    /**
     * Called directly by apps/live/src/services/user.service.ts on WebSocket auth.
     */
    @GetMapping("/pages/{pageId}/live-access")
    public ResponseEntity<Map<String, Object>> pageLiveAccess(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pageId) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        PageEntity page =
                pageRepository
                        .findByIdAndWorkspaceId(pageId, ws.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Page not found"));
        boolean isOwner = page.getOwnedById().equals(principal.getUserId());
        boolean canView = page.getAccess() == 0 || isOwner;
        boolean canEdit = canView && !page.isLocked() && (ws.role() >= PlaneRbacService.ROLE_MEMBER || isOwner);
        return ResponseEntity.ok(
                Map.of(
                        "can_view", canView,
                        "can_edit", canEdit,
                        "is_locked", page.isLocked(),
                        "archived_at", page.getArchivedAt() != null ? page.getArchivedAt().toString() : ""));
    }

    @PostMapping("/projects/{projectId}/pages/{pageId}/archive")
    @Transactional
    public ResponseEntity<Map<String, Object>> archivePage(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID pageId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        PageEntity page =
                pageRepository
                        .findByIdAndWorkspaceId(pageId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Page not found"));
        page.setArchivedAt(LocalDate.now(ZoneOffset.UTC));
        pageRepository.save(page);
        return ResponseEntity.ok(Map.of("archived_at", page.getArchivedAt()));
    }

    // ==================== API TOKENS ====================

    @GetMapping("/api-tokens")
    public ResponseEntity<List<Map<String, Object>>> listApiTokens(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        return ResponseEntity.ok(
                apiTokenRepository
                        .findAllByWorkspaceIdAndUserIdOrderByCreatedAtDesc(
                                ws.workspaceId(), principal.getUserId())
                        .stream()
                        .map(t -> toTokenDto(t, false))
                        .toList());
    }

    @PostMapping("/api-tokens")
    @Transactional
    public ResponseEntity<Map<String, Object>> createApiToken(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        String label = body.get("label") != null ? String.valueOf(body.get("label")).trim() : "API Key";
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        String rawToken = "plane_api_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        ApiTokenEntity token = new ApiTokenEntity();
        token.setWorkspaceId(ws.workspaceId());
        token.setUserId(principal.getUserId());
        token.setLabel(label);
        token.setDescription(
                body.get("description") != null ? String.valueOf(body.get("description")) : "");
        token.setToken(rawToken);
        token.setActive(true);
        token = apiTokenRepository.save(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(toTokenDto(token, true));
    }

    @DeleteMapping("/api-tokens/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteApiToken(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess ws =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        apiTokenRepository
                .findByIdAndWorkspaceIdAndUserId(pk, ws.workspaceId(), principal.getUserId())
                .ifPresent(
                        t -> {
                            t.setActive(false);
                            t.softDelete();
                            apiTokenRepository.save(t);
                        });
        return ResponseEntity.noContent().build();
    }

    // ==================== DEPLOY BOARDS (SPACE PUBLISHING) ====================

    @PostMapping("/projects/{projectId}/project-deploy-boards")
    @Transactional
    public ResponseEntity<Map<String, Object>> createOrUpdateDeployBoard(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody(required = false) Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_ADMIN);
        DeployBoardEntity board =
                deployBoardRepository
                        .findByProjectIdAndEntityName(access.projectId(), "project")
                        .orElseGet(
                                () -> {
                                    DeployBoardEntity b = new DeployBoardEntity();
                                    b.setWorkspaceId(access.workspaceId());
                                    b.setProjectId(access.projectId());
                                    b.setEntityIdentifier(access.projectId());
                                    b.setEntityName("project");
                                    b.setAnchor(UUID.randomUUID().toString().replace("-", ""));
                                    return b;
                                });
        if (body != null) {
            if (body.containsKey("is_comments_enabled")) {
                board.setCommentsEnabled(
                        Boolean.parseBoolean(String.valueOf(body.get("is_comments_enabled"))));
            }
            if (body.containsKey("is_votes_enabled")) {
                board.setVotesEnabled(
                        Boolean.parseBoolean(String.valueOf(body.get("is_votes_enabled"))));
            }
            if (body.containsKey("is_reactions_enabled")) {
                board.setReactionsEnabled(
                        Boolean.parseBoolean(String.valueOf(body.get("is_reactions_enabled"))));
            }
        }
        board.setDisabled(false);
        board = deployBoardRepository.save(board);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDeployBoardDto(board));
    }

    private Map<String, Object> toPageDto(PageEntity p, boolean includeBinary) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("created_at", p.getCreatedAt());
        m.put("updated_at", p.getUpdatedAt());
        m.put("workspace", p.getWorkspaceId());
        m.put("owned_by", p.getOwnedById());
        m.put("name", p.getName());
        m.put("description_html", p.getDescriptionHtml());
        m.put("description_stripped", p.getDescriptionStripped());
        m.put("description_json", p.getDescriptionJson());
        if (includeBinary) {
            m.put(
                    "description_binary",
                    p.getDescriptionBinary() != null
                            ? Base64.getEncoder().encodeToString(p.getDescriptionBinary())
                            : null);
        }
        m.put("access", p.getAccess());
        m.put("is_locked", p.isLocked());
        m.put("archived_at", p.getArchivedAt());
        return m;
    }

    private Map<String, Object> toTokenDto(ApiTokenEntity t, boolean revealToken) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("created_at", t.getCreatedAt());
        m.put("label", t.getLabel());
        m.put("description", t.getDescription());
        m.put("is_active", t.isActive());
        m.put("expired_at", t.getExpiredAt());
        m.put("last_used", t.getLastUsed());
        if (revealToken) {
            m.put("token", t.getToken());
        }
        return m;
    }

    private Map<String, Object> toDeployBoardDto(DeployBoardEntity b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("workspace", b.getWorkspaceId());
        m.put("project", b.getProjectId());
        m.put("anchor", b.getAnchor());
        m.put("is_comments_enabled", b.isCommentsEnabled());
        m.put("is_votes_enabled", b.isVotesEnabled());
        m.put("is_reactions_enabled", b.isReactionsEnabled());
        m.put("is_disabled", b.isDisabled());
        return m;
    }
}
