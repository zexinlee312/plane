/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;
import so.plane.common.audit.BaseAuditEntity;

@Entity
@Table(name = "instance_configurations")
@SQLRestriction("deleted_at IS NULL")
public class InstanceConfigurationEntity extends BaseAuditEntity {

    @Column(name = "key", nullable = false, unique = true, length = 100)
    private String key;

    @Column(name = "value", columnDefinition = "text")
    private String value;

    @Column(name = "category", nullable = false, columnDefinition = "text")
    private String category;

    @Column(name = "is_encrypted", nullable = false)
    private boolean isEncrypted = false;

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public boolean isEncrypted() {
        return isEncrypted;
    }

    public void setEncrypted(boolean encrypted) {
        isEncrypted = encrypted;
    }
}
