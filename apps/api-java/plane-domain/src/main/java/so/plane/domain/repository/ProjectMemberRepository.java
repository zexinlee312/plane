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
import so.plane.domain.entity.ProjectMemberEntity;

public interface ProjectMemberRepository extends JpaRepository<ProjectMemberEntity, UUID> {
    Optional<ProjectMemberEntity> findByProjectIdAndMemberIdAndIsActiveTrue(
            UUID projectId, UUID memberId);

    Optional<ProjectMemberEntity> findByProjectIdAndMemberId(UUID projectId, UUID memberId);

    List<ProjectMemberEntity> findAllByProjectIdAndIsActiveTrueOrderBySortOrderAsc(UUID projectId);

    Optional<ProjectMemberEntity> findByIdAndProjectId(UUID id, UUID projectId);
}
