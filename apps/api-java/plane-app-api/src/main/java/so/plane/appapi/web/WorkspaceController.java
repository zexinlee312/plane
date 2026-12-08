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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.mapper.WorkspaceMapper;
import so.plane.auth.rbac.PlaneRbacService;
import so.plane.auth.rbac.PlaneRbacService.WorkspaceAccess;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.StickyEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.entity.UserFavoriteEntity;
import so.plane.domain.entity.WorkspaceEntity;
import so.plane.domain.entity.WorkspaceMemberEntity;
import so.plane.domain.entity.WorkspaceMemberInviteEntity;
import so.plane.domain.repository.LabelRepository;
import so.plane.domain.repository.ProfileRepository;
import so.plane.domain.repository.StateRepository;
import so.plane.domain.repository.StickyRepository;
import so.plane.domain.repository.UserFavoriteRepository;
import so.plane.domain.repository.UserRepository;
import so.plane.domain.repository.WorkspaceMemberInviteRepository;
import so.plane.domain.repository.WorkspaceMemberRepository;
import so.plane.domain.repository.WorkspaceRepository;

/**
 * Mirrors plane.app.urls.workspace (/api/workspaces/*, /api/workspace-slug-check).
 */
@RestController
@RequestMapping("/api")
public class WorkspaceController {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceMemberInviteRepository inviteRepository;
    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final UserFavoriteRepository favoriteRepository;
    private final StickyRepository stickyRepository;
    private final LabelRepository labelRepository;
    private final StateRepository stateRepository;
    private final PlaneRbacService rbac;
    private final WorkspaceMapper mapper;
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public WorkspaceController(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository workspaceMemberRepository,
            WorkspaceMemberInviteRepository inviteRepository,
            UserRepository userRepository,
            ProfileRepository profileRepository,
            UserFavoriteRepository favoriteRepository,
            StickyRepository stickyRepository,
            LabelRepository labelRepository,
            StateRepository stateRepository,
            PlaneRbacService rbac,
            WorkspaceMapper mapper,
            DSLContext dsl,
            ObjectMapper objectMapper) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.inviteRepository = inviteRepository;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.favoriteRepository = favoriteRepository;
        this.stickyRepository = stickyRepository;
        this.labelRepository = labelRepository;
        this.stateRepository = stateRepository;
        this.rbac = rbac;
        this.mapper = mapper;
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/workspace-slug-check")
    public ResponseEntity<Map<String, Boolean>> checkSlug(@RequestParam String slug) {
        String normalized = slug.trim().toLowerCase(Locale.ROOT);
        boolean available = !workspaceRepository.existsBySlug(normalized);
        return ResponseEntity.ok(Map.of("status", available));
    }

    @PostMapping("/workspaces")
    @Transactional
    public ResponseEntity<Map<String, Object>> createWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body) {
        String name = body.get("name") != null ? String.valueOf(body.get("name")).trim() : "";
        String slug =
                body.get("slug") != null
                        ? String.valueOf(body.get("slug")).trim().toLowerCase(Locale.ROOT)
                        : "";
        if (name.isBlank() || slug.isBlank()) {
            throw PlaneApiException.badRequest("Both name and slug are required");
        }
        if (workspaceRepository.existsBySlug(slug)) {
            throw PlaneApiException.badRequest("Workspace with this slug already exists");
        }

        WorkspaceEntity ws = new WorkspaceEntity();
        ws.setName(name);
        ws.setSlug(slug);
        ws.setOwnerId(principal.getUserId());
        if (body.get("organization_size") != null) {
            ws.setOrganizationSize(String.valueOf(body.get("organization_size")));
        }
        if (body.get("timezone") != null) {
            ws.setTimezone(String.valueOf(body.get("timezone")));
        }
        ws = workspaceRepository.save(ws);

        WorkspaceMemberEntity wm = new WorkspaceMemberEntity();
        wm.setWorkspaceId(ws.getId());
        wm.setMemberId(principal.getUserId());
        wm.setRole((short) PlaneRbacService.ROLE_ADMIN);
        wm.setActive(true);
        workspaceMemberRepository.save(wm);

        UUID wsId = ws.getId();
        profileRepository
                .findByUserId(principal.getUserId())
                .ifPresent(
                        p -> {
                            p.setLastWorkspaceId(wsId);
                            profileRepository.save(p);
                        });

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toWorkspace(ws, PlaneRbacService.ROLE_ADMIN));
    }

    @GetMapping("/workspaces/{slug}")
    public ResponseEntity<Map<String, Object>> getWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(mapper.toWorkspace(access.workspace(), access.role()));
    }

    @PatchMapping("/workspaces/{slug}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        WorkspaceEntity ws = access.workspace();
        if (body.containsKey("name") && body.get("name") != null) {
            ws.setName(String.valueOf(body.get("name")).trim());
        }
        if (body.containsKey("organization_size")) {
            ws.setOrganizationSize(
                    body.get("organization_size") != null
                            ? String.valueOf(body.get("organization_size"))
                            : null);
        }
        if (body.containsKey("logo")) {
            ws.setLogo(body.get("logo") != null ? String.valueOf(body.get("logo")) : null);
        }
        if (body.containsKey("timezone") && body.get("timezone") != null) {
            ws.setTimezone(String.valueOf(body.get("timezone")));
        }
        if (body.containsKey("background_color") && body.get("background_color") != null) {
            ws.setBackgroundColor(String.valueOf(body.get("background_color")));
        }
        ws = workspaceRepository.save(ws);
        return ResponseEntity.ok(mapper.toWorkspace(ws, access.role()));
    }

    @DeleteMapping("/workspaces/{slug}")
    @Transactional
    public ResponseEntity<Void> deleteWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        WorkspaceEntity ws = access.workspace();
        ws.softDelete();
        workspaceRepository.save(ws);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/workspaces/{slug}/workspace-members/me")
    public ResponseEntity<Map<String, Object>> getMyMembership(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        UserEntity user = userRepository.findById(principal.getUserId()).orElse(null);
        return ResponseEntity.ok(mapper.toWorkspaceMember(access.membership(), user));
    }

    @SuppressWarnings("unchecked")
    @PatchMapping("/workspaces/{slug}/workspace-members/me")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateMyMembership(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        WorkspaceMemberEntity wm = access.membership();
        if (body.get("view_props") instanceof Map<?, ?> m) {
            wm.setViewProps((Map<String, Object>) m);
        }
        if (body.get("default_props") instanceof Map<?, ?> m) {
            wm.setDefaultProps((Map<String, Object>) m);
        }
        if (body.get("issue_props") instanceof Map<?, ?> m) {
            wm.setIssueProps((Map<String, Object>) m);
        }
        if (body.get("explored_features") instanceof Map<?, ?> m) {
            wm.setExploredFeatures((Map<String, Object>) m);
        }
        if (body.get("getting_started_checklist") instanceof Map<?, ?> m) {
            wm.setGettingStartedChecklist((Map<String, Object>) m);
        }
        if (body.get("tips") instanceof Map<?, ?> m) {
            wm.setTips((Map<String, Object>) m);
        }
        wm = workspaceMemberRepository.save(wm);
        UserEntity user = userRepository.findById(principal.getUserId()).orElse(null);
        return ResponseEntity.ok(mapper.toWorkspaceMember(wm, user));
    }

    @GetMapping("/workspaces/{slug}/members")
    public ResponseEntity<List<Map<String, Object>>> listMembers(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<WorkspaceMemberEntity> members =
                workspaceMemberRepository.findAllByWorkspaceIdAndIsActiveTrueOrderByCreatedAtAsc(
                        access.workspaceId());
        List<Map<String, Object>> result =
                members.stream()
                        .map(
                                m ->
                                        mapper.toWorkspaceMember(
                                                m,
                                                userRepository
                                                        .findById(m.getMemberId())
                                                        .orElse(null)))
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PatchMapping("/workspaces/{slug}/members/{pk}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateMember(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        WorkspaceMemberEntity wm =
                workspaceMemberRepository
                        .findByIdAndWorkspaceId(pk, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Workspace member not found"));
        if (body.containsKey("role") && body.get("role") != null) {
            short newRole = Short.parseShort(String.valueOf(body.get("role")));
            if (newRole > access.role()) {
                throw PlaneApiException.forbidden("Cannot assign a role higher than your own");
            }
            wm.setRole(newRole);
        }
        wm = workspaceMemberRepository.save(wm);
        UserEntity user = userRepository.findById(wm.getMemberId()).orElse(null);
        return ResponseEntity.ok(mapper.toWorkspaceMember(wm, user));
    }

    @DeleteMapping("/workspaces/{slug}/members/{pk}")
    @Transactional
    public ResponseEntity<Void> removeMember(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        WorkspaceMemberEntity wm =
                workspaceMemberRepository
                        .findByIdAndWorkspaceId(pk, access.workspaceId())
                        .orElseThrow(() -> PlaneApiException.notFound("Workspace member not found"));
        wm.setActive(false);
        wm.softDelete();
        workspaceMemberRepository.save(wm);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/workspaces/{slug}/members/leave")
    @Transactional
    public ResponseEntity<Void> leaveWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        WorkspaceMemberEntity wm = access.membership();
        wm.setActive(false);
        wm.softDelete();
        workspaceMemberRepository.save(wm);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/workspaces/{slug}/invitations")
    public ResponseEntity<List<Map<String, Object>>> listInvitations(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        List<Map<String, Object>> result =
                inviteRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(access.workspaceId())
                        .stream()
                        .map(mapper::toWorkspaceInvite)
                        .toList();
        return ResponseEntity.ok(result);
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/workspaces/{slug}/invitations")
    @Transactional
    public ResponseEntity<Map<String, Object>> inviteMembers(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        Object rawEmails = body.get("emails");
        if (!(rawEmails instanceof List<?> list) || list.isEmpty()) {
            throw PlaneApiException.badRequest("emails list is required");
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> entry) {
                String email =
                        entry.get("email") != null
                                ? String.valueOf(entry.get("email")).trim().toLowerCase(Locale.ROOT)
                                : "";
                short role =
                        entry.get("role") != null
                                ? Short.parseShort(String.valueOf(entry.get("role")))
                                : (short) PlaneRbacService.ROLE_MEMBER;
                if (!email.isBlank()
                        && !inviteRepository.existsByWorkspaceIdAndEmailIgnoreCaseAndAcceptedFalse(
                                access.workspaceId(), email)) {
                    WorkspaceMemberInviteEntity inv = new WorkspaceMemberInviteEntity();
                    inv.setWorkspaceId(access.workspaceId());
                    inv.setEmail(email);
                    inv.setRole(role);
                    inv.setToken(UUID.randomUUID().toString().replace("-", ""));
                    inviteRepository.save(inv);
                }
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("message", "Emails sent successfully"));
    }

    @DeleteMapping("/workspaces/{slug}/invitations/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteInvitation(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(
                        principal.getUserId(), slug, PlaneRbacService.ROLE_ADMIN);
        inviteRepository
                .findByIdAndWorkspaceId(pk, access.workspaceId())
                .ifPresent(
                        inv -> {
                            inv.softDelete();
                            inviteRepository.save(inv);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/me/invitations/workspaces")
    public ResponseEntity<List<Map<String, Object>>> myWorkspaceInvitations(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user =
                userRepository
                        .findById(principal.getUserId())
                        .orElseThrow(() -> PlaneApiException.unauthorized("User not found"));
        List<Map<String, Object>> result =
                inviteRepository.findAllByEmailIgnoreCaseAndAcceptedFalse(user.getEmail()).stream()
                        .map(
                                inv -> {
                                    Map<String, Object> m = mapper.toWorkspaceInvite(inv);
                                    workspaceRepository
                                            .findById(inv.getWorkspaceId())
                                            .ifPresent(
                                                    ws ->
                                                            m.put(
                                                                    "workspace",
                                                                    mapper.toWorkspace(ws, null)));
                                    return m;
                                })
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/workspaces/{slug}/invitations/{pk}/join")
    @Transactional
    public ResponseEntity<Map<String, Object>> acceptInvitation(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceEntity ws =
                workspaceRepository
                        .findBySlug(slug)
                        .orElseThrow(() -> PlaneApiException.notFound("Workspace not found"));
        WorkspaceMemberInviteEntity inv =
                inviteRepository
                        .findByIdAndWorkspaceId(pk, ws.getId())
                        .orElseThrow(() -> PlaneApiException.notFound("Invitation not found"));
        UserEntity user =
                userRepository
                        .findById(principal.getUserId())
                        .orElseThrow(() -> PlaneApiException.unauthorized("User not found"));
        if (!inv.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw PlaneApiException.forbidden("Invitation does not match authenticated user");
        }
        inv.setAccepted(true);
        inv.setRespondedAt(OffsetDateTime.now(ZoneOffset.UTC));
        inviteRepository.save(inv);

        WorkspaceMemberEntity wm =
                workspaceMemberRepository
                        .findByWorkspaceIdAndMemberId(ws.getId(), user.getId())
                        .orElseGet(
                                () -> {
                                    WorkspaceMemberEntity m = new WorkspaceMemberEntity();
                                    m.setWorkspaceId(ws.getId());
                                    m.setMemberId(user.getId());
                                    return m;
                                });
        wm.setRole(inv.getRole());
        wm.setActive(true);
        wm.setDeletedAt(null);
        workspaceMemberRepository.save(wm);

        return ResponseEntity.ok(Map.of("message", "Joined workspace successfully"));
    }

    @GetMapping("/workspaces/{slug}/user-favorites")
    public ResponseEntity<List<Map<String, Object>>> listFavorites(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> list =
                favoriteRepository
                        .findAllByWorkspaceIdAndUserIdOrderBySequenceAsc(
                                access.workspaceId(), principal.getUserId())
                        .stream()
                        .map(mapper::toFavorite)
                        .toList();
        return ResponseEntity.ok(list);
    }

    @PostMapping("/workspaces/{slug}/user-favorites")
    @Transactional
    public ResponseEntity<Map<String, Object>> createFavorite(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        UserFavoriteEntity fav = new UserFavoriteEntity();
        fav.setWorkspaceId(access.workspaceId());
        fav.setUserId(principal.getUserId());
        fav.setEntityType(
                body.get("entity_type") != null ? String.valueOf(body.get("entity_type")) : "project");
        if (body.get("entity_identifier") != null) {
            fav.setEntityIdentifier(UUID.fromString(String.valueOf(body.get("entity_identifier"))));
        }
        if (body.get("project_id") != null) {
            fav.setProjectId(UUID.fromString(String.valueOf(body.get("project_id"))));
        }
        if (body.get("name") != null) {
            fav.setName(String.valueOf(body.get("name")));
        }
        if (body.get("is_folder") != null) {
            fav.setFolder(Boolean.parseBoolean(String.valueOf(body.get("is_folder"))));
        }
        fav = favoriteRepository.save(fav);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toFavorite(fav));
    }

    @DeleteMapping("/workspaces/{slug}/user-favorites/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteFavorite(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        favoriteRepository
                .findByIdAndWorkspaceIdAndUserId(pk, access.workspaceId(), principal.getUserId())
                .ifPresent(
                        fav -> {
                            fav.softDelete();
                            favoriteRepository.save(fav);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/workspaces/{slug}/stickies")
    public ResponseEntity<Map<String, Object>> listStickies(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Map<String, Object>> items =
                stickyRepository
                        .findAllByWorkspaceIdAndOwnerIdOrderBySortOrderAsc(
                                access.workspaceId(), principal.getUserId())
                        .stream()
                        .map(mapper::toSticky)
                        .toList();
        return ResponseEntity.ok(Map.of("results", items, "total_count", items.size()));
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/workspaces/{slug}/stickies")
    @Transactional
    public ResponseEntity<Map<String, Object>> createSticky(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        StickyEntity st = new StickyEntity();
        st.setWorkspaceId(access.workspaceId());
        st.setOwnerId(principal.getUserId());
        if (body.get("name") != null) st.setName(String.valueOf(body.get("name")));
        if (body.get("description_html") != null) {
            st.setDescriptionHtml(String.valueOf(body.get("description_html")));
        }
        if (body.get("description") instanceof Map<?, ?> m) {
            st.setDescription((Map<String, Object>) m);
        }
        if (body.get("color") != null) st.setColor(String.valueOf(body.get("color")));
        if (body.get("background_color") != null) {
            st.setBackgroundColor(String.valueOf(body.get("background_color")));
        }
        st = stickyRepository.save(st);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toSticky(st));
    }

    @PatchMapping("/workspaces/{slug}/stickies/{pk}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateSticky(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        StickyEntity st =
                stickyRepository
                        .findByIdAndWorkspaceIdAndOwnerId(
                                pk, access.workspaceId(), principal.getUserId())
                        .orElseThrow(() -> PlaneApiException.notFound("Sticky not found"));
        if (body.containsKey("name")) {
            st.setName(body.get("name") != null ? String.valueOf(body.get("name")) : null);
        }
        if (body.containsKey("description_html") && body.get("description_html") != null) {
            st.setDescriptionHtml(String.valueOf(body.get("description_html")));
        }
        if (body.containsKey("color")) {
            st.setColor(body.get("color") != null ? String.valueOf(body.get("color")) : null);
        }
        if (body.containsKey("background_color")) {
            st.setBackgroundColor(
                    body.get("background_color") != null
                            ? String.valueOf(body.get("background_color"))
                            : null);
        }
        st = stickyRepository.save(st);
        return ResponseEntity.ok(mapper.toSticky(st));
    }

    @DeleteMapping("/workspaces/{slug}/stickies/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteSticky(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        stickyRepository
                .findByIdAndWorkspaceIdAndOwnerId(pk, access.workspaceId(), principal.getUserId())
                .ifPresent(
                        st -> {
                            st.softDelete();
                            stickyRepository.save(st);
                        });
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/workspaces/{slug}/labels")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceLabels(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                labelRepository.findAllByWorkspaceIdOrderBySortOrderAsc(access.workspaceId())
                        .stream()
                        .map(mapper::toLabel)
                        .toList());
    }

    @GetMapping("/workspaces/{slug}/states")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceStates(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                stateRepository.findAllByWorkspaceIdOrderBySequenceAsc(access.workspaceId())
                        .stream()
                        .map(mapper::toState)
                        .toList());
    }

    @GetMapping("/workspaces/{slug}/dashboard")
    public ResponseEntity<Map<String, Object>> workspaceDashboard(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        Long assignedCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issue_assignees ia "
                                        + "JOIN public.issues i ON i.id = ia.issue_id "
                                        + "WHERE ia.assignee_id = ? AND i.workspace_id = ? "
                                        + "AND ia.deleted_at IS NULL AND i.deleted_at IS NULL",
                                principal.getUserId(),
                                access.workspaceId())
                        .into(Long.class);
        Long createdCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.issues WHERE created_by_id = ? "
                                        + "AND workspace_id = ? AND deleted_at IS NULL",
                                principal.getUserId(),
                                access.workspaceId())
                        .into(Long.class);
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("assigned_issues_count", assignedCount != null ? assignedCount : 0L);
        stats.put("created_issues_count", createdCount != null ? createdCount : 0L);
        stats.put("widgets", List.of());
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/workspaces/{slug}/user-properties")
    @Transactional
    public ResponseEntity<Map<String, Object>> getWorkspaceUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug)
            throws Exception {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                loadOrCreateWorkspaceUserProperties(
                        access.workspaceId(), principal.getUserId()));
    }

    @PatchMapping("/workspaces/{slug}/user-properties")
    @Transactional
    public ResponseEntity<Map<String, Object>> patchWorkspaceUserProperties(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body)
            throws Exception {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        Map<String, Object> current =
                loadOrCreateWorkspaceUserProperties(access.workspaceId(), principal.getUserId());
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
        String navCtrl =
                body.containsKey("navigation_control_preference")
                                && body.get("navigation_control_preference") != null
                        ? String.valueOf(body.get("navigation_control_preference"))
                        : String.valueOf(current.get("navigation_control_preference"));
        int navLimit =
                body.containsKey("navigation_project_limit")
                                && body.get("navigation_project_limit") != null
                        ? Integer.parseInt(String.valueOf(body.get("navigation_project_limit")))
                        : ((Number) current.get("navigation_project_limit")).intValue();
        dsl.execute(
                "UPDATE public.workspace_user_properties "
                        + "SET filters = ?::jsonb, display_filters = ?::jsonb, display_properties = ?::jsonb, "
                        + "rich_filters = ?::jsonb, navigation_control_preference = ?, navigation_project_limit = ?, "
                        + "updated_at = NOW(), updated_by_id = ? WHERE id = ?",
                objectMapper.writeValueAsString(filters != null ? filters : Map.of()),
                objectMapper.writeValueAsString(displayFilters != null ? displayFilters : Map.of()),
                objectMapper.writeValueAsString(displayProps != null ? displayProps : Map.of()),
                objectMapper.writeValueAsString(richFilters != null ? richFilters : Map.of()),
                navCtrl,
                navLimit,
                principal.getUserId(),
                id);
        return ResponseEntity.ok(
                loadOrCreateWorkspaceUserProperties(access.workspaceId(), principal.getUserId()));
    }

    @GetMapping("/workspaces/{slug}/sidebar-preferences")
    public ResponseEntity<Map<String, Map<String, Object>>> getSidebarPreferences(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT key, is_pinned, sort_order FROM public.workspace_user_preferences "
                                + "WHERE workspace_id = ? AND user_id = ? AND deleted_at IS NULL ORDER BY sort_order ASC",
                        access.workspaceId(),
                        principal.getUserId());
        Map<String, Map<String, Object>> map = new LinkedHashMap<>();
        for (Record r : rows) {
            map.put(
                    r.get("key", String.class),
                    Map.of(
                            "is_pinned",
                            r.get("is_pinned", Boolean.class),
                            "sort_order",
                            r.get("sort_order", Double.class)));
        }
        return ResponseEntity.ok(map);
    }

    @PatchMapping("/workspaces/{slug}/sidebar-preferences/{key}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateSidebarPreference(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable String key,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        boolean isPinned =
                body.containsKey("is_pinned")
                        && Boolean.parseBoolean(String.valueOf(body.get("is_pinned")));
        double sortOrder =
                body.containsKey("sort_order") && body.get("sort_order") != null
                        ? Double.parseDouble(String.valueOf(body.get("sort_order")))
                        : 65535.0;
        dsl.execute(
                "UPDATE public.workspace_user_preferences SET is_pinned = ?, sort_order = ?, updated_at = NOW() "
                        + "WHERE workspace_id = ? AND user_id = ? AND key = ? AND deleted_at IS NULL",
                isPinned,
                sortOrder,
                access.workspaceId(),
                principal.getUserId(),
                key);
        return ResponseEntity.ok(
                Map.of("key", key, "is_pinned", isPinned, "sort_order", sortOrder));
    }

    @GetMapping("/workspaces/{slug}/home-preferences")
    public ResponseEntity<List<Map<String, Object>>> getHomePreferences(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT key, is_enabled, sort_order FROM public.workspace_home_preferences "
                                + "WHERE workspace_id = ? AND user_id = ? AND deleted_at IS NULL ORDER BY sort_order ASC",
                        access.workspaceId(),
                        principal.getUserId());
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r ->
                                        Map.<String, Object>of(
                                                "key",
                                                r.get("key"),
                                                "is_enabled",
                                                r.get("is_enabled"),
                                                "sort_order",
                                                r.get("sort_order")))
                        .toList());
    }

    @PatchMapping("/workspaces/{slug}/home-preferences/{key}")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateHomePreference(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable String key,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        boolean isEnabled =
                !body.containsKey("is_enabled")
                        || Boolean.parseBoolean(String.valueOf(body.get("is_enabled")));
        dsl.execute(
                "UPDATE public.workspace_home_preferences SET is_enabled = ?, updated_at = NOW() "
                        + "WHERE workspace_id = ? AND user_id = ? AND key = ? AND deleted_at IS NULL",
                isEnabled,
                access.workspaceId(),
                principal.getUserId(),
                key);
        return ResponseEntity.ok(Map.of("key", key, "is_enabled", isEnabled));
    }

    @GetMapping("/workspaces/{slug}/quick-links")
    public ResponseEntity<List<Map<String, Object>>> listQuickLinks(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, title, url, created_at, updated_at, owner_id FROM public.workspace_user_links "
                                + "WHERE workspace_id = ? AND owner_id = ? AND deleted_at IS NULL ORDER BY created_at DESC",
                        access.workspaceId(),
                        principal.getUserId());
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("title", r.get("title"));
                                    m.put("url", r.get("url"));
                                    m.put("owner", r.get("owner_id"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    return m;
                                })
                        .toList());
    }

    @PostMapping("/workspaces/{slug}/quick-links")
    @Transactional
    public ResponseEntity<Map<String, Object>> createQuickLink(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @RequestBody Map<String, Object> body) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        UUID id = UUID.randomUUID();
        String title = body.get("title") != null ? String.valueOf(body.get("title")) : null;
        String url = body.get("url") != null ? String.valueOf(body.get("url")) : "";
        dsl.execute(
                "INSERT INTO public.workspace_user_links "
                        + "(id, created_at, updated_at, workspace_id, owner_id, created_by_id, updated_by_id, title, url, metadata) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?, '{}'::jsonb)",
                id,
                access.workspaceId(),
                principal.getUserId(),
                principal.getUserId(),
                principal.getUserId(),
                title,
                url);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", id, "title", title != null ? title : "", "url", url));
    }

    @DeleteMapping("/workspaces/{slug}/quick-links/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteQuickLink(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @PathVariable String slug,
            @PathVariable UUID pk) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        dsl.execute(
                "UPDATE public.workspace_user_links SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE id = ? AND workspace_id = ? AND owner_id = ? AND deleted_at IS NULL",
                pk,
                access.workspaceId(),
                principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/workspaces/{slug}/recent-visits")
    public ResponseEntity<List<Map<String, Object>>> listRecentVisits(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, entity_name, entity_identifier, visited_at FROM public.user_recent_visits "
                                + "WHERE workspace_id = ? AND user_id = ? AND deleted_at IS NULL "
                                + "ORDER BY visited_at DESC LIMIT 20",
                        access.workspaceId(),
                        principal.getUserId());
        return ResponseEntity.ok(
                rows.stream()
                        .map(
                                r ->
                                        Map.<String, Object>of(
                                                "id",
                                                r.get("id"),
                                                "entity_name",
                                                r.get("entity_name"),
                                                "entity_identifier",
                                                r.get("entity_identifier"),
                                                "visited_at",
                                                r.get("visited_at"),
                                                "entity_data",
                                                Map.of()))
                        .toList());
    }

    @GetMapping("/workspaces/{slug}/project-members")
    public ResponseEntity<Map<String, List<Map<String, Object>>>> listWorkspaceProjectMembers(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        WorkspaceAccess access =
                rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, project_id, member_id, role, created_at FROM public.project_members "
                                + "WHERE workspace_id = ? AND is_active = true AND deleted_at IS NULL",
                        access.workspaceId());
        Map<String, List<Map<String, Object>>> dict = new LinkedHashMap<>();
        for (Record r : rows) {
            String pid = String.valueOf(r.get("project_id"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("member", r.get("member_id"));
            m.put("role", r.get("role"));
            m.put("original_role", r.get("role"));
            m.put("created_at", r.get("created_at"));
            dict.computeIfAbsent(pid, k -> new ArrayList<>()).add(m);
        }
        return ResponseEntity.ok(dict);
    }

    @GetMapping("/workspaces/{slug}/estimates")
    public ResponseEntity<List<Map<String, Object>>> listWorkspaceEstimates(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(List.of());
    }

    @GetMapping("/workspaces/{slug}/draft-issues")
    public ResponseEntity<Map<String, Object>> listDraftIssues(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        rbac.requireWorkspaceRole(principal.getUserId(), slug, PlaneRbacService.ROLE_GUEST);
        return ResponseEntity.ok(
                so.plane.common.pagination.CursorPageResponse.envelope(
                        List.of(), 0L, 0, 100, 0, null, null));
    }

    private Map<String, Object> loadOrCreateWorkspaceUserProperties(
            UUID workspaceId, UUID userId) throws Exception {
        Record r =
                dsl.fetchOne(
                        "SELECT id, created_at, updated_at, workspace_id, user_id, "
                                + "filters::text AS filters_json, display_filters::text AS display_filters_json, "
                                + "display_properties::text AS display_properties_json, rich_filters::text AS rich_filters_json, "
                                + "navigation_control_preference, navigation_project_limit "
                                + "FROM public.workspace_user_properties "
                                + "WHERE workspace_id = ? AND user_id = ? AND deleted_at IS NULL LIMIT 1",
                        workspaceId,
                        userId);
        if (r == null) {
            UUID id = UUID.randomUUID();
            String displayFiltersJson =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "display_filters",
                                    Map.of(
                                            "layout",
                                            "list",
                                            "order_by",
                                            "-created_at",
                                            "sub_issue",
                                            true,
                                            "show_empty_groups",
                                            true)));
            String displayPropsJson =
                    objectMapper.writeValueAsString(
                            Map.of(
                                    "display_properties",
                                    Map.of("key", true, "state", true, "priority", true)));
            dsl.execute(
                    "INSERT INTO public.workspace_user_properties "
                            + "(id, created_at, updated_at, workspace_id, user_id, created_by_id, updated_by_id, "
                            + "filters, display_filters, display_properties, rich_filters, navigation_control_preference, navigation_project_limit) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, '{}'::jsonb, ?::jsonb, ?::jsonb, '{}'::jsonb, 'ACCORDION', 10)",
                    id,
                    workspaceId,
                    userId,
                    userId,
                    userId,
                    displayFiltersJson,
                    displayPropsJson);
            r =
                    dsl.fetchOne(
                            "SELECT id, created_at, updated_at, workspace_id, user_id, "
                                    + "filters::text AS filters_json, display_filters::text AS display_filters_json, "
                                    + "display_properties::text AS display_properties_json, rich_filters::text AS rich_filters_json, "
                                    + "navigation_control_preference, navigation_project_limit "
                                    + "FROM public.workspace_user_properties WHERE id = ?",
                            id);
        }
        TypeReference<Map<String, Object>> mapType = new TypeReference<>() {};
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("created_at", r.get("created_at"));
        m.put("updated_at", r.get("updated_at"));
        m.put("workspace", r.get("workspace_id"));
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
        m.put("navigation_control_preference", r.get("navigation_control_preference"));
        m.put("navigation_project_limit", r.get("navigation_project_limit"));
        return m;
    }
}
