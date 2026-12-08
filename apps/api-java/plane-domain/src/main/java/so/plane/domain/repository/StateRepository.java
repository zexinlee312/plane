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
import so.plane.domain.entity.StateEntity;

public interface StateRepository extends JpaRepository<StateEntity, UUID> {
    List<StateEntity> findAllByProjectIdOrderBySequenceAsc(UUID projectId);

    List<StateEntity> findAllByWorkspaceIdOrderBySequenceAsc(UUID workspaceId);

    Optional<StateEntity> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<StateEntity> findFirstByProjectIdAndIsDefaultTrue(UUID projectId);
}
