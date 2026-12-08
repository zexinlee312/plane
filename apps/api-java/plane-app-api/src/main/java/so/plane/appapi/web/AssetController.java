/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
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
import so.plane.domain.entity.FileAssetEntity;
import so.plane.domain.repository.FileAssetRepository;
import so.plane.domain.service.S3AssetService;

/**
 * Mirrors plane.app.urls.asset (/api/assets/v2/*) for S3/MinIO presigned upload and secure download.
 */
@RestController
@RequestMapping("/api/assets/v2")
public class AssetController {

    private final FileAssetRepository assetRepository;
    private final S3AssetService s3AssetService;
    private final PlaneRbacService rbac;
    private final WorkspaceMapper mapper;

    public AssetController(
            FileAssetRepository assetRepository,
            S3AssetService s3AssetService,
            PlaneRbacService rbac,
            WorkspaceMapper mapper) {
        this.assetRepository = assetRepository;
        this.s3AssetService = s3AssetService;
        this.rbac = rbac;
        this.mapper = mapper;
    }

    @PostMapping("/workspaces/{slug}")
    @Transactional
    public ResponseEntity<Map<String, Object>> createWorkspaceAsset(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        return createAsset(principal.getUserId(), access.workspaceId(), null, body);
    }

    @PostMapping("/workspaces/{slug}/projects/{projectId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> createProjectAsset(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @RequestBody Map<String, Object> body) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_MEMBER);
        return createAsset(principal.getUserId(), access.workspaceId(), access.projectId(), body);
    }

    @PatchMapping("/workspaces/{slug}/{assetId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> confirmUpload(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID assetId) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_MEMBER);
        FileAssetEntity asset =
                assetRepository
                        .findByIdAndWorkspaceId(assetId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Asset not found"));
        asset.setUploaded(true);
        asset = assetRepository.save(asset);
        return ResponseEntity.ok(mapper.toFileAsset(asset, null));
    }

    @GetMapping({"/workspaces/{slug}/{assetId}", "/workspaces/{slug}/projects/{projectId}/{assetId}"})
    public ResponseEntity<Void> downloadAsset(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable(required = false) UUID projectId,
            @PathVariable UUID assetId,
            @RequestParam(name = "disposition", defaultValue = "attachment") String disposition) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        FileAssetEntity asset =
                assetRepository
                        .findByIdAndWorkspaceId(assetId, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Asset not found"));
        String mimeType =
                asset.getAttributes() != null && asset.getAttributes().get("type") != null
                        ? String.valueOf(asset.getAttributes().get("type"))
                        : "application/octet-stream";
        String filename =
                asset.getAttributes() != null && asset.getAttributes().get("name") != null
                        ? String.valueOf(asset.getAttributes().get("name"))
                        : asset.getId().toString();
        boolean inlineRequested = "inline".equalsIgnoreCase(disposition);
        String presignedUrl =
                s3AssetService.presignDownloadUrl(
                        asset.getAsset(), mimeType, filename, inlineRequested);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, presignedUrl)
                .build();
    }

    @GetMapping("/workspaces/{slug}/projects/{projectId}/issues/{issueId}/attachments")
    public ResponseEntity<java.util.List<Map<String, Object>>> listIssueAttachments(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID projectId,
            @PathVariable UUID issueId) {
        ProjectAccess access =
                rbac.requireProjectRole(
                        principal.getUserId(), slug, projectId, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                assetRepository.findAll().stream()
                        .filter(
                                a ->
                                        access.workspaceId().equals(a.getWorkspaceId())
                                                && issueId.toString().equals(a.getEntityIdentifier())
                                                && a.isUploaded())
                        .map(a -> mapper.toFileAsset(a, null))
                        .toList());
    }

    private ResponseEntity<Map<String, Object>> createAsset(
            UUID userId, UUID workspaceId, UUID projectId, Map<String, Object> body) {
        double size =
                body.get("size") != null ? Double.parseDouble(String.valueOf(body.get("size"))) : 0;
        if (size > s3AssetService.getFileSizeLimit()) {
            throw PlaneApiException.badRequest("File size exceeds limit");
        }
        String name = body.get("name") != null ? String.valueOf(body.get("name")) : "file";
        String type =
                body.get("type") != null
                        ? String.valueOf(body.get("type"))
                        : "application/octet-stream";
        String entityType =
                body.get("entity_type") != null ? String.valueOf(body.get("entity_type")) : null;
        String entityIdentifier =
                body.get("entity_identifier") != null
                        ? String.valueOf(body.get("entity_identifier"))
                        : null;

        UUID assetId = UUID.randomUUID();
        String objectKey = workspaceId + "/" + assetId + "-" + name.replaceAll("[^A-Za-z0-9._-]", "_");

        FileAssetEntity fa = new FileAssetEntity();
        fa.setId(assetId);
        fa.setWorkspaceId(workspaceId);
        fa.setProjectId(projectId);
        fa.setUserId(userId);
        fa.setAsset(objectKey);
        fa.setSize(size);
        fa.setEntityType(entityType);
        fa.setEntityIdentifier(entityIdentifier);
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("name", name);
        attrs.put("type", type);
        attrs.put("size", size);
        fa.setAttributes(attrs);
        fa = assetRepository.save(fa);

        String uploadUrl = s3AssetService.presignUploadUrl(objectKey, type);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toFileAsset(fa, uploadUrl));
    }
}
