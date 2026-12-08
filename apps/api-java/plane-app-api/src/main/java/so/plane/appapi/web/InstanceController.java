/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
import so.plane.appapi.mapper.UserMapper;
import so.plane.auth.error.AuthErrorCode;
import so.plane.auth.password.DjangoPbkdf2PasswordEncoder;
import so.plane.auth.password.PasswordStrengthValidator;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.auth.session.PlaneSessionService;
import so.plane.auth.util.RedirectUrlBuilder;
import so.plane.common.exception.PlaneApiException;
import so.plane.domain.entity.InstanceAdminEntity;
import so.plane.domain.entity.InstanceConfigurationEntity;
import so.plane.domain.entity.InstanceEntity;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.InstanceAdminRepository;
import so.plane.domain.repository.InstanceConfigurationRepository;
import so.plane.domain.repository.InstanceRepository;
import so.plane.domain.repository.ProfileRepository;
import so.plane.domain.repository.UserRepository;
import so.plane.domain.service.InstanceConfigService;

/**
 * Mirrors plane.license.urls (/api/instances/*) for God Mode admin portal and instance bootstrap.
 */
@RestController
@RequestMapping("/api/instances")
public class InstanceController {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");

    private final InstanceRepository instanceRepository;
    private final InstanceAdminRepository instanceAdminRepository;
    private final InstanceConfigurationRepository configurationRepository;
    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final InstanceConfigService configService;
    private final DjangoPbkdf2PasswordEncoder passwordEncoder;
    private final PasswordStrengthValidator passwordStrengthValidator;
    private final PlaneSessionService sessionService;
    private final UserMapper mapper;
    private final DSLContext dsl;
    private final String adminBaseUrl;
    private final String adminBasePath;
    private final String spaceBaseUrl;
    private final String appBaseUrl;
    private final long fileSizeLimit;

    public InstanceController(
            InstanceRepository instanceRepository,
            InstanceAdminRepository instanceAdminRepository,
            InstanceConfigurationRepository configurationRepository,
            UserRepository userRepository,
            ProfileRepository profileRepository,
            InstanceConfigService configService,
            DjangoPbkdf2PasswordEncoder passwordEncoder,
            PasswordStrengthValidator passwordStrengthValidator,
            PlaneSessionService sessionService,
            UserMapper mapper,
            DSLContext dsl,
            @Value("${plane.urls.admin-base-url:http://localhost:3001}") String adminBaseUrl,
            @Value("${plane.urls.admin-base-path:/god-mode}") String adminBasePath,
            @Value("${plane.urls.space-base-url:http://localhost:3002}") String spaceBaseUrl,
            @Value("${plane.urls.app-base-url:http://localhost:3000}") String appBaseUrl,
            @Value("${plane.storage.file-size-limit:5242880}") long fileSizeLimit) {
        this.instanceRepository = instanceRepository;
        this.instanceAdminRepository = instanceAdminRepository;
        this.configurationRepository = configurationRepository;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.configService = configService;
        this.passwordEncoder = passwordEncoder;
        this.passwordStrengthValidator = passwordStrengthValidator;
        this.sessionService = sessionService;
        this.mapper = mapper;
        this.dsl = dsl;
        this.adminBaseUrl = adminBaseUrl;
        this.adminBasePath = adminBasePath;
        this.spaceBaseUrl = spaceBaseUrl;
        this.appBaseUrl = appBaseUrl;
        this.fileSizeLimit = fileSizeLimit;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getInstance() {
        Optional<InstanceEntity> instanceOpt = instanceRepository.findFirstByOrderByCreatedAtDesc();
        if (instanceOpt.isEmpty()) {
            return ResponseEntity.ok(Map.of("is_activated", false, "is_setup_done", false));
        }

        InstanceEntity instance = instanceOpt.get();
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("ENABLE_SIGNUP", "0");
        defaults.put("DISABLE_WORKSPACE_CREATION", "0");
        defaults.put("IS_GOOGLE_ENABLED", "0");
        defaults.put("IS_GITHUB_ENABLED", "0");
        defaults.put("GITHUB_APP_NAME", "");
        defaults.put("IS_GITLAB_ENABLED", "0");
        defaults.put("IS_GITEA_ENABLED", "0");
        defaults.put("EMAIL_HOST", "");
        defaults.put("ENABLE_MAGIC_LINK_LOGIN", "1");
        defaults.put("ENABLE_EMAIL_PASSWORD", "1");
        defaults.put("SLACK_CLIENT_ID", "");
        defaults.put("UNSPLASH_ACCESS_KEY", "");
        defaults.put("LLM_API_KEY", "");
        Map<String, String> cfg = configService.getValues(defaults);

        Map<String, Object> configData = new LinkedHashMap<>();
        configData.put("enable_signup", "1".equals(cfg.get("ENABLE_SIGNUP")));
        configData.put(
                "is_workspace_creation_disabled",
                "1".equals(cfg.get("DISABLE_WORKSPACE_CREATION")));
        configData.put("is_google_enabled", "1".equals(cfg.get("IS_GOOGLE_ENABLED")));
        configData.put("is_github_enabled", "1".equals(cfg.get("IS_GITHUB_ENABLED")));
        configData.put("is_gitlab_enabled", "1".equals(cfg.get("IS_GITLAB_ENABLED")));
        configData.put("is_gitea_enabled", "1".equals(cfg.get("IS_GITEA_ENABLED")));
        configData.put("is_magic_login_enabled", "1".equals(cfg.get("ENABLE_MAGIC_LINK_LOGIN")));
        configData.put("is_email_password_enabled", "1".equals(cfg.get("ENABLE_EMAIL_PASSWORD")));
        configData.put("github_app_name", cfg.getOrDefault("GITHUB_APP_NAME", ""));
        String slackClientId = cfg.get("SLACK_CLIENT_ID");
        configData.put(
                "slack_client_id",
                (slackClientId == null || slackClientId.isBlank()) ? null : slackClientId);
        configData.put(
                "has_unsplash_configured", !cfg.getOrDefault("UNSPLASH_ACCESS_KEY", "").isBlank());
        configData.put("has_llm_configured", !cfg.getOrDefault("LLM_API_KEY", "").isBlank());
        configData.put("file_size_limit", (double) fileSizeLimit);
        configData.put("is_smtp_configured", !cfg.getOrDefault("EMAIL_HOST", "").isBlank());
        configData.put("admin_base_url", adminBaseUrl);
        configData.put("space_base_url", spaceBaseUrl);
        configData.put("app_base_url", appBaseUrl);
        configData.put(
                "instance_changelog_url",
                System.getenv().getOrDefault("INSTANCE_CHANGELOG_URL", ""));
        configData.put("is_self_managed", true);

        Long wsCount =
                dsl.fetchOne("SELECT count(*) FROM public.workspaces WHERE deleted_at IS NULL")
                        .into(Long.class);
        boolean workspacesExist = wsCount != null && wsCount >= 1L;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("config", configData);
        response.put("instance", mapper.toInstance(instance, workspacesExist));
        return ResponseEntity.ok(response);
    }

    @PatchMapping
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<Map<String, Object>> updateInstance(
            @RequestBody Map<String, Object> body) {
        InstanceEntity instance =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .orElseThrow(() -> PlaneApiException.notFound("Instance not found"));
        if (body.containsKey("instance_name") && body.get("instance_name") != null) {
            instance.setInstanceName(String.valueOf(body.get("instance_name")));
        }
        if (body.containsKey("is_telemetry_enabled") && body.get("is_telemetry_enabled") != null) {
            instance.setTelemetryEnabled(
                    Boolean.parseBoolean(String.valueOf(body.get("is_telemetry_enabled"))));
        }
        if (body.containsKey("is_support_required") && body.get("is_support_required") != null) {
            instance.setSupportRequired(
                    Boolean.parseBoolean(String.valueOf(body.get("is_support_required"))));
        }
        if (body.containsKey("whitelist_emails")) {
            instance.setWhitelistEmails(
                    body.get("whitelist_emails") != null
                            ? String.valueOf(body.get("whitelist_emails"))
                            : null);
        }
        instance = instanceRepository.save(instance);
        Long wsCount =
                dsl.fetchOne("SELECT count(*) FROM public.workspaces WHERE deleted_at IS NULL")
                        .into(Long.class);
        return ResponseEntity.ok(mapper.toInstance(instance, wsCount != null && wsCount >= 1));
    }

    @PostMapping("/admins/sign-up-screen-visited")
    @Transactional
    public ResponseEntity<Void> markSignUpScreenVisited() {
        InstanceEntity instance =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .orElseThrow(() -> PlaneApiException.badRequest("Instance is not configured"));
        instance.setSignupScreenVisited(true);
        instanceRepository.save(instance);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/admins/session")
    public ResponseEntity<Map<String, Object>> adminSession(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        if (principal != null && principal.isInstanceAdmin()) {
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

    @GetMapping("/admins/me")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    public ResponseEntity<Map<String, Object>> adminMe(
            @AuthenticationPrincipal PlaneUserPrincipal principal) {
        UserEntity user =
                userRepository
                        .findById(principal.getUserId())
                        .orElseThrow(() -> PlaneApiException.notFound("User not found"));
        return ResponseEntity.ok(mapper.toUserMe(user));
    }

    @PostMapping("/admins/sign-up")
    @Transactional
    public ResponseEntity<Void> adminSignUp(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            @RequestParam(name = "first_name", required = false) String firstName,
            @RequestParam(name = "last_name", required = false, defaultValue = "") String lastName,
            @RequestParam(name = "company_name", required = false, defaultValue = "")
                    String companyName,
            @RequestParam(name = "is_telemetry_enabled", required = false, defaultValue = "true")
                    boolean isTelemetryEnabled,
            HttpServletRequest request,
            HttpServletResponse response) {
        String adminUrl = adminBaseUrl + adminBasePath;
        Optional<InstanceEntity> instanceOpt = instanceRepository.findFirstByOrderByCreatedAtDesc();
        if (instanceOpt.isEmpty()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.INSTANCE_NOT_CONFIGURED.toErrorMap()));
        }
        InstanceEntity instance = instanceOpt.get();
        if (instance.isSetupDone() || instanceAdminRepository.count() > 0) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.ADMIN_ALREADY_EXIST.toErrorMap()));
        }
        if (email == null
                || email.isBlank()
                || password == null
                || password.isBlank()
                || firstName == null
                || firstName.isBlank()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl,
                            "",
                            AuthErrorCode.REQUIRED_ADMIN_EMAIL_PASSWORD_FIRST_NAME.toErrorMap()));
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.INVALID_ADMIN_EMAIL.toErrorMap()));
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.ADMIN_USER_ALREADY_EXIST.toErrorMap()));
        }
        if (!passwordStrengthValidator.isStrong(password)) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.PASSWORD_TOO_WEAK.toErrorMap()));
        }

        UserEntity user = new UserEntity();
        user.setEmail(normalizedEmail);
        user.setUsername(UUID.randomUUID().toString().replace("-", ""));
        user.setFirstName(firstName.trim());
        user.setLastName(lastName != null ? lastName.trim() : "");
        user.setDisplayName(firstName.trim());
        user.setPassword(passwordEncoder.encode(password));
        user.setActive(true);
        user.setEmailValid(true);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        user.setLastLogin(now);
        user.setLastLoginTime(now);
        user.setLastActive(now);
        user.setLastLoginIp(PlaneSessionService.extractClientIp(request));
        user = userRepository.save(user);

        ProfileEntity profile = new ProfileEntity();
        profile.setUserId(user.getId());
        profile.setCompanyName(companyName != null ? companyName.trim() : "");
        profileRepository.save(profile);

        InstanceAdminEntity admin = new InstanceAdminEntity();
        admin.setInstanceId(instance.getId());
        admin.setUserId(user.getId());
        admin.setRole(20);
        admin.setVerified(true);
        instanceAdminRepository.save(admin);

        if (companyName != null && !companyName.isBlank()) {
            instance.setInstanceName(companyName.trim());
        }
        instance.setTelemetryEnabled(isTelemetryEnabled);
        instance.setSetupDone(true);
        instance.setSignupScreenVisited(true);
        instanceRepository.save(instance);

        sessionService.createSession(user, request, response, true);
        return redirect(RedirectUrlBuilder.build(adminUrl, "/general/", Map.of()));
    }

    @PostMapping("/admins/sign-in")
    @Transactional
    public ResponseEntity<Void> adminSignIn(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            HttpServletRequest request,
            HttpServletResponse response) {
        String adminUrl = adminBaseUrl + adminBasePath;
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.REQUIRED_ADMIN_EMAIL_PASSWORD.toErrorMap()));
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<UserEntity> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty() || !instanceAdminRepository.existsByUserId(userOpt.get().getId())) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.ADMIN_USER_DOES_NOT_EXIST.toErrorMap()));
        }
        UserEntity user = userOpt.get();
        if (!user.isActive()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.ADMIN_USER_DEACTIVATED.toErrorMap()));
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            return redirect(
                    RedirectUrlBuilder.build(
                            adminUrl, "", AuthErrorCode.ADMIN_AUTHENTICATION_FAILED.toErrorMap()));
        }
        sessionService.createSession(user, request, response, true);
        return redirect(RedirectUrlBuilder.build(adminUrl, "/general/", Map.of()));
    }

    @PostMapping("/admins/sign-out")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<Void> adminSignOut(
            HttpServletRequest request, HttpServletResponse response) {
        sessionService.destroySession(request, response, true);
        return redirect(RedirectUrlBuilder.build(adminBaseUrl + adminBasePath, "", Map.of()));
    }

    @GetMapping("/admins")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> listAdmins() {
        InstanceEntity instance =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .orElseThrow(
                                () -> PlaneApiException.forbidden("Instance is not registered yet"));
        List<InstanceAdminEntity> admins =
                instanceAdminRepository.findAllByInstanceIdOrderByCreatedAtDesc(instance.getId());
        List<Map<String, Object>> result =
                admins.stream()
                        .map(
                                a -> {
                                    UserEntity u =
                                            a.getUserId() != null
                                                    ? userRepository
                                                            .findById(a.getUserId())
                                                            .orElse(null)
                                                    : null;
                                    return mapper.toInstanceAdmin(a, u);
                                })
                        .toList();
        return ResponseEntity.ok(result);
    }

    @PostMapping("/admins")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<Map<String, Object>> addAdmin(@RequestBody Map<String, Object> body) {
        String email = body.get("email") != null ? String.valueOf(body.get("email")).trim() : "";
        if (email.isBlank()) {
            throw PlaneApiException.badRequest("Email is required");
        }
        int role = body.get("role") != null ? Integer.parseInt(String.valueOf(body.get("role"))) : 20;
        InstanceEntity instance =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .orElseThrow(
                                () -> PlaneApiException.forbidden("Instance is not registered yet"));
        UserEntity user =
                userRepository
                        .findByEmailIgnoreCase(email)
                        .orElseThrow(() -> PlaneApiException.notFound("User not found"));
        InstanceAdminEntity admin = new InstanceAdminEntity();
        admin.setInstanceId(instance.getId());
        admin.setUserId(user.getId());
        admin.setRole(role);
        admin = instanceAdminRepository.save(admin);
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toInstanceAdmin(admin, user));
    }

    @DeleteMapping("/admins/{pk}")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<Void> deleteAdmin(@PathVariable UUID pk) {
        InstanceEntity instance =
                instanceRepository
                        .findFirstByOrderByCreatedAtDesc()
                        .orElseThrow(() -> PlaneApiException.notFound("Instance not found"));
        instanceAdminRepository
                .findByIdAndInstanceId(pk, instance.getId())
                .ifPresent(instanceAdminRepository::delete);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/configurations")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> listConfigurations() {
        List<Map<String, Object>> list =
                configurationRepository.findAll().stream()
                        .map(mapper::toInstanceConfiguration)
                        .toList();
        return ResponseEntity.ok(list);
    }

    @PatchMapping("/configurations")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<List<Map<String, Object>>> updateConfigurations(
            @RequestBody Map<String, Object> body) {
        for (Map.Entry<String, Object> entry : body.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue() != null ? String.valueOf(entry.getValue()) : null;
            InstanceConfigurationEntity cfg =
                    configurationRepository
                            .findByKey(key)
                            .orElseGet(
                                    () -> {
                                        InstanceConfigurationEntity c =
                                                new InstanceConfigurationEntity();
                                        c.setKey(key);
                                        c.setCategory("GENERAL");
                                        return c;
                                    });
            cfg.setValue(value);
            configurationRepository.save(cfg);
        }
        return listConfigurations();
    }

    @PostMapping("/configurations/disable-email-feature")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    @Transactional
    public ResponseEntity<Map<String, String>> disableEmailFeature() {
        for (String key : List.of("EMAIL_HOST", "EMAIL_HOST_USER", "EMAIL_HOST_PASSWORD")) {
            configurationRepository
                    .findByKey(key)
                    .ifPresent(
                            cfg -> {
                                cfg.setValue("");
                                configurationRepository.save(cfg);
                            });
        }
        return ResponseEntity.ok(Map.of("message", "Email configuration disabled"));
    }

    @GetMapping("/workspace-slug-check")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    public ResponseEntity<Map<String, Boolean>> checkWorkspaceSlug(@RequestParam String slug) {
        Long count =
                dsl.fetchOne(
                                "SELECT count(*) FROM public.workspaces WHERE slug = ? AND deleted_at IS NULL",
                                slug.trim().toLowerCase(Locale.ROOT))
                        .into(Long.class);
        return ResponseEntity.ok(Map.of("status", count == null || count == 0));
    }

    @GetMapping("/workspaces")
    @PreAuthorize("hasRole('INSTANCE_ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> listInstanceWorkspaces() {
        List<Record> rows =
                dsl.fetch(
                        "SELECT id, name, slug, organization_size, created_at, updated_at, owner_id "
                                + "FROM public.workspaces WHERE deleted_at IS NULL ORDER BY created_at DESC");
        List<Map<String, Object>> result =
                rows.stream()
                        .map(
                                r -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", r.get("id"));
                                    m.put("name", r.get("name"));
                                    m.put("slug", r.get("slug"));
                                    m.put("organization_size", r.get("organization_size"));
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    m.put("owner", r.get("owner_id"));
                                    return m;
                                })
                        .toList();
        return ResponseEntity.ok(result);
    }

    private static ResponseEntity<Void> redirect(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, url).build();
    }
}
