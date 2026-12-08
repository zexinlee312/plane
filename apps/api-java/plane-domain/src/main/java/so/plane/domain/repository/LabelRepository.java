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
import so.plane.domain.entity.LabelEntity;

public interface LabelRepository extends JpaRepository<LabelEntity, UUID> {
    List<LabelEntity> findAllByProjectIdOrderBySortOrderAsc(UUID projectId);

    List<LabelEntity> findAllByWorkspaceIdOrderBySortOrderAsc(UUID workspaceId);

    Optional<LabelEntity> findByIdAndProjectId(UUID id, UUID projectId);
}
