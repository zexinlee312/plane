/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.pagination;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Matches Plane's DRF CursorPagination response envelope.
 */
public record CursorPageResponse<T>(
        String groupedBy,
        String subGroupedBy,
        long totalCount,
        long totalResults,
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
        String nextCursor = safePageSize + ":" + ((offset / safePageSize) + 1) + ":" + (hasNext ? "0" : "1");
        String prevCursor =
                safePageSize + ":" + Math.max(0, (offset / safePageSize) - 1) + ":" + (hasPrev ? "1" : "1");
        if (!hasNext) {
            nextCursor = safePageSize + ":" + ((offset / safePageSize) + 1) + ":0";
        }
        return new CursorPageResponse<>(
                groupedBy,
                subGroupedBy,
                totalCount,
                totalCount,
                nextCursor,
                prevCursor,
                hasNext,
                hasPrev,
                results.size(),
                totalPages,
                results);
    }

    public static Map<String, Object> envelope(
            Object results,
            long totalCount,
            int resultSize,
            int pageSize,
            int offset,
            String groupedBy,
            String subGroupedBy) {
        int safePageSize = Math.max(1, pageSize);
        int totalPages = (int) Math.ceil((double) totalCount / safePageSize);
        boolean hasNext = (offset + resultSize) < totalCount;
        boolean hasPrev = offset > 0;
        String nextCursor = safePageSize + ":" + ((offset / safePageSize) + 1) + ":0";
        String prevCursor = safePageSize + ":" + Math.max(0, (offset / safePageSize) - 1) + ":1";
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("grouped_by", groupedBy);
        map.put("sub_grouped_by", subGroupedBy);
        map.put("total_count", totalCount);
        map.put("next_cursor", nextCursor);
        map.put("prev_cursor", prevCursor);
        map.put("next_page_results", hasNext);
        map.put("prev_page_results", hasPrev);
        map.put("count", resultSize);
        map.put("total_pages", totalPages);
        map.put("total_results", totalCount);
        map.put("extra_stats", null);
        map.put("results", results);
        return map;
    }
}
