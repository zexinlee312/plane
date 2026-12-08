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
import so.plane.domain.entity.WorkspaceMemberEntity;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMemberEntity, UUID> {
    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndMemberIdAndIsActiveTrue(
            UUID workspaceId, UUID memberId);

    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndMemberId(UUID workspaceId, UUID memberId);

    List<WorkspaceMemberEntity> findAllByWorkspaceIdAndIsActiveTrueOrderByCreatedAtAsc(
            UUID workspaceId);

    Optional<WorkspaceMemberEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
