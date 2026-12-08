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
import so.plane.domain.entity.WebhookEntity;

public interface WebhookRepository extends JpaRepository<WebhookEntity, UUID> {
    List<WebhookEntity> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    List<WebhookEntity> findAllByWorkspaceIdAndIsActiveTrue(UUID workspaceId);

    Optional<WebhookEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
