/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import so.plane.domain.entity.InstanceAdminEntity;

public interface InstanceAdminRepository extends JpaRepository<InstanceAdminEntity, UUID> {
    boolean existsByUserId(UUID userId);

    boolean existsByInstanceIdAndUserId(UUID instanceId, UUID userId);

    List<InstanceAdminEntity> findAllByInstanceIdOrderByCreatedAtDesc(UUID instanceId);

    Optional<InstanceAdminEntity> findByIdAndInstanceId(UUID id, UUID instanceId);
}
