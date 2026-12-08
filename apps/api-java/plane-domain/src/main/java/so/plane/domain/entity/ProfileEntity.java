/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "profiles")
public class ProfileEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "theme", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> theme = new LinkedHashMap<>();

    @Column(name = "is_tour_completed", nullable = false)
    private boolean isTourCompleted = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "onboarding_step", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> onboardingStep = defaultOnboarding();

    @Column(name = "use_case", columnDefinition = "text")
    private String useCase;

    @Column(name = "role", length = 300)
    private String role;

    @Column(name = "is_onboarded", nullable = false)
    private boolean isOnboarded = false;

    @Column(name = "last_workspace_id")
    private UUID lastWorkspaceId;

    @Column(name = "billing_address_country", nullable = false, length = 255)
    private String billingAddressCountry = "INDIA";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "billing_address", columnDefinition = "jsonb")
    private Map<String, Object> billingAddress;

    @Column(name = "has_billing_address", nullable = false)
    private boolean hasBillingAddress = false;

    @Column(name = "company_name", nullable = false, length = 255)
    private String companyName = "";

    @Column(name = "is_mobile_onboarded", nullable = false)
    private boolean isMobileOnboarded = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mobile_onboarding_step", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> mobileOnboardingStep = defaultMobileOnboarding();

    @Column(name = "mobile_timezone_auto_set", nullable = false)
    private boolean mobileTimezoneAutoSet = false;

    @Column(name = "language", nullable = false, length = 255)
    private String language = "en";

    @Column(name = "is_smooth_cursor_enabled", nullable = false)
    private boolean isSmoothCursorEnabled = false;

    @Column(name = "start_of_the_week", nullable = false)
    private short startOfTheWeek = 0;

    @Column(name = "is_app_rail_docked", nullable = false)
    private boolean isAppRailDocked = true;

    @Column(name = "background_color", nullable = false, length = 255)
    private String backgroundColor = "#3f76ff";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "goals", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> goals = new LinkedHashMap<>();

    @Column(name = "has_marketing_email_consent", nullable = false)
    private boolean hasMarketingEmailConsent = false;

    @Column(name = "is_navigation_tour_completed", nullable = false)
    private boolean isNavigationTourCompleted = false;

    @Column(name = "is_subscribed_to_changelog", nullable = false)
    private boolean isSubscribedToChangelog = true;

    @Column(name = "notification_view_mode", nullable = false, length = 255)
    private String notificationViewMode = "full";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "product_tour", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> productTour = defaultProductTour();

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public static Map<String, Object> defaultOnboarding() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("profile_complete", false);
        m.put("workspace_create", false);
        m.put("workspace_invite", false);
        m.put("workspace_join", false);
        return m;
    }

    public static Map<String, Object> defaultMobileOnboarding() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("profile_complete", false);
        m.put("workspace_create", false);
        m.put("workspace_join", false);
        return m;
    }

    public static Map<String, Object> defaultProductTour() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("work_items", false);
        m.put("cycles", false);
        m.put("modules", false);
        m.put("intake", false);
        m.put("pages", false);
        return m;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public Map<String, Object> getTheme() { return theme; }
    public void setTheme(Map<String, Object> theme) { this.theme = theme; }
    public boolean isTourCompleted() { return isTourCompleted; }
    public void setTourCompleted(boolean tourCompleted) { isTourCompleted = tourCompleted; }
    public Map<String, Object> getOnboardingStep() { return onboardingStep; }
    public void setOnboardingStep(Map<String, Object> onboardingStep) { this.onboardingStep = onboardingStep; }
    public String getUseCase() { return useCase; }
    public void setUseCase(String useCase) { this.useCase = useCase; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public boolean isOnboarded() { return isOnboarded; }
    public void setOnboarded(boolean onboarded) { isOnboarded = onboarded; }
    public UUID getLastWorkspaceId() { return lastWorkspaceId; }
    public void setLastWorkspaceId(UUID lastWorkspaceId) { this.lastWorkspaceId = lastWorkspaceId; }
    public String getBillingAddressCountry() { return billingAddressCountry; }
    public void setBillingAddressCountry(String billingAddressCountry) { this.billingAddressCountry = billingAddressCountry; }
    public Map<String, Object> getBillingAddress() { return billingAddress; }
    public void setBillingAddress(Map<String, Object> billingAddress) { this.billingAddress = billingAddress; }
    public boolean isHasBillingAddress() { return hasBillingAddress; }
    public void setHasBillingAddress(boolean hasBillingAddress) { this.hasBillingAddress = hasBillingAddress; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public boolean isMobileOnboarded() { return isMobileOnboarded; }
    public void setMobileOnboarded(boolean mobileOnboarded) { isMobileOnboarded = mobileOnboarded; }
    public Map<String, Object> getMobileOnboardingStep() { return mobileOnboardingStep; }
    public void setMobileOnboardingStep(Map<String, Object> mobileOnboardingStep) { this.mobileOnboardingStep = mobileOnboardingStep; }
    public boolean isMobileTimezoneAutoSet() { return mobileTimezoneAutoSet; }
    public void setMobileTimezoneAutoSet(boolean mobileTimezoneAutoSet) { this.mobileTimezoneAutoSet = mobileTimezoneAutoSet; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public boolean isSmoothCursorEnabled() { return isSmoothCursorEnabled; }
    public void setSmoothCursorEnabled(boolean smoothCursorEnabled) { isSmoothCursorEnabled = smoothCursorEnabled; }
    public short getStartOfTheWeek() { return startOfTheWeek; }
    public void setStartOfTheWeek(short startOfTheWeek) { this.startOfTheWeek = startOfTheWeek; }
    public boolean isAppRailDocked() { return isAppRailDocked; }
    public void setAppRailDocked(boolean appRailDocked) { isAppRailDocked = appRailDocked; }
    public String getBackgroundColor() { return backgroundColor; }
    public void setBackgroundColor(String backgroundColor) { this.backgroundColor = backgroundColor; }
    public Map<String, Object> getGoals() { return goals; }
    public void setGoals(Map<String, Object> goals) { this.goals = goals; }
    public boolean isHasMarketingEmailConsent() { return hasMarketingEmailConsent; }
    public void setHasMarketingEmailConsent(boolean hasMarketingEmailConsent) { this.hasMarketingEmailConsent = hasMarketingEmailConsent; }
    public boolean isNavigationTourCompleted() { return isNavigationTourCompleted; }
    public void setNavigationTourCompleted(boolean navigationTourCompleted) { isNavigationTourCompleted = navigationTourCompleted; }
    public boolean isSubscribedToChangelog() { return isSubscribedToChangelog; }
    public void setSubscribedToChangelog(boolean subscribedToChangelog) { isSubscribedToChangelog = subscribedToChangelog; }
    public String getNotificationViewMode() { return notificationViewMode; }
    public void setNotificationViewMode(String notificationViewMode) { this.notificationViewMode = notificationViewMode; }
    public Map<String, Object> getProductTour() { return productTour; }
    public void setProductTour(Map<String, Object> productTour) { this.productTour = productTour; }
}
