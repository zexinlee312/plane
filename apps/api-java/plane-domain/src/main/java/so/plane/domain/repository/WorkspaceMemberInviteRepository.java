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
import so.plane.domain.entity.WorkspaceMemberInviteEntity;

public interface WorkspaceMemberInviteRepository
        extends JpaRepository<WorkspaceMemberInviteEntity, UUID> {
    List<WorkspaceMemberInviteEntity> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    List<WorkspaceMemberInviteEntity> findAllByEmailIgnoreCaseAndAcceptedFalse(String email);

    Optional<WorkspaceMemberInviteEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    boolean existsByWorkspaceIdAndEmailIgnoreCaseAndAcceptedFalse(UUID workspaceId, String email);
}
