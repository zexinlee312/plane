/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.appapi.service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import so.plane.common.pagination.CursorPageResponse;
import so.plane.domain.entity.IssueEntity;

/**
 * High-performance jOOQ-backed query, dynamic filter, batch relation hydration, concurrency-safe
 * sequence_id allocation, and activity log engine for Plane Work Items (Issues).
 */
@Service
public class IssueQueryService {

    private final DSLContext dsl;

    public IssueQueryService(DSLContext dsl) {
        this.dsl = dsl;
    }

    /**
     * Allocates the next project-scoped sequence_id safely under a PostgreSQL transaction-scoped
     * advisory lock so concurrent issue creations in the same project never collide.
     */
    @Transactional
    public int allocateNextSequenceId(UUID projectId) {
        long lockKey = projectId.getMostSignificantBits() ^ projectId.getLeastSignificantBits();
        dsl.execute("SELECT pg_advisory_xact_lock(?)", lockKey);
        Integer next =
                dsl.fetchOne(
                                "SELECT COALESCE(MAX(sequence_id), 0) + 1 FROM public.issues WHERE project_id = ?",
                                projectId)
                        .into(Integer.class);
        return next != null ? next : 1;
    }

    public CursorPageResponse<Map<String, Object>> queryIssues(
            UUID workspaceId,
            UUID projectId,
            Map<String, String> params) {
        StringBuilder where =
                new StringBuilder(
                        " WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.is_draft = false AND i.archived_at IS NULL");
        List<Object> args = new ArrayList<>();
        args.add(workspaceId);

        if (projectId != null) {
            where.append(" AND i.project_id = ?");
            args.add(projectId);
        }

        List<UUID> stateIds = parseUuidList(params.get("state"));
        if (!stateIds.isEmpty()) {
            where.append(" AND i.state_id = ANY(?)");
            args.add(stateIds.toArray(new UUID[0]));
        }

        List<String> stateGroups = parseStringList(params.get("state_group"));
        if (!stateGroups.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.states s WHERE s.id = i.state_id AND s.\"group\" = ANY(?))");
            args.add(stateGroups.toArray(new String[0]));
        }

        List<String> priorities = parseStringList(params.get("priority"));
        if (!priorities.isEmpty()) {
            where.append(" AND i.priority = ANY(?)");
            args.add(priorities.toArray(new String[0]));
        }

        List<UUID> assignees = parseUuidList(params.get("assignees"));
        if (!assignees.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.issue_assignees ia WHERE ia.issue_id = i.id AND ia.deleted_at IS NULL AND ia.assignee_id = ANY(?))");
            args.add(assignees.toArray(new UUID[0]));
        }

        List<UUID> labels = parseUuidList(params.get("labels"));
        if (!labels.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.issue_labels il WHERE il.issue_id = i.id AND il.deleted_at IS NULL AND il.label_id = ANY(?))");
            args.add(labels.toArray(new UUID[0]));
        }

        List<UUID> cycles = parseUuidList(params.get("cycle"));
        if (!cycles.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.cycle_issues ci WHERE ci.issue_id = i.id AND ci.deleted_at IS NULL AND ci.cycle_id = ANY(?))");
            args.add(cycles.toArray(new UUID[0]));
        }

        List<UUID> modules = parseUuidList(params.get("module"));
        if (!modules.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.module_issues mi WHERE mi.issue_id = i.id AND mi.deleted_at IS NULL AND mi.module_id = ANY(?))");
            args.add(modules.toArray(new UUID[0]));
        }

        String search = params.get("search");
        if (search != null && !search.isBlank()) {
            where.append(" AND (i.name ILIKE ? OR COALESCE(i.description_stripped, '') ILIKE ?)");
            String like = "%" + search.trim() + "%";
            args.add(like);
            args.add(like);
        }

        int perPage = parseInt(params.get("per_page"), 100, 1, 500);
        int offset = parseCursorOffset(params.get("cursor"), perPage);
        String orderSql = resolveOrderBy(params.get("order_by"));

        Long totalCountObj =
                dsl.fetchOne("SELECT count(*) FROM public.issues i" + where, args.toArray())
                        .into(Long.class);
        long totalCount = totalCountObj != null ? totalCountObj : 0L;

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(perPage);
        pageArgs.add(offset);

        List<Record> rows =
                dsl.fetch(
                        "SELECT i.id, i.created_at, i.updated_at, i.workspace_id, i.project_id, "
                                + "i.parent_id, i.state_id, i.estimate_point_id, i.type_id, i.name, "
                                + "i.priority, i.start_date, i.target_date, i.sequence_id, i.sort_order, "
                                + "i.completed_at, i.archived_at, i.point, i.is_draft, i.created_by_id, "
                                + "i.updated_by_id, i.description_html, i.description_stripped "
                                + "FROM public.issues i"
                                + where
                                + " ORDER BY "
                                + orderSql
                                + " LIMIT ? OFFSET ?",
                        pageArgs.toArray());

        List<UUID> issueIds = rows.stream().map(r -> r.get("id", UUID.class)).toList();
        Map<UUID, List<UUID>> assigneesByIssue = loadAssignees(issueIds);
        Map<UUID, List<UUID>> labelsByIssue = loadLabels(issueIds);

        List<Map<String, Object>> results =
                rows.stream()
                        .map(
                                r -> {
                                    UUID id = r.get("id", UUID.class);
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("id", id);
                                    m.put("created_at", r.get("created_at"));
                                    m.put("updated_at", r.get("updated_at"));
                                    m.put("workspace", r.get("workspace_id"));
                                    m.put("project", r.get("project_id"));
                                    m.put("parent", r.get("parent_id"));
                                    m.put("state", r.get("state_id"));
                                    m.put("estimate_point", r.get("estimate_point_id"));
                                    m.put("type", r.get("type_id"));
                                    m.put("name", r.get("name"));
                                    m.put("priority", r.get("priority"));
                                    m.put("start_date", r.get("start_date"));
                                    m.put("target_date", r.get("target_date"));
                                    m.put("sequence_id", r.get("sequence_id"));
                                    m.put("sort_order", r.get("sort_order"));
                                    m.put("completed_at", r.get("completed_at"));
                                    m.put("archived_at", r.get("archived_at"));
                                    m.put("point", r.get("point"));
                                    m.put("is_draft", r.get("is_draft"));
                                    m.put("created_by", r.get("created_by_id"));
                                    m.put("updated_by", r.get("updated_by_id"));
                                    m.put("description_html", r.get("description_html"));
                                    m.put("description_stripped", r.get("description_stripped"));
                                    m.put("assignee_ids", assigneesByIssue.getOrDefault(id, List.of()));
                                    m.put("label_ids", labelsByIssue.getOrDefault(id, List.of()));
                                    return m;
                                })
                        .toList();

        return CursorPageResponse.of(
                results,
                totalCount,
                perPage,
                offset,
                params.get("group_by"),
                params.get("sub_group_by"));
    }

    public Map<String, Object> toIssueDetail(IssueEntity issue) {
        Map<UUID, List<UUID>> assignees = loadAssignees(List.of(issue.getId()));
        Map<UUID, List<UUID>> labels = loadLabels(List.of(issue.getId()));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", issue.getId());
        m.put("created_at", issue.getCreatedAt());
        m.put("updated_at", issue.getUpdatedAt());
        m.put("workspace", issue.getWorkspaceId());
        m.put("project", issue.getProjectId());
        m.put("parent", issue.getParentId());
        m.put("state", issue.getStateId());
        m.put("estimate_point", issue.getEstimatePointId());
        m.put("type", issue.getTypeId());
        m.put("name", issue.getName());
        m.put("description_html", issue.getDescriptionHtml());
        m.put("description_stripped", issue.getDescriptionStripped());
        m.put("description_json", issue.getDescriptionJson());
        m.put("priority", issue.getPriority());
        m.put("start_date", issue.getStartDate());
        m.put("target_date", issue.getTargetDate());
        m.put("sequence_id", issue.getSequenceId());
        m.put("sort_order", issue.getSortOrder());
        m.put("completed_at", issue.getCompletedAt());
        m.put("archived_at", issue.getArchivedAt());
        m.put("point", issue.getPoint());
        m.put("is_draft", issue.isDraft());
        m.put("created_by", issue.getCreatedById());
        m.put("updated_by", issue.getUpdatedById());
        m.put("assignee_ids", assignees.getOrDefault(issue.getId(), List.of()));
        m.put("label_ids", labels.getOrDefault(issue.getId(), List.of()));
        return m;
    }

    @Transactional
    public void syncAssignees(UUID workspaceId, UUID projectId, UUID issueId, List<UUID> assigneeIds, UUID actorId) {
        dsl.execute(
                "UPDATE public.issue_assignees SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE issue_id = ? AND deleted_at IS NULL",
                issueId);
        for (UUID assigneeId : assigneeIds) {
            dsl.execute(
                    "INSERT INTO public.issue_assignees "
                            + "(id, created_at, updated_at, workspace_id, project_id, issue_id, assignee_id, created_by_id, updated_by_id) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    workspaceId,
                    projectId,
                    issueId,
                    assigneeId,
                    actorId,
                    actorId);
        }
    }

    @Transactional
    public void syncLabels(UUID workspaceId, UUID projectId, UUID issueId, List<UUID> labelIds, UUID actorId) {
        dsl.execute(
                "UPDATE public.issue_labels SET deleted_at = NOW(), updated_at = NOW() "
                        + "WHERE issue_id = ? AND deleted_at IS NULL",
                issueId);
        for (UUID labelId : labelIds) {
            dsl.execute(
                    "INSERT INTO public.issue_labels "
                            + "(id, created_at, updated_at, workspace_id, project_id, issue_id, label_id, created_by_id, updated_by_id) "
                            + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    workspaceId,
                    projectId,
                    issueId,
                    labelId,
                    actorId,
                    actorId);
        }
    }

    @Transactional
    public void recordActivity(
            UUID workspaceId,
            UUID projectId,
            UUID issueId,
            UUID actorId,
            String verb,
            String field,
            String oldValue,
            String newValue,
            String comment) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        dsl.execute(
                "INSERT INTO public.issue_activities "
                        + "(id, created_at, updated_at, workspace_id, project_id, issue_id, actor_id, "
                        + "created_by_id, updated_by_id, verb, field, old_value, new_value, comment, attachments, epoch) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ARRAY[]::varchar[], ?)",
                UUID.randomUUID(),
                workspaceId,
                projectId,
                issueId,
                actorId,
                actorId,
                actorId,
                verb,
                field,
                oldValue,
                newValue,
                comment != null ? comment : "",
                (double) now.toEpochSecond());
    }

    public static String stripHtml(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parse(html).text();
    }

    private Map<UUID, List<UUID>> loadAssignees(List<UUID> issueIds) {
        Map<UUID, List<UUID>> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT issue_id, assignee_id FROM public.issue_assignees "
                                + "WHERE issue_id = ANY(?) AND deleted_at IS NULL",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.computeIfAbsent(r.get("issue_id", UUID.class), k -> new ArrayList<>())
                    .add(r.get("assignee_id", UUID.class));
        }
        return map;
    }

    private Map<UUID, List<UUID>> loadLabels(List<UUID> issueIds) {
        Map<UUID, List<UUID>> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT issue_id, label_id FROM public.issue_labels "
                                + "WHERE issue_id = ANY(?) AND deleted_at IS NULL",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.computeIfAbsent(r.get("issue_id", UUID.class), k -> new ArrayList<>())
                    .add(r.get("label_id", UUID.class));
        }
        return map;
    }

    private static String resolveOrderBy(String orderBy) {
        if (orderBy == null || orderBy.isBlank()) {
            return "i.created_at DESC";
        }
        return switch (orderBy.trim()) {
            case "created_at" -> "i.created_at ASC";
            case "-created_at" -> "i.created_at DESC";
            case "updated_at" -> "i.updated_at ASC";
            case "-updated_at" -> "i.updated_at DESC";
            case "sort_order" -> "i.sort_order ASC";
            case "-sort_order" -> "i.sort_order DESC";
            case "target_date" -> "i.target_date ASC NULLS LAST";
            case "-target_date" -> "i.target_date DESC NULLS LAST";
            case "sequence_id" -> "i.sequence_id ASC";
            case "-sequence_id" -> "i.sequence_id DESC";
            default -> "i.created_at DESC";
        };
    }

    private static List<String> parseStringList(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static List<UUID> parseUuidList(String csv) {
        List<UUID> ids = new ArrayList<>();
        for (String s : parseStringList(csv)) {
            try {
                ids.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed filter UUIDs rather than failing the whole query
            }
        }
        return ids;
    }

    private static int parseInt(String raw, int defaultVal, int min, int max) {
        if (raw == null || raw.isBlank()) return defaultVal;
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private static int parseCursorOffset(String cursor, int perPage) {
        if (cursor == null || cursor.isBlank()) return 0;
        String[] parts = cursor.split(":");
        if (parts.length >= 2) {
            try {
                int page = Math.max(0, Integer.parseInt(parts[1]));
                return page * perPage;
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }
}
