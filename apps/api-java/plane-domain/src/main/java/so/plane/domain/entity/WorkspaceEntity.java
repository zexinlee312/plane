/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "workspaces")
@SQLRestriction("deleted_at IS NULL")
public class WorkspaceEntity extends BaseAuditEntity {

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "logo", columnDefinition = "text")
    private String logo;

    @Column(name = "logo_asset_id")
    private UUID logoAssetId;

    @Column(name = "slug", nullable = false, length = 48)
    private String slug;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "organization_size", length = 20)
    private String organizationSize;

    @Column(name = "timezone", nullable = false, length = 255)
    private String timezone = "UTC";

    @Column(name = "background_color", nullable = false, length = 255)
    private String backgroundColor = "#3f76ff";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLogo() { return logo; }
    public void setLogo(String logo) { this.logo = logo; }
    public UUID getLogoAssetId() { return logoAssetId; }
    public void setLogoAssetId(UUID logoAssetId) { this.logoAssetId = logoAssetId; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public String getOrganizationSize() { return organizationSize; }
    public void setOrganizationSize(String organizationSize) { this.organizationSize = organizationSize; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getBackgroundColor() { return backgroundColor; }
    public void setBackgroundColor(String backgroundColor) { this.backgroundColor = backgroundColor; }
}
