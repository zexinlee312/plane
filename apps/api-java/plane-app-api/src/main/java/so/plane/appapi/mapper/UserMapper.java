/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.mapper;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import so.plane.domain.entity.AccountEntity;
import so.plane.domain.entity.InstanceAdminEntity;
import so.plane.domain.entity.InstanceConfigurationEntity;
import so.plane.domain.entity.InstanceEntity;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.UserEntity;

/**
 * Produces exact snake_case JSON representations matching Plane's DRF serializers so all three
 * frontend apps (`web`, `admin`, `space`) and `apps/live` work without modification.
 */
@Component
public class UserMapper {

    public Map<String, Object> toUserMe(UserEntity user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("avatar", user.getAvatar());
        map.put("cover_image", user.getCoverImage());
        map.put("avatar_url", blankToNull(user.getAvatar()));
        map.put("cover_image_url", blankToNull(user.getCoverImage()));
        map.put("date_joined", user.getDateJoined());
        map.put("display_name", user.getDisplayName());
        map.put("email", user.getEmail());
        map.put("first_name", user.getFirstName());
        map.put("last_name", user.getLastName());
        map.put("is_active", user.isActive());
        map.put("is_bot", user.isBot());
        map.put("is_email_verified", user.isEmailVerified());
        map.put("user_timezone", user.getUserTimezone());
        map.put("username", user.getUsername());
        map.put("is_password_autoset", user.isPasswordAutoset());
        map.put("last_login_medium", user.getLastLoginMedium());
        map.put("last_login_time", user.getLastLoginTime());
        return map;
    }

    public Map<String, Object> toUserLite(UserEntity user) {
        if (user == null) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("first_name", user.getFirstName());
        map.put("last_name", user.getLastName());
        map.put("email", user.getEmail());
        map.put("avatar", user.getAvatar());
        map.put("avatar_url", blankToNull(user.getAvatar()));
        map.put("is_bot", user.isBot());
        map.put("display_name", user.getDisplayName());
        return map;
    }

    public Map<String, Object> toProfile(ProfileEntity profile) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", profile.getId());
        map.put("created_at", profile.getCreatedAt());
        map.put("updated_at", profile.getUpdatedAt());
        map.put("theme", profile.getTheme());
        map.put("is_tour_completed", profile.isTourCompleted());
        map.put("onboarding_step", profile.getOnboardingStep());
        map.put("use_case", profile.getUseCase());
        map.put("role", profile.getRole());
        map.put("is_onboarded", profile.isOnboarded());
        map.put("last_workspace_id", profile.getLastWorkspaceId());
        map.put("billing_address_country", profile.getBillingAddressCountry());
        map.put("billing_address", profile.getBillingAddress());
        map.put("has_billing_address", profile.isHasBillingAddress());
        map.put("company_name", profile.getCompanyName());
        map.put("user", profile.getUserId());
        map.put("is_mobile_onboarded", profile.isMobileOnboarded());
        map.put("mobile_onboarding_step", profile.getMobileOnboardingStep());
        map.put("mobile_timezone_auto_set", profile.isMobileTimezoneAutoSet());
        map.put("language", profile.getLanguage());
        map.put("is_smooth_cursor_enabled", profile.isSmoothCursorEnabled());
        map.put("start_of_the_week", profile.getStartOfTheWeek());
        map.put("is_app_rail_docked", profile.isAppRailDocked());
        map.put("background_color", profile.getBackgroundColor());
        map.put("goals", profile.getGoals());
        map.put("has_marketing_email_consent", profile.isHasMarketingEmailConsent());
        map.put("is_navigation_tour_completed", profile.isNavigationTourCompleted());
        map.put("is_subscribed_to_changelog", profile.isSubscribedToChangelog());
        map.put("notification_view_mode", profile.getNotificationViewMode());
        map.put("product_tour", profile.getProductTour());
        return map;
    }

    public Map<String, Object> toAccount(AccountEntity account) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", account.getId());
        map.put("created_at", account.getCreatedAt());
        map.put("updated_at", account.getUpdatedAt());
        map.put("provider_account_id", account.getProviderAccountId());
        map.put("provider", account.getProvider());
        map.put("last_connected_at", account.getLastConnectedAt());
        map.put("metadata", account.getMetadata());
        map.put("user", account.getUserId());
        return map;
    }

    public Map<String, Object> toInstance(InstanceEntity instance, boolean workspacesExist) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", instance.getId());
        map.put("created_at", instance.getCreatedAt());
        map.put("updated_at", instance.getUpdatedAt());
        map.put("deleted_at", instance.getDeletedAt());
        map.put("instance_name", instance.getInstanceName());
        map.put("whitelist_emails", instance.getWhitelistEmails());
        map.put("instance_id", instance.getInstanceId());
        map.put("current_version", instance.getCurrentVersion());
        map.put("latest_version", instance.getLatestVersion());
        map.put("edition", instance.getEdition());
        map.put("domain", instance.getDomain());
        map.put("last_checked_at", instance.getLastCheckedAt());
        map.put("namespace", instance.getNamespace());
        map.put("is_telemetry_enabled", instance.isTelemetryEnabled());
        map.put("is_support_required", instance.isSupportRequired());
        map.put("is_setup_done", instance.isSetupDone());
        map.put("is_signup_screen_visited", instance.isSignupScreenVisited());
        map.put("is_verified", instance.isVerified());
        map.put("is_test", instance.isTest());
        map.put("is_current_version_deprecated", instance.isCurrentVersionDeprecated());
        map.put("created_by", instance.getCreatedById());
        map.put("updated_by", instance.getUpdatedById());
        map.put("workspaces_exist", workspacesExist);
        return map;
    }

    public Map<String, Object> toInstanceAdmin(InstanceAdminEntity admin, UserEntity user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", admin.getId());
        map.put("created_at", admin.getCreatedAt());
        map.put("updated_at", admin.getUpdatedAt());
        map.put("role", admin.getRole());
        map.put("is_verified", admin.isVerified());
        map.put("instance", admin.getInstanceId());
        map.put("user", admin.getUserId());
        map.put("user_detail", toUserLite(user));
        return map;
    }

    public Map<String, Object> toInstanceConfiguration(InstanceConfigurationEntity cfg) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", cfg.getId());
        map.put("created_at", cfg.getCreatedAt());
        map.put("updated_at", cfg.getUpdatedAt());
        map.put("key", cfg.getKey());
        map.put("value", cfg.isEncrypted() ? null : cfg.getValue());
        map.put("category", cfg.getCategory());
        map.put("is_encrypted", cfg.isEncrypted());
        return map;
    }

    private static String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val;
    }
}
