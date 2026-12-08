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
import so.plane.domain.entity.NotificationEntity;

public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {
    List<NotificationEntity> findAllByWorkspaceIdAndReceiverIdAndArchivedAtIsNullOrderByCreatedAtDesc(
            UUID workspaceId, UUID receiverId);

    long countByWorkspaceIdAndReceiverIdAndReadAtIsNullAndArchivedAtIsNull(
            UUID workspaceId, UUID receiverId);

    Optional<NotificationEntity> findByIdAndWorkspaceIdAndReceiverId(
            UUID id, UUID workspaceId, UUID receiverId);
}
