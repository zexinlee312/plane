/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import so.plane.domain.entity.InstanceConfigurationEntity;

public interface InstanceConfigurationRepository
        extends JpaRepository<InstanceConfigurationEntity, UUID> {
    Optional<InstanceConfigurationEntity> findByKey(String key);

    List<InstanceConfigurationEntity> findAllByKeyIn(Collection<String> keys);
}
