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
import so.plane.domain.entity.ApiTokenEntity;

public interface ApiTokenRepository extends JpaRepository<ApiTokenEntity, UUID> {
    Optional<ApiTokenEntity> findByTokenAndIsActiveTrue(String token);

    List<ApiTokenEntity> findAllByWorkspaceIdAndUserIdOrderByCreatedAtDesc(
            UUID workspaceId, UUID userId);

    Optional<ApiTokenEntity> findByIdAndWorkspaceIdAndUserId(
            UUID id, UUID workspaceId, UUID userId);
}
