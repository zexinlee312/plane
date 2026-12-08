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
import so.plane.domain.entity.CycleEntity;

public interface CycleRepository extends JpaRepository<CycleEntity, UUID> {
    List<CycleEntity> findAllByProjectIdAndArchivedAtIsNullOrderBySortOrderAsc(UUID projectId);

    List<CycleEntity> findAllByProjectIdAndArchivedAtIsNotNullOrderByArchivedAtDesc(UUID projectId);

    Optional<CycleEntity> findByIdAndProjectId(UUID id, UUID projectId);
}
