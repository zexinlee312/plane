/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import so.plane.domain.entity.DeployBoardEntity;

public interface DeployBoardRepository extends JpaRepository<DeployBoardEntity, UUID> {
    Optional<DeployBoardEntity> findByWorkspaceIdAndAnchorAndIsDisabledFalse(
            UUID workspaceId, String anchor);

    Optional<DeployBoardEntity> findByProjectIdAndEntityName(UUID projectId, String entityName);
}
