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
import so.plane.domain.entity.ProjectEntity;

public interface ProjectRepository extends JpaRepository<ProjectEntity, UUID> {
    List<ProjectEntity> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    Optional<ProjectEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    boolean existsByWorkspaceIdAndIdentifierIgnoreCase(UUID workspaceId, String identifier);

    boolean existsByWorkspaceIdAndNameIgnoreCase(UUID workspaceId, String name);
}
