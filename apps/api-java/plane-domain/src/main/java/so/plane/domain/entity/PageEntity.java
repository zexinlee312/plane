/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "pages")
@SQLRestriction("deleted_at IS NULL")
public class PageEntity extends BaseAuditEntity {

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "owned_by_id", nullable = false)
    private UUID ownedById;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "name", nullable = false, columnDefinition = "text")
    private String name = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> descriptionJson = new LinkedHashMap<>();

    @Column(name = "description_html", nullable = false, columnDefinition = "text")
    private String descriptionHtml = "<p></p>";

    @Column(name = "description_stripped", columnDefinition = "text")
    private String descriptionStripped = "";

    @Column(name = "description_binary")
    private byte[] descriptionBinary;

    @Column(name = "access", nullable = false)
    private short access = 0;

    @Column(name = "color", nullable = false, length = 255)
    private String color = "";

    @Column(name = "archived_at")
    private LocalDate archivedAt;

    @Column(name = "is_locked", nullable = false)
    private boolean isLocked = false;

    @Column(name = "is_global", nullable = false)
    private boolean isGlobal = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "view_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> viewProps = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "logo_props", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> logoProps = new LinkedHashMap<>();

    @Column(name = "sort_order", nullable = false)
    private double sortOrder = 65535.0;

    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public UUID getOwnedById() { return ownedById; }
    public void setOwnedById(UUID ownedById) { this.ownedById = ownedById; }
    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Map<String, Object> getDescriptionJson() { return descriptionJson; }
    public void setDescriptionJson(Map<String, Object> descriptionJson) { this.descriptionJson = descriptionJson; }
    public String getDescriptionHtml() { return descriptionHtml; }
    public void setDescriptionHtml(String descriptionHtml) { this.descriptionHtml = descriptionHtml; }
    public String getDescriptionStripped() { return descriptionStripped; }
    public void setDescriptionStripped(String descriptionStripped) { this.descriptionStripped = descriptionStripped; }
    public byte[] getDescriptionBinary() { return descriptionBinary; }
    public void setDescriptionBinary(byte[] descriptionBinary) { this.descriptionBinary = descriptionBinary; }
    public short getAccess() { return access; }
    public void setAccess(short access) { this.access = access; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public LocalDate getArchivedAt() { return archivedAt; }
    public void setArchivedAt(LocalDate archivedAt) { this.archivedAt = archivedAt; }
    public boolean isLocked() { return isLocked; }
    public void setLocked(boolean locked) { isLocked = locked; }
    public boolean isGlobal() { return isGlobal; }
    public void setGlobal(boolean global) { isGlobal = global; }
    public Map<String, Object> getViewProps() { return viewProps; }
    public void setViewProps(Map<String, Object> viewProps) { this.viewProps = viewProps; }
    public Map<String, Object> getLogoProps() { return logoProps; }
    public void setLogoProps(Map<String, Object> logoProps) { this.logoProps = logoProps; }
    public double getSortOrder() { return sortOrder; }
    public void setSortOrder(double sortOrder) { this.sortOrder = sortOrder; }
}
