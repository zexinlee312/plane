/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.common.security.SsrfGuard;
import so.plane.domain.entity.WebhookEntity;
import so.plane.domain.repository.WebhookRepository;
import so.plane.worker.service.IssueExportService;

/**
 * Mirrors plane.app.urls.webhook and plane.app.urls.exporter.
 */
@RestController
@RequestMapping("/api/workspaces/{slug}")
public class WebhookAndExportController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final WebhookRepository webhookRepository;
    private final SsrfGuard ssrfGuard;
    private final IssueExportService issueExportService;
    private final PlaneRbacService rbac;
    private final DSLContext dsl;

    public WebhookAndExportController(
            WebhookRepository webhookRepository,
            SsrfGuard ssrfGuard,
            IssueExportService issueExportService,
            PlaneRbacService rbac,
            DSLContext dsl) {
        this.webhookRepository = webhookRepository;
        this.ssrfGuard = ssrfGuard;
        this.issueExportService = issueExportService;
        this.rbac = rbac;
        this.dsl = dsl;
    }

    @GetMapping("/webhooks")
    public ResponseEntity<List<Map<String, Object>>> listWebhooks(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        return ResponseEntity.ok(
                webhookRepository
                        .findAllByWorkspaceIdOrderByCreatedAtDesc(access.workspaceId())
                        .stream()
                        .map(this::toWebhookDto)
                        .toList());
    }

    @PostMapping("/webhooks")
    @Transactional
    public ResponseEntity<Map<String, Object>> createWebhook(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        String url = body.get("url") != null ? String.valueOf(body.get("url")).trim() : "";
        try {
            ssrfGuard.validateUrl(url);
        } catch (IllegalArgumentException e) {
            throw PlaneApiException.badRequest(e.getMessage());
        }

        byte[] secretBytes = new byte[24];
        SECURE_RANDOM.nextBytes(secretBytes);
        String secret = "plane_wh_" + Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);

        WebhookEntity wh = new WebhookEntity();
        wh.setWorkspaceId(access.workspaceId());
        wh.setUrl(url);
        wh.setSecretKey(secret);
        wh.setActive(
                !body.containsKey("is_active")
                        || Boolean.parseBoolean(String.valueOf(body.get("is_active"))));
        wh.setProject(Boolean.parseBoolean(String.valueOf(body.getOrDefault("project", false))));
        wh.setIssue(Boolean.parseBoolean(String.valueOf(body.getOrDefault("issue", true))));
        wh.setModule(Boolean.parseBoolean(String.valueOf(body.getOrDefault("module", false))));
        wh.setCycle(Boolean.parseBoolean(String.valueOf(body.getOrDefault("cycle", false))));
        wh.setIssueComment(
                Boolean.parseBoolean(String.valueOf(body.getOrDefault("issue_comment", false))));
        wh = webhookRepository.save(wh);
        return ResponseEntity.status(HttpStatus.CREATED).body(toWebhookDto(wh));
    }

    @PatchMapping("/webhooks/{pk}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateWebhook(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        WebhookEntity wh =
                webhookRepository
                        .findByIdAndWorkspaceId(pk, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Webhook not found"));
        if (body.containsKey("url") && body.get("url") != null) {
            String newUrl = String.valueOf(body.get("url")).trim();
            try {
                ssrfGuard.validateUrl(newUrl);
            } catch (IllegalArgumentException e) {
                throw PlaneApiException.badRequest(e.getMessage());
            }
            wh.setUrl(newUrl);
        }
        if (body.containsKey("is_active")) {
            wh.setActive(Boolean.parseBoolean(String.valueOf(body.get("is_active"))));
        }
        wh = webhookRepository.save(wh);
        return ResponseEntity.ok(toWebhookDto(wh));
    }

    @DeleteMapping("/webhooks/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteWebhook(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        webhookRepository
                .findByIdAndWorkspaceId(pk, access.workspaceId())
                .ifPresent(
                        wh -> {
                            wh.softDelete();
                            webhookRepository.save(wh);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/webhooks/{pk}/logs")
    public ResponseEntity<List<Map<String, Object>>> listWebhookLogs(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, created_at, event_type, request_method, response_status, retry_count "
                                + "FROM public.webhook_logs WHERE workspace_id = ? AND webhook = ? "
                                + "ORDER BY created_at DESC LIMIT 100",
                        access.workspaceId(),
                        pk);
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("event_type", r.get("event_type"));
                                    m.put("request_method", r.get("request_method"));
                                    m.put("response_status", r.get("response_status"));
                                    m.put("retry_count", r.get("retry_count"));
                                    return m;
                                })
                        .toList());
    }

    @PostMapping("/export-issues")
    public ResponseEntity<byte[]> exportIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody(required = false) Map<String, Object> body) throws IOException {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        String provider =
                body != null && body.get("provider") != null
                        ? String.valueOf(body.get("provider")).toLowerCase()
                        : "csv";
        UUID projectId =
                body != null && body.get("project_id") != null
                        ? UUID.fromString(String.valueOf(body.get("project_id")))
                        : null;

        if ("xlsx".equals(provider)) {
            byte[] xlsx = issueExportService.exportXlsx(access.workspaceId(), projectId);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(
                    MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers.setContentDisposition(
                    ContentDisposition.attachment().filename(slug + "-issues.xlsx").build());
            return new ResponseEntity<>(xlsx, headers, HttpStatus.OK);
        }

        byte[] csv = issueExportService.exportCsv(access.workspaceId(), projectId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8"));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(slug + "-issues.csv").build());
        return new ResponseEntity<>(csv, headers, HttpStatus.OK);
    }

    private Map<String, Object> toWebhookDto(WebhookEntity wh) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", wh.getId());
        m.put("created_at", wh.getCreatedAt());
        m.put("updated_at", wh.getUpdatedAt());
        m.put("workspace", wh.getWorkspaceId());
        m.put("url", wh.getUrl());
        m.put("is_active", wh.isActive());
        m.put("secret_key", wh.getSecretKey());
        m.put("project", wh.isProject());
        m.put("issue", wh.isIssue());
        m.put("module", wh.isModule());
        m.put("cycle", wh.isCycle());
        m.put("issue_comment", wh.isIssueComment());
        m.put("version", wh.getVersion());
        return m;
    }
}
