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
import so.plane.domain.entity.IssueViewEntity;

public interface IssueViewRepository extends JpaRepository<IssueViewEntity, UUID> {
    List<IssueViewEntity> findAllByProjectIdAndArchivedAtIsNullOrderBySortOrderAsc(UUID projectId);

    List<IssueViewEntity> findAllByWorkspaceIdAndProjectIdIsNullAndArchivedAtIsNullOrderBySortOrderAsc(
            UUID workspaceId);

    Optional<IssueViewEntity> findByIdAndProjectId(UUID id, UUID projectId);

    Optional<IssueViewEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
