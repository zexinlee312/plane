/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import so.plane.appapi.mapper.UserMapper;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.auth.session.PlaneSessionService;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.AccountEntity;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.AccountRepository;
import so.plane.domain.repository.InstanceAdminRepository;
import so.plane.domain.repository.InstanceRepository;
import so.plane.domain.repository.ProfileRepository;
import so.plane.domain.repository.UserRepository;

/**
 * Mirrors plane.app.urls.user (/api/users/*).
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final AccountRepository accountRepository;
    private final InstanceRepository instanceRepository;
    private final InstanceAdminRepository instanceAdminRepository;
    private final PlaneSessionService sessionService;
    private final UserMapper mapper;
    private final DSLContext dsl;

    public UserController(
            UserRepository userRepository,
            ProfileRepository profileRepository,
            AccountRepository accountRepository,
            InstanceRepository instanceRepository,
            InstanceAdminRepository instanceAdminRepository,
            PlaneSessionService sessionService,
            UserMapper mapper,
            DSLContext dsl) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.accountRepository = accountRepository;
        this.instanceRepository = instanceRepository;
        this.instanceAdminRepository = instanceAdminRepository;
        this.sessionService = sessionService;
        this.mapper = mapper;
        this.dsl = dsl;
    }

    @GetMapping("/session")
    public ResponseEntity<Map<String, Object>> userSession(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        if (principal != null) {
            Optional<UserEntity> userOpt = userRepository.findById(principal.getUserId());
            if (userOpt.isPresent()) {
                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("is_authenticated", true);
                resp.put("user", mapper.toUserMe(userOpt.get()));
                return ResponseEntity.ok(resp);
            }
        }
        return ResponseEntity.ok(Map.of("is_authenticated", false));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getMe(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user = requireUser(principal);
        return ResponseEntity.ok(mapper.toUserMe(user));
    }

    @PatchMapping("/me")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateMe(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body) {
        UserEntity user = requireUser(principal);
        if (body.containsKey("first_name") && body.get("first_name") != null) {
            user.setFirstName(String.valueOf(body.get("first_name")));
        }
        if (body.containsKey("last_name") && body.get("last_name") != null) {
            user.setLastName(String.valueOf(body.get("last_name")));
        }
        if (body.containsKey("display_name") && body.get("display_name") != null) {
            user.setDisplayName(String.valueOf(body.get("display_name")));
        }
        if (body.containsKey("user_timezone") && body.get("user_timezone") != null) {
            user.setUserTimezone(String.valueOf(body.get("user_timezone")));
        }
        if (body.containsKey("avatar")) {
            user.setAvatar(body.get("avatar") != null ? String.valueOf(body.get("avatar")) : "");
        }
        if (body.containsKey("cover_image")) {
            user.setCoverImage(
                    body.get("cover_image") != null ? String.valueOf(body.get("cover_image")) : null);
        }
        user = userRepository.save(user);
        return ResponseEntity.ok(mapper.toUserMe(user));
    }

    @DeleteMapping("/me")
    @Transactional
    public ResponseEntity<Void> deactivateMe(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        UserEntity user = requireUser(principal);
        user.setActive(false);
        userRepository.save(user);
        sessionService.destroySession(request, response, false);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/settings")
    public ResponseEntity<Map<String, Object>> getMeSettings(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user = requireUser(principal);
        ProfileEntity profile = getOrCreateProfile(user.getId());

        Long invitesCount =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspace_member_invites WHERE email = ? AND deleted_at IS NULL",
                                user.getEmail())
                        .into(Long.class);
        long invites = invitesCount != null ? invitesCount : 0L;

        Map<String, Object> workspaceInfo = new LinkedHashMap<>();
        Record lastWs = null;
        if (profile.getLastWorkspaceId() != null) {
            lastWs =
                    dsl.fetchOne(
                            "SELECT w.id, w.slug, w.name FROM public.workspaces w "
                                    + "JOIN public.workspace_members wm ON wm.workspace_id = w.id "
                                    + "WHERE w.id = ? AND w.deleted_at IS NULL AND wm.member_id = ? "
                                    + "AND wm.is_active = true AND wm.deleted_at IS NULL",
                            profile.getLastWorkspaceId(),
                            user.getId());
        }
        if (lastWs != null) {
            workspaceInfo.put("last_workspace_id", lastWs.get("id"));
            workspaceInfo.put("last_workspace_slug", lastWs.get("slug"));
            workspaceInfo.put("last_workspace_name", lastWs.get("name"));
            workspaceInfo.put("last_workspace_logo", "");
            workspaceInfo.put("fallback_workspace_id", lastWs.get("id"));
            workspaceInfo.put("fallback_workspace_slug", lastWs.get("slug"));
            workspaceInfo.put("invites", invites);
        } else {
            Record fallbackWs =
                    dsl.fetchOne(
                            "SELECT w.id, w.slug FROM public.workspaces w "
                                    + "JOIN public.workspace_members wm ON wm.workspace_id = w.id "
                                    + "WHERE w.deleted_at IS NULL AND wm.member_id = ? "
                                    + "AND wm.is_active = true AND wm.deleted_at IS NULL "
                                    + "ORDER BY w.created_at ASC LIMIT 1",
                            user.getId());
            workspaceInfo.put("last_workspace_id", null);
            workspaceInfo.put("last_workspace_slug", null);
            workspaceInfo.put(
                    "fallback_workspace_id", fallbackWs != null ? fallbackWs.get("id") : null);
            workspaceInfo.put(
                    "fallback_workspace_slug", fallbackWs != null ? fallbackWs.get("slug") : null);
            workspaceInfo.put("invites", invites);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", user.getId());
        resp.put("email", user.getEmail());
        resp.put("workspace", workspaceInfo);
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/me/instance-admin")
    public ResponseEntity<Map<String, Boolean>> isInstanceAdmin(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user = requireUser(principal);
        boolean isAdmin =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .map(
                                inst ->
                                        instanceAdminRepository.existsByInstanceIdAndUserId(
                                                inst.getId(), user.getId()))
                        .orElse(false);
        return ResponseEntity.ok(Map.of("is_instance_admin", isAdmin));
    }

    @GetMapping("/me/profile")
    public ResponseEntity<Map<String, Object>> getProfile(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user = requireUser(principal);
        return ResponseEntity.ok(mapper.toProfile(getOrCreateProfile(user.getId())));
    }

    @SuppressWarnings("unchecked")
    @PatchMapping("/me/profile")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateProfile(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body) {
        UserEntity user = requireUser(principal);
        ProfileEntity profile = getOrCreateProfile(user.getId());

        if (body.containsKey("theme") && body.get("theme") instanceof Map<?, ?> m) {
            profile.setTheme((Map<String, Object>) m);
        }
        if (body.containsKey("onboarding_step")
                && body.get("onboarding_step") instanceof Map<?, ?> m) {
            profile.setOnboardingStep((Map<String, Object>) m);
        }
        if (body.containsKey("product_tour") && body.get("product_tour") instanceof Map<?, ?> m) {
            profile.setProductTour((Map<String, Object>) m);
        }
        if (body.containsKey("goals") && body.get("goals") instanceof Map<?, ?> m) {
            profile.setGoals((Map<String, Object>) m);
        }
        if (body.containsKey("role")) {
            profile.setRole(body.get("role") != null ? String.valueOf(body.get("role")) : null);
        }
        if (body.containsKey("use_case")) {
            profile.setUseCase(
                    body.get("use_case") != null ? String.valueOf(body.get("use_case")) : null);
        }
        if (body.containsKey("company_name") && body.get("company_name") != null) {
            profile.setCompanyName(String.valueOf(body.get("company_name")));
        }
        if (body.containsKey("language") && body.get("language") != null) {
            profile.setLanguage(String.valueOf(body.get("language")));
        }
        if (body.containsKey("is_onboarded") && body.get("is_onboarded") != null) {
            profile.setOnboarded(Boolean.parseBoolean(String.valueOf(body.get("is_onboarded"))));
        }
        if (body.containsKey("is_tour_completed") && body.get("is_tour_completed") != null) {
            profile.setTourCompleted(
                    Boolean.parseBoolean(String.valueOf(body.get("is_tour_completed"))));
        }
        if (body.containsKey("start_of_the_week") && body.get("start_of_the_week") != null) {
            profile.setStartOfTheWeek(
                    Short.parseShort(String.valueOf(body.get("start_of_the_week"))));
        }
        if (body.containsKey("last_workspace_id")) {
            profile.setLastWorkspaceId(
                    body.get("last_workspace_id") != null
                            ? UUID.fromString(String.valueOf(body.get("last_workspace_id")))
                            : null);
        }
        profile = profileRepository.save(profile);
        return ResponseEntity.ok(mapper.toProfile(profile));
    }

    @PatchMapping("/me/onboard")
    @Transactional
    public ResponseEntity<Map<String, String>> updateOnboarded(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body) {
        ProfileEntity profile = getOrCreateProfile(requireUser(principal).getId());
        profile.setOnboarded(
                body.containsKey("is_onboarded")
                        && Boolean.parseBoolean(String.valueOf(body.get("is_onboarded"))));
        profileRepository.save(profile);
        return ResponseEntity.ok(Map.of("message", "Updated successfully"));
    }

    @PatchMapping("/me/tour-completed")
    @Transactional
    public ResponseEntity<Map<String, String>> updateTourCompleted(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body) {
        ProfileEntity profile = getOrCreateProfile(requireUser(principal).getId());
        profile.setTourCompleted(
                body.containsKey("is_tour_completed")
                        && Boolean.parseBoolean(String.valueOf(body.get("is_tour_completed"))));
        profileRepository.save(profile);
        return ResponseEntity.ok(Map.of("message", "Updated successfully"));
    }

    @GetMapping("/me/accounts")
    public ResponseEntity<List<Map<String, Object>>> listAccounts(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        List<AccountEntity> accounts =
                accountRepository.findAllByUserIdOrderByCreatedAtDesc(
                        requireUser(principal).getId());
        return ResponseEntity.ok(accounts.stream().map(mapper::toAccount).toList());
    }

    @DeleteMapping("/me/accounts/{pk}")
    @Transactional
    public ResponseEntity<Void> deleteAccount(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable UUID pk) {
        accountRepository
                .findByIdAndUserId(pk, requireUser(principal).getId())
                .ifPresent(accountRepository::delete);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/workspaces")
    public ResponseEntity<List<Map<String, Object>>> listMyWorkspaces(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UUID userId = requireUser(principal).getId();
        List<Record> rows =
                dsl.fetch(
                        "SELECT w.id, w.name, w.slug, w.logo, w.organization_size, w.created_at, "
                                + "w.updated_at, w.owner_id, wm.role, "
                                + "(SELECT count(*) FROM public.workspace_members m WHERE m.workspace_id = w.id AND m.is_active = true AND m.deleted_at IS NULL) AS total_members, "
                                + "(SELECT count(*) FROM public.issues i WHERE i.workspace_id = w.id AND i.deleted_at IS NULL) AS total_issues "
                                + "FROM public.workspaces w "
                                + "JOIN public.workspace_members wm ON wm.workspace_id = w.id "
                                + "WHERE w.deleted_at IS NULL AND wm.member_id = ? "
                                + "AND wm.is_active = true AND wm.deleted_at IS NULL "
                                + "ORDER BY w.created_at ASC",
                        userId);
        List<Map<String, Object>> result =
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("name", r.get("name"));
                                    m.put("slug", r.get("slug"));
                                    m.put("logo", r.get("logo"));
                                    m.put("logo_url", r.get("logo"));
                                    m.put("organization_size", r.get("organization_size"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    m.put("owner", r.get("owner_id"));
                                    m.put("role", r.get("role"));
                                    m.put("total_members", r.get("total_members"));
                                    m.put("total_issues", r.get("total_issues"));
                                    return m;
                                })
                        .toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/me/workspaces/{slug}/project-roles")
    public ResponseEntity<Map<String, Short>> listMyProjectRoles(
            @AuthenticationPrincipal PlaneUserPrincipal principal, @PathVariable String slug) {
        UUID userId = requireUser(principal).getId();
        List<Record> rows =
                dsl.fetch(
                        "SELECT pm.project_id, pm.role "
                                + "FROM public.project_members pm "
                                + "JOIN public.workspaces w ON w.id = pm.workspace_id "
                                + "JOIN public.workspace_members wm ON wm.workspace_id = w.id AND wm.member_id = pm.member_id "
                                + "WHERE w.slug = ? AND w.deleted_at IS NULL "
                                + "AND pm.member_id = ? AND pm.is_active = true AND pm.deleted_at IS NULL "
                                + "AND wm.is_active = true AND wm.deleted_at IS NULL",
                        slug,
                        userId);
        Map<String, Short> roles = new LinkedHashMap<>();
        for (Record r : rows) {
            UUID pid = r.get("project_id", UUID.class);
            Short role = r.get("role", Short.class);
            if (pid != null && role != null) {
                roles.put(pid.toString(), role);
            }
        }
        return ResponseEntity.ok(roles);
    }

    @GetMapping("/last-visited-workspace")
    public ResponseEntity<Map<String, Object>> lastVisitedWorkspace(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user = requireUser(principal);
        ProfileEntity profile = getOrCreateProfile(user.getId());
        UUID wsId = profile.getLastWorkspaceId();
        if (wsId == null) {
            Record fallback =
                    dsl.fetchOne(
                            "SELECT w.id FROM public.workspaces w "
                                    + "JOIN public.workspace_members wm ON wm.workspace_id = w.id "
                                    + "WHERE wm.member_id = ? AND wm.is_active = true AND wm.deleted_at IS NULL AND w.deleted_at IS NULL "
                                    + "ORDER BY w.created_at ASC LIMIT 1",
                            user.getId());
            if (fallback != null) {
                wsId = fallback.get("id", UUID.class);
            }
        }
        if (wsId == null) {
            return ResponseEntity.ok(
                    Map.of("workspace_details", Map.of(), "project_details", List.of()));
        }
        Record ws =
                dsl.fetchOne(
                        "SELECT id, name, slug, logo, organization_size, owner_id, created_at, updated_at "
                                + "FROM public.workspaces WHERE id = ? AND deleted_at IS NULL",
                        wsId);
        if (ws == null) {
            return ResponseEntity.ok(
                    Map.of("workspace_details", Map.of(), "project_details", List.of()));
        }
        Map<String, Object> wsMap = new LinkedHashMap<>();
        wsMap.put("id", ws.get("id"));
        wsMap.put("name", ws.get("name"));
        wsMap.put("slug", ws.get("slug"));
        wsMap.put("logo", ws.get("logo"));
        wsMap.put("logo_url", ws.get("logo"));
        wsMap.put("organization_size", ws.get("organization_size"));
        wsMap.put("owner", ws.get("owner_id"));
        wsMap.put("created_at", ws.get("created_at"));
        wsMap.put("updated_at", ws.get("updated_at"));

        List<Record> pms =
                dsl.fetch(
                        "SELECT id, project_id, role, created_at, updated_at "
                                + "FROM public.project_members "
                                + "WHERE workspace_id = ? AND member_id = ? AND is_active = true AND deleted_at IS NULL",
                        wsId,
                        user.getId());
        List<Map<String, Object>> projectDetails =
                pms.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("project", Map.of("id", r.get("project_id")));
                                    m.put("role", r.get("role"));
                                    m.put("original_role", r.get("role"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    return m;
                                })
                        .toList();
        return ResponseEntity.ok(
                Map.of("workspace_details", wsMap, "project_details", projectDetails));
    }

    private UserEntity requireUser(PlaneUserPrincipal principal) {
        if (principal == null) {
            throw PlaneApiException.unauthorized("Authentication credentials were not provided.");
        }
        return userRepository
                .findById(principal.getUserId())
                .orElseThrow(() -> PlaneApiException.unauthorized("User not found"));
    }

    private ProfileEntity getOrCreateProfile(UUID userId) {
        return profileRepository
                .findByUserId(userId)
                .orElseGet(
                        () -> {
                            ProfileEntity p = new ProfileEntity();
                            p.setUserId(userId);
                            return profileRepository.save(p);
                        });
    }
}
