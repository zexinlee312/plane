/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "stickies")
@SQLRestriction("deleted_at IS NULL")
public class StickyEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "name", columnDefinition = "text")
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> description = new LinkedHashMap<>();

    @Column(name = "description_html", nullable = false, columnDefinition = "text")
    private String descriptionHtml = "<p></p>";

    @Column(name = "description_stripped", columnDefinition = "text")
    private String descriptionStripped;

    @Column(name = "description_binary")
    private byte[] descriptionBinary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "color", length = 255)
    private String color;

    @Column(name = "background_color", length = 255)
    private String backgroundColor;

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Map<String, Object> getDescription() { return description; }
    public void setDescription(Map<String, Object> description) { this.description = description; }
    public String getDescriptionHtml() { return descriptionHtml; }
    public void setDescriptionHtml(String descriptionHtml) { this.descriptionHtml = descriptionHtml; }
    public String getDescriptionStripped() { return descriptionStripped; }
    public void setDescriptionStripped(String descriptionStripped) { this.descriptionStripped = descriptionStripped; }
    public byte[] getDescriptionBinary() { return descriptionBinary; }
    public void setDescriptionBinary(byte[] descriptionBinary) { this.descriptionBinary = descriptionBinary; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public String getBackgroundColor() { return backgroundColor; }
    public void setBackgroundColor(String backgroundColor) { this.backgroundColor = backgroundColor; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
}
