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
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "password", nullable = false, length = 128)
    private String password = "";

    @Column(name = "last_login")
    private OffsetDateTime lastLogin;

    @Column(name = "username", nullable = false, unique = true, length = 128)
    private String username;

    @Column(name = "mobile_number", length = 255)
    private String mobileNumber;

    @Column(name = "email", unique = true, length = 255)
    private String email;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName = "";

    @Column(name = "first_name", nullable = false, length = 255)
    private String firstName = "";

    @Column(name = "last_name", nullable = false, length = 255)
    private String lastName = "";

    @Column(name = "avatar", nullable = false, columnDefinition = "text")
    private String avatar = "";

    @Column(name = "avatar_asset_id")
    private UUID avatarAssetId;

    @Column(name = "cover_image", length = 800)
    private String coverImage;

    @Column(name = "cover_image_asset_id")
    private UUID coverImageAssetId;

    @Column(name = "date_joined", nullable = false)
    private OffsetDateTime dateJoined;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "last_location", nullable = false, length = 255)
    private String lastLocation = "";

    @Column(name = "created_location", nullable = false, length = 255)
    private String createdLocation = "";

    @Column(name = "is_superuser", nullable = false)
    private boolean isSuperuser = false;

    @Column(name = "is_managed", nullable = false)
    private boolean isManaged = false;

    @Column(name = "is_password_expired", nullable = false)
    private boolean isPasswordExpired = false;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(name = "is_staff", nullable = false)
    private boolean isStaff = false;

    @Column(name = "is_email_verified", nullable = false)
    private boolean isEmailVerified = false;

    @Column(name = "is_password_autoset", nullable = false)
    private boolean isPasswordAutoset = false;

    @Column(name = "is_password_reset_required", nullable = false)
    private boolean isPasswordResetRequired = false;

    @Column(name = "token", nullable = false, length = 64)
    private String token = "";

    @Column(name = "user_timezone", nullable = false, length = 255)
    private String userTimezone = "UTC";

    @Column(name = "last_active")
    private OffsetDateTime lastActive;

    @Column(name = "last_login_time")
    private OffsetDateTime lastLoginTime;

    @Column(name = "last_logout_time")
    private OffsetDateTime lastLogoutTime;

    @Column(name = "last_login_ip", nullable = false, length = 255)
    private String lastLoginIp = "";

    @Column(name = "last_logout_ip", nullable = false, length = 255)
    private String lastLogoutIp = "";

    @Column(name = "last_login_medium", nullable = false, length = 20)
    private String lastLoginMedium = "email";

    @Column(name = "last_login_uagent", nullable = false, columnDefinition = "text")
    private String lastLoginUagent = "";

    @Column(name = "token_updated_at")
    private OffsetDateTime tokenUpdatedAt;

    @Column(name = "is_bot", nullable = false)
    private boolean isBot = false;

    @Column(name = "bot_type", length = 30)
    private String botType;

    @Column(name = "is_email_valid", nullable = false)
    private boolean isEmailValid = false;

    @Column(name = "masked_at")
    private OffsetDateTime maskedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.dateJoined == null) {
            this.dateJoined = now;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.lastActive == null) {
            this.lastActive = now;
        }
        normalize();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
        normalize();
    }

    private void normalize() {
        if (this.email != null) {
            this.email = this.email.trim().toLowerCase(Locale.ROOT);
        }
        if (this.displayName == null || this.displayName.isBlank()) {
            if (this.email != null && this.email.contains("@")) {
                this.displayName = this.email.substring(0, this.email.indexOf('@'));
            } else {
                this.displayName = "user";
            }
        }
        if (this.isSuperuser) {
            this.isStaff = true;
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public OffsetDateTime getLastLogin() { return lastLogin; }
    public void setLastLogin(OffsetDateTime lastLogin) { this.lastLogin = lastLogin; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }
    public UUID getAvatarAssetId() { return avatarAssetId; }
    public void setAvatarAssetId(UUID avatarAssetId) { this.avatarAssetId = avatarAssetId; }
    public String getCoverImage() { return coverImage; }
    public void setCoverImage(String coverImage) { this.coverImage = coverImage; }
    public UUID getCoverImageAssetId() { return coverImageAssetId; }
    public void setCoverImageAssetId(UUID coverImageAssetId) { this.coverImageAssetId = coverImageAssetId; }
    public OffsetDateTime getDateJoined() { return dateJoined; }
    public void setDateJoined(OffsetDateTime dateJoined) { this.dateJoined = dateJoined; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public String getLastLocation() { return lastLocation; }
    public void setLastLocation(String lastLocation) { this.lastLocation = lastLocation; }
    public String getCreatedLocation() { return createdLocation; }
    public void setCreatedLocation(String createdLocation) { this.createdLocation = createdLocation; }
    public boolean isSuperuser() { return isSuperuser; }
    public void setSuperuser(boolean superuser) { isSuperuser = superuser; }
    public boolean isManaged() { return isManaged; }
    public void setManaged(boolean managed) { isManaged = managed; }
    public boolean isPasswordExpired() { return isPasswordExpired; }
    public void setPasswordExpired(boolean passwordExpired) { isPasswordExpired = passwordExpired; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public boolean isStaff() { return isStaff; }
    public void setStaff(boolean staff) { isStaff = staff; }
    public boolean isEmailVerified() { return isEmailVerified; }
    public void setEmailVerified(boolean emailVerified) { isEmailVerified = emailVerified; }
    public boolean isPasswordAutoset() { return isPasswordAutoset; }
    public void setPasswordAutoset(boolean passwordAutoset) { isPasswordAutoset = passwordAutoset; }
    public boolean isPasswordResetRequired() { return isPasswordResetRequired; }
    public void setPasswordResetRequired(boolean passwordResetRequired) { isPasswordResetRequired = passwordResetRequired; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getUserTimezone() { return userTimezone; }
    public void setUserTimezone(String userTimezone) { this.userTimezone = userTimezone; }
    public OffsetDateTime getLastActive() { return lastActive; }
    public void setLastActive(OffsetDateTime lastActive) { this.lastActive = lastActive; }
    public OffsetDateTime getLastLoginTime() { return lastLoginTime; }
    public void setLastLoginTime(OffsetDateTime lastLoginTime) { this.lastLoginTime = lastLoginTime; }
    public OffsetDateTime getLastLogoutTime() { return lastLogoutTime; }
    public void setLastLogoutTime(OffsetDateTime lastLogoutTime) { this.lastLogoutTime = lastLogoutTime; }
    public String getLastLoginIp() { return lastLoginIp; }
    public void setLastLoginIp(String lastLoginIp) { this.lastLoginIp = lastLoginIp; }
    public String getLastLogoutIp() { return lastLogoutIp; }
    public void setLastLogoutIp(String lastLogoutIp) { this.lastLogoutIp = lastLogoutIp; }
    public String getLastLoginMedium() { return lastLoginMedium; }
    public void setLastLoginMedium(String lastLoginMedium) { this.lastLoginMedium = lastLoginMedium; }
    public String getLastLoginUagent() { return lastLoginUagent; }
    public void setLastLoginUagent(String lastLoginUagent) { this.lastLoginUagent = lastLoginUagent; }
    public OffsetDateTime getTokenUpdatedAt() { return tokenUpdatedAt; }
    public void setTokenUpdatedAt(OffsetDateTime tokenUpdatedAt) { this.tokenUpdatedAt = tokenUpdatedAt; }
    public boolean isBot() { return isBot; }
    public void setBot(boolean bot) { isBot = bot; }
    public String getBotType() { return botType; }
    public void setBotType(String botType) { this.botType = botType; }
    public boolean isEmailValid() { return isEmailValid; }
    public void setEmailValid(boolean emailValid) { isEmailValid = emailValid; }
    public OffsetDateTime getMaskedAt() { return maskedAt; }
    public void setMaskedAt(OffsetDateTime maskedAt) { this.maskedAt = maskedAt; }
}
