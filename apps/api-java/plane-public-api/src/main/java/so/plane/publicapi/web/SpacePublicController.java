/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.publicapi.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.mapper.WorkspaceMapper;
import so.plane.appapi.service.IssueQueryService;
import so.plane.common.exception.PlaneApiException;
import so.plane.common.pagination.CursorPageResponse;
import so.plane.domain.entity.DeployBoardEntity;
import so.plane.domain.entity.ProjectEntity;
import so.plane.domain.entity.WorkspaceEntity;
import so.plane.domain.repository.DeployBoardRepository;
import so.plane.domain.repository.LabelRepository;
import so.plane.domain.repository.ProjectRepository;
import so.plane.domain.repository.StateRepository;
import so.plane.domain.repository.WorkspaceRepository;

/**
 * Mirrors plane.space.urls (/api/public/*) serving public Space boards for apps/space SSR.
 */
@RestController
@RequestMapping("/api/public/workspaces/{slug}")
public class SpacePublicController {

    private final WorkspaceRepository workspaceRepository;
    private final DeployBoardRepository deployBoardRepository;
    private final ProjectRepository projectRepository;
    private final StateRepository stateRepository;
    private final LabelRepository labelRepository;
    private final IssueQueryService issueQueryService;
    private final WorkspaceMapper mapper;

    public SpacePublicController(
            WorkspaceRepository workspaceRepository,
            DeployBoardRepository deployBoardRepository,
            ProjectRepository projectRepository,
            StateRepository stateRepository,
            LabelRepository labelRepository,
            IssueQueryService issueQueryService,
            WorkspaceMapper mapper) {
        this.workspaceRepository = workspaceRepository;
        this.deployBoardRepository = deployBoardRepository;
        this.projectRepository = projectRepository;
        this.stateRepository = stateRepository;
        this.labelRepository = labelRepository;
        this.issueQueryService = issueQueryService;
        this.mapper = mapper;
    }

    @GetMapping("/project-boards/{anchor}")
    public ResponseEntity<Map<String, Object>> getPublicBoard(
            @PathVariable String slug, @PathVariable String anchor) {
        DeployBoardEntity board = requireBoard(slug, anchor);
        ProjectEntity project =
                projectRepository
                        .findById(board.getProjectId())
                        .orElseThrow(() -> PlaneApiException.notFound("Project not found"));
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", board.getId());
        resp.put("anchor", board.getAnchor());
        resp.put("is_comments_enabled", board.isCommentsEnabled());
        resp.put("is_votes_enabled", board.isVotesEnabled());
        resp.put("is_reactions_enabled", board.isReactionsEnabled());
        resp.put(
                "project_details",
                Map.of(
                        "id", project.getId(),
                        "name", project.getName(),
                        "identifier", project.getIdentifier(),
                        "description", project.getDescription()));
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/project-boards/{anchor}/issues")
    public ResponseEntity<CursorPageResponse<Map<String, Object>>> getPublicBoardIssues(
            @PathVariable String slug,
            @PathVariable String anchor,
            @RequestParam Map<String, String> params) {
        DeployBoardEntity board = requireBoard(slug, anchor);
        return ResponseEntity.ok(
                issueQueryService.queryIssues(board.getWorkspaceId(), board.getProjectId(), params));
    }

    @GetMapping("/project-boards/{anchor}/states")
    public ResponseEntity<List<Map<String, Object>>> getPublicBoardStates(
            @PathVariable String slug, @PathVariable String anchor) {
        DeployBoardEntity board = requireBoard(slug, anchor);
        return ResponseEntity.ok(
                stateRepository.findAllByProjectIdOrderBySequenceAsc(board.getProjectId()).stream()
                        .map(mapper::toState)
                        .toList());
    }

    @GetMapping("/project-boards/{anchor}/labels")
    public ResponseEntity<List<Map<String, Object>>> getPublicBoardLabels(
            @PathVariable String slug, @PathVariable String anchor) {
        DeployBoardEntity board = requireBoard(slug, anchor);
        return ResponseEntity.ok(
                labelRepository.findAllByProjectIdOrderBySortOrderAsc(board.getProjectId()).stream()
                        .map(mapper::toLabel)
                        .toList());
    }

    private DeployBoardEntity requireBoard(String slug, String anchor) {
        WorkspaceEntity ws =
                workspaceRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> PlaneApiException.notFound("Workspace not found"));
        return deployBoardRepository
                .findByWorkspaceIdAndAnchorAndIsDisabledFalse(ws.getId(), anchor)
                .orElseThrow(() -> PlaneApiException.notFound("Public board not found"));
    }
}
