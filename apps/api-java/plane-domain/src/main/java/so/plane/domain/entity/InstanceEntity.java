/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.SQLRestriction;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "instances")
@SQLRestriction("deleted_at IS NULL")
public class InstanceEntity extends BaseAuditEntity {

    @Column(name = "instance_name", nullable = false, length = 255)
    private String instanceName = "Plane";

    @Column(name = "whitelist_emails", columnDefinition = "text")
    private String whitelistEmails;

    @Column(name = "instance_id", nullable = false, unique = true, length = 255)
    private String instanceId;

    @Column(name = "current_version", nullable = false, length = 255)
    private String currentVersion = "1.5.1";

    @Column(name = "latest_version", length = 255)
    private String latestVersion;

    @Column(name = "edition", nullable = false, length = 255)
    private String edition = "PLANE_COMMUNITY";

    @Column(name = "domain", nullable = false, columnDefinition = "text")
    private String domain = "";

    @Column(name = "last_checked_at", nullable = false)
    private OffsetDateTime lastCheckedAt;

    @Column(name = "namespace", length = 255)
    private String namespace;

    @Column(name = "is_telemetry_enabled", nullable = false)
    private boolean isTelemetryEnabled = true;

    @Column(name = "is_support_required", nullable = false)
    private boolean isSupportRequired = true;

    @Column(name = "is_setup_done", nullable = false)
    private boolean isSetupDone = false;

    @Column(name = "is_signup_screen_visited", nullable = false)
    private boolean isSignupScreenVisited = false;

    @Column(name = "is_verified", nullable = false)
    private boolean isVerified = false;

    @Column(name = "is_test", nullable = false)
    private boolean isTest = false;

    @Column(name = "is_current_version_deprecated", nullable = false)
    private boolean isCurrentVersionDeprecated = false;

    public String getInstanceName() {
        return instanceName;
    }

    public void setInstanceName(String instanceName) {
        this.instanceName = instanceName;
    }

    public String getWhitelistEmails() {
        return whitelistEmails;
    }

    public void setWhitelistEmails(String whitelistEmails) {
        this.whitelistEmails = whitelistEmails;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public String getCurrentVersion() {
        return currentVersion;
    }

    public void setCurrentVersion(String currentVersion) {
        this.currentVersion = currentVersion;
    }

    public String getLatestVersion() {
        return latestVersion;
    }

    public void setLatestVersion(String latestVersion) {
        this.latestVersion = latestVersion;
    }

    public String getEdition() {
        return edition;
    }

    public void setEdition(String edition) {
        this.edition = edition;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public OffsetDateTime getLastCheckedAt() {
        return lastCheckedAt;
    }

    public void setLastCheckedAt(OffsetDateTime lastCheckedAt) {
        this.lastCheckedAt = lastCheckedAt;
    }

    public String getNamespace() {
        return namespace;
    }

    public void setNamespace(String namespace) {
        this.namespace = namespace;
    }

    public boolean isTelemetryEnabled() {
        return isTelemetryEnabled;
    }

    public void setTelemetryEnabled(boolean telemetryEnabled) {
        isTelemetryEnabled = telemetryEnabled;
    }

    public boolean isSupportRequired() {
        return isSupportRequired;
    }

    public void setSupportRequired(boolean supportRequired) {
        isSupportRequired = supportRequired;
    }

    public boolean isSetupDone() {
        return isSetupDone;
    }

    public void setSetupDone(boolean setupDone) {
        isSetupDone = setupDone;
    }

    public boolean isSignupScreenVisited() {
        return isSignupScreenVisited;
    }

    public void setSignupScreenVisited(boolean signupScreenVisited) {
        isSignupScreenVisited = signupScreenVisited;
    }

    public boolean isVerified() {
        return isVerified;
    }

    public void setVerified(boolean verified) {
        isVerified = verified;
    }

    public boolean isTest() {
        return isTest;
    }

    public void setTest(boolean test) {
        isTest = test;
    }

    public boolean isCurrentVersionDeprecated() {
        return isCurrentVersionDeprecated;
    }

    public void setCurrentVersionDeprecated(boolean currentVersionDeprecated) {
        isCurrentVersionDeprecated = currentVersionDeprecated;
    }
}
