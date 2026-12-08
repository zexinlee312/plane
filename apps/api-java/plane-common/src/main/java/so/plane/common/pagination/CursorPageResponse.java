/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.pagination;

import java.util.List;

/**
 * Matches Plane's DRF CursorPagination response envelope.
 */
public record CursorPageResponse<T>(
        String groupedBy,
        String subGroupedBy,
        long totalCount,
        String nextCursor,
        String prevCursor,
        boolean nextPageResults,
        boolean prevPageResults,
        int count,
        int totalPages,
        List<T> results) {

    public static <T> CursorPageResponse<T> of(
            List<T> results,
            long totalCount,
            int pageSize,
            int offset,
            String groupedBy,
            String subGroupedBy) {
        int safePageSize = Math.max(1, pageSize);
        int totalPages = (int) Math.ceil((double) totalCount / safePageSize);
        boolean hasNext = (offset + results.size()) < totalCount;
        boolean hasPrev = offset > 0;
        String nextCursor = hasNext ? safePageSize + ":" + ((offset / safePageSize) + 1) + ":0" : null;
        String prevCursor = hasPrev ? safePageSize + ":" + Math.max(0, (offset / safePageSize) - 1) + ":1" : null;
        return new CursorPageResponse<>(
                groupedBy,
                subGroupedBy,
                totalCount,
                nextCursor,
                prevCursor,
                hasNext,
                hasPrev,
                results.size(),
                totalPages,
                results);
    }
}
