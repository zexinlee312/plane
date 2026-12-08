/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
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
            DSLContext dsl) {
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
}
