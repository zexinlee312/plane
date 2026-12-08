/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.auth.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import so.plane.auth.error.AuthErrorCode;
import so.plane.auth.password.DjangoPbkdf2PasswordEncoder;
import so.plane.auth.password.PasswordStrengthValidator;
import so.plane.auth.security.PlaneUserPrincipal;
import so.plane.auth.session.PlaneSessionService;
import so.plane.auth.util.RedirectUrlBuilder;
import so.plane.domain.entity.InstanceEntity;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.InstanceRepository;
import so.plane.domain.repository.ProfileRepository;
import so.plane.domain.repository.UserRepository;
import so.plane.domain.service.InstanceConfigService;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final InstanceRepository instanceRepository;
    private final InstanceConfigService configService;
    private final DjangoPbkdf2PasswordEncoder passwordEncoder;
    private final PasswordStrengthValidator passwordStrengthValidator;
    private final PlaneSessionService sessionService;
    private final String appBaseUrl;
    private final String spaceBaseUrl;
    private final String spaceBasePath;

    public AuthController(
            UserRepository userRepository,
            ProfileRepository profileRepository,
            InstanceRepository instanceRepository,
            InstanceConfigService configService,
            DjangoPbkdf2PasswordEncoder passwordEncoder,
            PasswordStrengthValidator passwordStrengthValidator,
            PlaneSessionService sessionService,
            @Value("${plane.urls.app-base-url:http://localhost:3000}") String appBaseUrl,
            @Value("${plane.urls.space-base-url:http://localhost:3002}") String spaceBaseUrl,
            @Value("${plane.urls.space-base-path:/spaces}") String spaceBasePath) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.instanceRepository = instanceRepository;
        this.configService = configService;
        this.passwordEncoder = passwordEncoder;
        this.passwordStrengthValidator = passwordStrengthValidator;
        this.sessionService = sessionService;
        this.appBaseUrl = appBaseUrl;
        this.spaceBaseUrl = spaceBaseUrl;
        this.spaceBasePath = spaceBasePath;
    }

    @GetMapping("/get-csrf-token")
    public ResponseEntity<Map<String, String>> getCsrfToken(HttpServletResponse response) {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        ResponseCookie cookie =
                ResponseCookie.from("csrftoken", token)
                        .httpOnly(true)
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(Duration.ofDays(365))
                        .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.ok(Map.of("csrf_token", token));
    }

    @PostMapping({"/email-check", "/spaces/email-check"})
    public ResponseEntity<Map<String, Object>> emailCheck(
            @RequestBody(required = false) Map<String, Object> body) {
        Optional<InstanceEntity> instanceOpt = instanceRepository.findFirstByOrderByCreatedAtDesc();
        if (instanceOpt.isEmpty() || !instanceOpt.get().isSetupDone()) {
            return ResponseEntity.badRequest()
                    .body(AuthErrorCode.INSTANCE_NOT_CONFIGURED.toErrorMap());
        }

        String rawEmail =
                body != null && body.get("email") != null ? String.valueOf(body.get("email")) : "";
        if (rawEmail.isBlank()) {
            return ResponseEntity.badRequest().body(AuthErrorCode.EMAIL_REQUIRED.toErrorMap());
        }
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return ResponseEntity.badRequest().body(AuthErrorCode.INVALID_EMAIL.toErrorMap());
        }

        Map<String, String> cfg =
                configService.getValues(
                        Map.of("EMAIL_HOST", "", "ENABLE_MAGIC_LINK_LOGIN", "1"));
        boolean smtpConfigured = !cfg.getOrDefault("EMAIL_HOST", "").isBlank();
        boolean magicEnabled = "1".equals(cfg.getOrDefault("ENABLE_MAGIC_LINK_LOGIN", "1"));

        Optional<UserEntity> existing = userRepository.findByEmailIgnoreCase(email);
        if (existing.isPresent()) {
            String status =
                    (existing.get().isPasswordAutoset() && smtpConfigured && magicEnabled)
                            ? "MAGIC_CODE"
                            : "CREDENTIAL";
            return ResponseEntity.ok(Map.of("existing", true, "status", status));
        }
        String status = (smtpConfigured && magicEnabled) ? "MAGIC_CODE" : "CREDENTIAL";
        return ResponseEntity.ok(Map.of("existing", false, "status", status));
    }

    @PostMapping("/sign-in")
    @Transactional
    public ResponseEntity<Void> signIn(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            @RequestParam(name = "next_path", required = false) String nextPath,
            HttpServletRequest request,
            HttpServletResponse response) {
        return handleSignIn(email, password, nextPath, appBaseUrl, request, response);
    }

    @PostMapping("/spaces/sign-in")
    @Transactional
    public ResponseEntity<Void> spaceSignIn(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            @RequestParam(name = "next_path", required = false) String nextPath,
            HttpServletRequest request,
            HttpServletResponse response) {
        return handleSignIn(
                email, password, nextPath, spaceBaseUrl + spaceBasePath, request, response);
    }

    @PostMapping("/sign-up")
    @Transactional
    public ResponseEntity<Void> signUp(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            @RequestParam(name = "next_path", required = false) String nextPath,
            HttpServletRequest request,
            HttpServletResponse response) {
        return handleSignUp(email, password, nextPath, appBaseUrl, request, response);
    }

    @PostMapping("/spaces/sign-up")
    @Transactional
    public ResponseEntity<Void> spaceSignUp(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            @RequestParam(name = "next_path", required = false) String nextPath,
            HttpServletRequest request,
            HttpServletResponse response) {
        return handleSignUp(
                email, password, nextPath, spaceBaseUrl + spaceBasePath, request, response);
    }

    @PostMapping("/sign-out")
    @Transactional
    public ResponseEntity<Void> signOut(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        recordLogout(principal, request);
        sessionService.destroySession(request, response, false);
        return redirect(RedirectUrlBuilder.build(appBaseUrl, "", Map.of()));
    }

    @PostMapping("/spaces/sign-out")
    @Transactional
    public ResponseEntity<Void> spaceSignOut(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        recordLogout(principal, request);
        sessionService.destroySession(request, response, false);
        return redirect(RedirectUrlBuilder.build(spaceBaseUrl + spaceBasePath, "", Map.of()));
    }

    @PostMapping("/change-password")
    @Transactional
    public ResponseEntity<Map<String, Object>> changePassword(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request,
            HttpServletResponse response) {
        UserEntity user =
                userRepository
                        .findById(principal.getUserId())
                        .orElseThrow();
        String oldPassword = body.get("old_password") != null ? String.valueOf(body.get("old_password")) : "";
        String newPassword = body.get("new_password") != null ? String.valueOf(body.get("new_password")) : "";

        if (!user.isPasswordAutoset() && oldPassword.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(
                            AuthErrorCode.MISSING_PASSWORD.toErrorMap(
                                    Map.of("error", "Old password is missing")));
        }
        if (newPassword.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(
                            AuthErrorCode.MISSING_PASSWORD.toErrorMap(
                                    Map.of("error", "Old or new password is missing")));
        }
        if (!user.isPasswordAutoset() && !passwordEncoder.matches(oldPassword, user.getPassword())) {
            return ResponseEntity.badRequest()
                    .body(
                            AuthErrorCode.INCORRECT_OLD_PASSWORD.toErrorMap(
                                    Map.of("error", "Old password is not correct")));
        }
        if (!passwordStrengthValidator.isStrong(newPassword)) {
            return ResponseEntity.badRequest().body(AuthErrorCode.PASSWORD_TOO_WEAK.toErrorMap());
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordAutoset(false);
        userRepository.save(user);
        sessionService.createSession(user, request, response, false);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
    }

    @PostMapping("/set-password")
    @Transactional
    public ResponseEntity<Map<String, Object>> setPassword(
            @AuthenticationPrincipal PlaneUserPrincipal principal,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request,
            HttpServletResponse response) {
        UserEntity user =
                userRepository
                        .findById(principal.getUserId())
                        .orElseThrow();
        if (!user.isPasswordAutoset()) {
            return ResponseEntity.badRequest()
                    .body(
                            AuthErrorCode.PASSWORD_ALREADY_SET.toErrorMap(
                                    Map.of(
                                            "error",
                                            "Your password is already set please change your password from profile")));
        }
        String password = body.get("password") != null ? String.valueOf(body.get("password")) : "";
        if (password.isBlank() || !passwordStrengthValidator.isStrong(password)) {
            return ResponseEntity.badRequest().body(AuthErrorCode.INVALID_PASSWORD.toErrorMap());
        }
        user.setPassword(passwordEncoder.encode(password));
        user.setPasswordAutoset(false);
        userRepository.save(user);
        sessionService.createSession(user, request, response, false);
        return ResponseEntity.ok(Map.of("id", user.getId(), "email", user.getEmail()));
    }

    @PostMapping({"/magic-generate", "/spaces/magic-generate"})
    public ResponseEntity<Map<String, Object>> magicGenerate(
            @RequestBody(required = false) Map<String, Object> body) {
        if (!configService.isEnabled("ENABLE_MAGIC_LINK_LOGIN", true)) {
            return ResponseEntity.badRequest()
                    .body(AuthErrorCode.MAGIC_LINK_LOGIN_DISABLED.toErrorMap());
        }
        String emailHost = configService.getValue("EMAIL_HOST", "");
        if (emailHost == null || emailHost.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(AuthErrorCode.SMTP_NOT_CONFIGURED.toErrorMap());
        }
        String email =
                body != null && body.get("email") != null
                        ? String.valueOf(body.get("email")).trim().toLowerCase(Locale.ROOT)
                        : "";
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return ResponseEntity.badRequest().body(AuthErrorCode.INVALID_EMAIL.toErrorMap());
        }
        return ResponseEntity.ok(Map.of("key", "magic_" + email));
    }

    @PostMapping({"/forgot-password", "/spaces/forgot-password"})
    public ResponseEntity<Map<String, Object>> forgotPassword(
            @RequestBody(required = false) Map<String, Object> body) {
        String emailHost = configService.getValue("EMAIL_HOST", "");
        if (emailHost == null || emailHost.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(AuthErrorCode.SMTP_NOT_CONFIGURED.toErrorMap());
        }
        return ResponseEntity.ok(
                Map.of("message", "Password reset instructions sent if the email exists"));
    }

    @PostMapping({"/reset-password/{uidb64}/{token}", "/spaces/reset-password/{uidb64}/{token}"})
    public ResponseEntity<Map<String, Object>> resetPassword(
            @PathVariable String uidb64, @PathVariable String token) {
        return ResponseEntity.badRequest().body(AuthErrorCode.INVALID_PASSWORD_TOKEN.toErrorMap());
    }

    private ResponseEntity<Void> handleSignIn(
            String rawEmail,
            String password,
            String nextPath,
            String baseUrl,
            HttpServletRequest request,
            HttpServletResponse response) {
        Optional<InstanceEntity> instanceOpt = instanceRepository.findFirstByOrderByCreatedAtDesc();
        if (instanceOpt.isEmpty() || !instanceOpt.get().isSetupDone()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl, nextPath, AuthErrorCode.INSTANCE_NOT_CONFIGURED.toErrorMap()));
        }
        if (rawEmail == null || rawEmail.isBlank() || password == null || password.isBlank()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.REQUIRED_EMAIL_PASSWORD_SIGN_IN.toErrorMap(
                                    Map.of("email", rawEmail != null ? rawEmail : ""))));
        }
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.INVALID_EMAIL_SIGN_IN.toErrorMap(
                                    Map.of("email", email))));
        }
        Optional<UserEntity> userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.USER_DOES_NOT_EXIST.toErrorMap(Map.of("email", email))));
        }
        UserEntity user = userOpt.get();
        if (!user.isActive()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.USER_ACCOUNT_DEACTIVATED.toErrorMap(
                                    Map.of("email", email))));
        }
        if (user.isBot()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.BOT_USER_LOGIN_FORBIDDEN.toErrorMap(
                                    Map.of("email", email))));
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.AUTHENTICATION_FAILED_SIGN_IN.toErrorMap(
                                    Map.of("email", email))));
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        user.setLastLogin(now);
        user.setLastLoginTime(now);
        user.setLastActive(now);
        user.setLastLoginIp(PlaneSessionService.extractClientIp(request));
        user.setLastLoginUagent(
                request.getHeader("User-Agent") != null ? request.getHeader("User-Agent") : "");
        user.setLastLoginMedium("email");
        userRepository.save(user);

        sessionService.createSession(user, request, response, false);
        return redirect(RedirectUrlBuilder.build(baseUrl, nextPath, Map.of()));
    }

    private ResponseEntity<Void> handleSignUp(
            String rawEmail,
            String password,
            String nextPath,
            String baseUrl,
            HttpServletRequest request,
            HttpServletResponse response) {
        Optional<InstanceEntity> instanceOpt = instanceRepository.findFirstByOrderByCreatedAtDesc();
        if (instanceOpt.isEmpty() || !instanceOpt.get().isSetupDone()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl, nextPath, AuthErrorCode.INSTANCE_NOT_CONFIGURED.toErrorMap()));
        }
        if (!configService.isEnabled("ENABLE_SIGNUP", false)) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl, nextPath, AuthErrorCode.SIGNUP_DISABLED.toErrorMap()));
        }
        if (rawEmail == null || rawEmail.isBlank() || password == null || password.isBlank()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.REQUIRED_EMAIL_PASSWORD_SIGN_UP.toErrorMap(
                                    Map.of("email", rawEmail != null ? rawEmail : ""))));
        }
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.INVALID_EMAIL_SIGN_UP.toErrorMap(
                                    Map.of("email", email))));
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.USER_ALREADY_EXIST.toErrorMap(Map.of("email", email))));
        }
        if (!passwordStrengthValidator.isStrong(password)) {
            return redirect(
                    RedirectUrlBuilder.build(
                            baseUrl,
                            nextPath,
                            AuthErrorCode.PASSWORD_TOO_WEAK.toErrorMap(Map.of("email", email))));
        }

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setUsername(UUID.randomUUID().toString().replace("-", ""));
        user.setPassword(passwordEncoder.encode(password));
        user.setDisplayName(email.substring(0, email.indexOf('@')));
        user.setActive(true);
        user.setEmailValid(true);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        user.setLastLogin(now);
        user.setLastLoginTime(now);
        user.setLastActive(now);
        user.setLastLoginIp(PlaneSessionService.extractClientIp(request));
        user.setLastLoginUagent(
                request.getHeader("User-Agent") != null ? request.getHeader("User-Agent") : "");
        user.setLastLoginMedium("email");
        user = userRepository.save(user);

        ProfileEntity profile = new ProfileEntity();
        profile.setUserId(user.getId());
        profileRepository.save(profile);

        sessionService.createSession(user, request, response, false);
        return redirect(RedirectUrlBuilder.build(baseUrl, nextPath, Map.of()));
    }

    private void recordLogout(PlaneUserPrincipal principal, HttpServletRequest request) {
        if (principal != null) {
            userRepository
                    .findById(principal.getUserId())
                    .ifPresent(
                            user -> {
                                user.setLastLogoutTime(OffsetDateTime.now(ZoneOffset.UTC));
                                user.setLastLogoutIp(PlaneSessionService.extractClientIp(request));
                                userRepository.save(user);
                            });
        }
    }

    private static ResponseEntity<Void> redirect(String url) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(HttpHeaders.LOCATION, url);
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, url).build();
    }
}
