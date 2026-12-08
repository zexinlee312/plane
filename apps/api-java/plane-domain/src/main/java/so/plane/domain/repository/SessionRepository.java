/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import so.plane.domain.entity.SessionEntity;

public interface SessionRepository extends JpaRepository<SessionEntity, String> {
    Optional<SessionEntity> findBySessionKeyAndExpireDateAfter(
            String sessionKey, OffsetDateTime now);

    @Modifying
    @Query("DELETE FROM SessionEntity s WHERE s.userId = :userId")
    void deleteAllByUserId(String userId);

    @Modifying
    @Query("DELETE FROM SessionEntity s WHERE s.expireDate < :cutoff")
    int deleteExpiredSessions(OffsetDateTime cutoff);
}
