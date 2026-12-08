/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.publicapi.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.web.AgileController;
import so.plane.appapi.web.IssueController;
import so.plane.appapi.web.ProjectController;
import so.plane.appapi.web.UserController;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.pagination.CursorPageResponse;

/**
 * Mirrors plane.api.urls (/api/v1/*) external OpenAPI REST surface, authenticated via X-API-Key
 * (or session) and delegating to the shared domain controllers.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Plane Public REST API v1")
@SecurityRequirement(name = "ApiKeyAuth")
public class PublicApiV1Controller {

    private final UserController userController;
    private final ProjectController projectController;
    private final IssueController issueController;
    private final AgileController agileController;

    public PublicApiV1Controller(
            UserController userController,
            ProjectController projectController,
            IssueController issueController,
            AgileController agileController) {
        this.userController = userController;
        this.projectController = projectController;
        this.issueController = issueController;
        this.agileController = agileController;
    }

    @GetMapping("/users/me")
    public ResponseEntity<Map<String, Object>> me(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        return userController.getMe(principal);
    }

    @GetMapping("/workspaces/{slug}/projects")
    public ResponseEntity<Map<String, Object>> listProjects(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        List<Map<String, Object>> projects = projectController.listProjects(principal, slug).getBody();
        return ResponseEntity.ok(
                Map.of("results", projects != null ? projects : List.of(), "total_count", projects != null ? projects.size() : 0));
    }

    @PostMapping("/workspaces/{slug}/projects")
    public ResponseEntity<Map<String, Object>> createProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        return projectController.createProject(principal, slug, body);
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}")
    public ResponseEntity<Map<String, Object>> getProject(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        return projectController.getProject(principal, slug, projectId);
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}/states")
    public ResponseEntity<Map<String, Object>> listStates(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        List<Map<String, Object>> list = projectController.listStates(principal, slug, projectId).getBody();
        return ResponseEntity.ok(Map.of("results", list != null ? list : List.of()));
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}/labels")
    public ResponseEntity<Map<String, Object>> listLabels(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        List<Map<String, Object>> list = projectController.listLabels(principal, slug, projectId).getBody();
        return ResponseEntity.ok(Map.of("results", list != null ? list : List.of()));
    }

    @GetMapping({
        "/workspaces/{slug}/projects/{projectId}/work-items",
        "/workspaces/{slug}/projects/{projectId}/issues"
    })
    public ResponseEntity<CursorPageResponse<Map<String, Object>>> listWorkItems(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestParam Map<String, String> params) {
        return issueController.listProjectIssues(principal, slug, projectId, params);
    }

    @PostMapping({
        "/workspaces/{slug}/projects/{projectId}/work-items",
        "/workspaces/{slug}/projects/{projectId}/issues"
    })
    public ResponseEntity<Map<String, Object>> createWorkItem(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        return issueController.createIssue(principal, slug, projectId, body);
    }

    @GetMapping({
        "/workspaces/{slug}/projects/{projectId}/work-items/{issueId}",
        "/workspaces/{slug}/projects/{projectId}/issues/{issueId}"
    })
    public ResponseEntity<Map<String, Object>> getWorkItem(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        return issueController.getIssue(principal, slug, projectId, issueId);
    }

    @PatchMapping({
        "/workspaces/{slug}/projects/{projectId}/work-items/{issueId}",
        "/workspaces/{slug}/projects/{projectId}/issues/{issueId}"
    })
    public ResponseEntity<Map<String, Object>> updateWorkItem(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId,
            @RequestBody Map<String, Object> body) {
        return issueController.updateIssue(principal, slug, projectId, issueId, body);
    }

    @DeleteMapping({
        "/workspaces/{slug}/projects/{projectId}/work-items/{issueId}",
        "/workspaces/{slug}/projects/{projectId}/issues/{issueId}"
    })
    public ResponseEntity<Void> deleteWorkItem(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        return issueController.deleteIssue(principal, slug, projectId, issueId);
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}/cycles")
    public ResponseEntity<Map<String, Object>> listCycles(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        List<Map<String, Object>> list = agileController.listCycles(principal, slug, projectId).getBody();
        return ResponseEntity.ok(Map.of("results", list != null ? list : List.of()));
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}/modules")
    public ResponseEntity<Map<String, Object>> listModules(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId) {
        List<Map<String, Object>> list = agileController.listModules(principal, slug, projectId).getBody();
        return ResponseEntity.ok(Map.of("results", list != null ? list : List.of()));
    }
}
