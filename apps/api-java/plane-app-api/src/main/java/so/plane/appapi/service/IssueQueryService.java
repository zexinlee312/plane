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
        QueryPlan plan = buildWhereClause(workspaceId, projectId, params);
        int perPage = parseInt(params.get("per_page"), 100, 1, 1000);
        int offset = parseCursorOffset(params.get("cursor"), perPage);
        String orderSql = resolveOrderBy(params.get("order_by"));

        Long totalCountObj =
                dsl.fetchOne("SELECT count(*) FROM public.issues i" + plan.where(), plan.args())
                        .into(Long.class);
        long totalCount = totalCountObj != null ? totalCountObj : 0L;

        List<Object> pageArgs = new ArrayList<>(Arrays.asList(plan.args()));
        pageArgs.add(perPage);
        pageArgs.add(offset);

        List<Map<String, Object>> results =
                fetchAndHydrateIssues(plan.where(), orderSql, pageArgs, true);

        return CursorPageResponse.of(
                results,
                totalCount,
                perPage,
                offset,
                normalizeParam(params.get("group_by")),
                normalizeParam(params.get("sub_group_by")));
    }

    public Map<String, Object> queryIssuesEnvelope(
            UUID workspaceId,
            UUID projectId,
            Map<String, String> params) {
        String groupBy = normalizeParam(params.get("group_by"));
        String subGroupBy = normalizeParam(params.get("sub_group_by"));
        if (groupBy == null) {
            CursorPageResponse<Map<String, Object>> page =
                    queryIssues(workspaceId, projectId, params);
            int perPage = parseInt(params.get("per_page"), 100, 1, 1000);
            int offset = parseCursorOffset(params.get("cursor"), perPage);
            return CursorPageResponse.envelope(
                    page.results(),
                    page.totalCount(),
                    page.results().size(),
                    perPage,
                    offset,
                    null,
                    null);
        }

        QueryPlan plan = buildWhereClause(workspaceId, projectId, params);
        int perPage = parseInt(params.get("per_page"), 100, 1, 1000);
        int offset = parseCursorOffset(params.get("cursor"), perPage);
        String orderSql = resolveOrderBy(params.get("order_by"));

        Long totalCountObj =
                dsl.fetchOne("SELECT count(*) FROM public.issues i" + plan.where(), plan.args())
                        .into(Long.class);
        long totalCount = totalCountObj != null ? totalCountObj : 0L;

        // Fetch matching issues up to a generous cap so each group bucket is accurately populated
        List<Object> groupArgs = new ArrayList<>(Arrays.asList(plan.args()));
        groupArgs.add(1000);
        groupArgs.add(0);
        List<Map<String, Object>> allIssues =
                fetchAndHydrateIssues(plan.where(), orderSql, groupArgs, true);

        Map<UUID, String> stateGroupByStateId = loadStateGroups(projectId, workspaceId);
        Map<String, List<Map<String, Object>>> buckets =
                initGroupBuckets(groupBy, projectId, workspaceId);

        for (Map<String, Object> issue : allIssues) {
            List<String> keys = extractGroupKeys(issue, groupBy, stateGroupByStateId);
            for (String k : keys) {
                buckets.computeIfAbsent(k, ignored -> new ArrayList<>()).add(issue);
            }
        }

        Map<String, Object> groupedResults = new LinkedHashMap<>();
        int pageResultCount = 0;
        for (Map.Entry<String, List<Map<String, Object>>> entry : buckets.entrySet()) {
            List<Map<String, Object>> groupIssues = entry.getValue();
            int groupTotal = groupIssues.size();
            int from = Math.min(offset, groupTotal);
            int to = Math.min(offset + perPage, groupTotal);
            List<Map<String, Object>> slice = groupIssues.subList(from, to);
            pageResultCount += slice.size();

            if (subGroupBy != null && !subGroupBy.equals(groupBy)) {
                Map<String, List<Map<String, Object>>> subBuckets =
                        initGroupBuckets(subGroupBy, projectId, workspaceId);
                for (Map<String, Object> issue : slice) {
                    for (String sk : extractGroupKeys(issue, subGroupBy, stateGroupByStateId)) {
                        subBuckets.computeIfAbsent(sk, ignored -> new ArrayList<>()).add(issue);
                    }
                }
                Map<String, Object> subResults = new LinkedHashMap<>();
                for (Map.Entry<String, List<Map<String, Object>>> subEntry :
                        subBuckets.entrySet()) {
                    Map<String, Object> subObj = new LinkedHashMap<>();
                    subObj.put("results", subEntry.getValue());
                    subObj.put("total_results", subEntry.getValue().size());
                    subResults.put(subEntry.getKey(), subObj);
                }
                Map<String, Object> groupObj = new LinkedHashMap<>();
                groupObj.put("results", subResults);
                groupObj.put("total_results", groupTotal);
                groupedResults.put(entry.getKey(), groupObj);
            } else {
                Map<String, Object> groupObj = new LinkedHashMap<>();
                groupObj.put("results", slice);
                groupObj.put("total_results", groupTotal);
                groupedResults.put(entry.getKey(), groupObj);
            }
        }

        return CursorPageResponse.envelope(
                groupedResults, totalCount, pageResultCount, perPage, offset, groupBy, subGroupBy);
    }

    public Map<String, Object> toIssueDetail(IssueEntity issue) {
        List<UUID> single = List.of(issue.getId());
        Map<UUID, List<UUID>> assignees = loadAssignees(single);
        Map<UUID, List<UUID>> labels = loadLabels(single);
        Map<UUID, UUID> cycleIds = loadCycleIds(single);
        Map<UUID, List<UUID>> moduleIds = loadModuleIds(single);
        Map<UUID, Integer> subCounts = loadSubIssueCounts(single);
        Map<UUID, Integer> linkCounts = loadLinkCounts(single);
        Map<UUID, Integer> attachmentCounts = loadAttachmentCounts(single);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", issue.getId());
        m.put("created_at", issue.getCreatedAt());
        m.put("updated_at", issue.getUpdatedAt());
        m.put("workspace", issue.getWorkspaceId());
        m.put("project", issue.getProjectId());
        m.put("project_id", issue.getProjectId());
        m.put("parent", issue.getParentId());
        m.put("parent_id", issue.getParentId());
        m.put("state", issue.getStateId());
        m.put("state_id", issue.getStateId());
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
        m.put("cycle_id", cycleIds.get(issue.getId()));
        m.put("module_ids", moduleIds.getOrDefault(issue.getId(), List.of()));
        m.put("assignee_ids", assignees.getOrDefault(issue.getId(), List.of()));
        m.put("label_ids", labels.getOrDefault(issue.getId(), List.of()));
        m.put("sub_issues_count", subCounts.getOrDefault(issue.getId(), 0));
        m.put("link_count", linkCounts.getOrDefault(issue.getId(), 0));
        m.put("attachment_count", attachmentCounts.getOrDefault(issue.getId(), 0));
        return m;
    }

    public List<Map<String, Object>> fetchIssuesByIds(UUID workspaceId, UUID projectId, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        StringBuilder where =
                new StringBuilder(" WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.id = ANY(?)");
        List<Object> args = new ArrayList<>();
        args.add(workspaceId);
        args.add(ids.toArray(new UUID[0]));
        if (projectId != null) {
            where.append(" AND i.project_id = ?");
            args.add(projectId);
        }
        args.add(ids.size());
        args.add(0);
        return fetchAndHydrateIssues(where.toString(), "i.created_at DESC", args, false);
    }

    private List<Map<String, Object>> fetchAndHydrateIssues(
            String whereSql, String orderSql, List<Object> pageArgs, boolean includeDescription) {
        List<Record> rows =
                dsl.fetch(
                        "SELECT i.id, i.created_at, i.updated_at, i.workspace_id, i.project_id, "
                                + "i.parent_id, i.state_id, i.estimate_point_id, i.type_id, i.name, "
                                + "i.priority, i.start_date, i.target_date, i.sequence_id, i.sort_order, "
                                + "i.completed_at, i.archived_at, i.point, i.is_draft, i.created_by_id, "
                                + "i.updated_by_id, i.description_html, i.description_stripped "
                                + "FROM public.issues i"
                                + whereSql
                                + " ORDER BY "
                                + orderSql
                                + " LIMIT ? OFFSET ?",
                        pageArgs.toArray());

        List<UUID> issueIds = rows.stream().map(r -> r.get("id", UUID.class)).toList();
        Map<UUID, List<UUID>> assigneesByIssue = loadAssignees(issueIds);
        Map<UUID, List<UUID>> labelsByIssue = loadLabels(issueIds);
        Map<UUID, UUID> cycleByIssue = loadCycleIds(issueIds);
        Map<UUID, List<UUID>> modulesByIssue = loadModuleIds(issueIds);
        Map<UUID, Integer> subCounts = loadSubIssueCounts(issueIds);
        Map<UUID, Integer> linkCounts = loadLinkCounts(issueIds);
        Map<UUID, Integer> attachmentCounts = loadAttachmentCounts(issueIds);

        return rows.stream()
                .map(
                        r -> {
                            UUID id = r.get("id", UUID.class);
                            UUID pid = r.get("project_id", UUID.class);
                            UUID sid = r.get("state_id", UUID.class);
                            UUID parentId = r.get("parent_id", UUID.class);
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("id", id);
                            m.put("created_at", r.get("created_at"));
                            m.put("updated_at", r.get("updated_at"));
                            m.put("workspace", r.get("workspace_id"));
                            m.put("project", pid);
                            m.put("project_id", pid);
                            m.put("parent", parentId);
                            m.put("parent_id", parentId);
                            m.put("state", sid);
                            m.put("state_id", sid);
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
                            if (includeDescription) {
                                m.put("description_html", r.get("description_html"));
                                m.put("description_stripped", r.get("description_stripped"));
                            }
                            m.put("cycle_id", cycleByIssue.get(id));
                            m.put("module_ids", modulesByIssue.getOrDefault(id, List.of()));
                            m.put("assignee_ids", assigneesByIssue.getOrDefault(id, List.of()));
                            m.put("label_ids", labelsByIssue.getOrDefault(id, List.of()));
                            m.put("sub_issues_count", subCounts.getOrDefault(id, 0));
                            m.put("link_count", linkCounts.getOrDefault(id, 0));
                            m.put("attachment_count", attachmentCounts.getOrDefault(id, 0));
                            return m;
                        })
                .toList();
    }

    private record QueryPlan(String where, Object[] args) {}

    private QueryPlan buildWhereClause(
            UUID workspaceId, UUID projectId, Map<String, String> params) {
        StringBuilder where =
                new StringBuilder(
                        " WHERE i.workspace_id = ? AND i.deleted_at IS NULL AND i.is_draft = false");
        List<Object> args = new ArrayList<>();
        args.add(workspaceId);

        if ("true".equalsIgnoreCase(params.get("archived"))) {
            where.append(" AND i.archived_at IS NOT NULL");
        } else {
            where.append(" AND i.archived_at IS NULL");
        }

        if (projectId != null) {
            where.append(" AND i.project_id = ?");
            args.add(projectId);
        } else {
            List<UUID> projectIds = parseUuidList(params.get("project"));
            if (!projectIds.isEmpty()) {
                where.append(" AND i.project_id = ANY(?)");
                args.add(projectIds.toArray(new UUID[0]));
            }
        }

        if ("false".equalsIgnoreCase(params.get("sub_issue"))) {
            where.append(" AND i.parent_id IS NULL");
        }

        String issueType = normalizeParam(params.get("type"));
        if ("backlog".equalsIgnoreCase(issueType)) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.states s WHERE s.id = i.state_id AND s.\"group\" = 'backlog')");
        } else if ("active".equalsIgnoreCase(issueType)) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.states s WHERE s.id = i.state_id AND s.\"group\" IN ('unstarted','started'))");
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

        List<UUID> createdBy = parseUuidList(params.get("created_by"));
        if (!createdBy.isEmpty()) {
            where.append(" AND i.created_by_id = ANY(?)");
            args.add(createdBy.toArray(new UUID[0]));
        }

        List<UUID> assignees = parseUuidList(params.get("assignees"));
        if (!assignees.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.issue_assignees ia WHERE ia.issue_id = i.id AND ia.deleted_at IS NULL AND ia.assignee_id = ANY(?))");
            args.add(assignees.toArray(new UUID[0]));
        }

        List<UUID> subscribers = parseUuidList(params.get("subscriber"));
        if (!subscribers.isEmpty()) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM public.issue_subscribers sub WHERE sub.issue_id = i.id AND sub.deleted_at IS NULL AND sub.subscriber_id = ANY(?))");
            args.add(subscribers.toArray(new UUID[0]));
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

        return new QueryPlan(where.toString(), args.toArray());
    }

    private Map<String, List<Map<String, Object>>> initGroupBuckets(
            String groupBy, UUID projectId, UUID workspaceId) {
        Map<String, List<Map<String, Object>>> buckets = new LinkedHashMap<>();
        switch (groupBy) {
            case "state", "state_id" -> {
                List<Record> states =
                        projectId != null
                                ? dsl.fetch(
                                        "SELECT id FROM public.states WHERE project_id = ? AND deleted_at IS NULL AND is_triage = false ORDER BY sequence ASC",
                                        projectId)
                                : dsl.fetch(
                                        "SELECT id FROM public.states WHERE workspace_id = ? AND deleted_at IS NULL AND is_triage = false ORDER BY sequence ASC",
                                        workspaceId);
                for (Record r : states) {
                    buckets.put(String.valueOf(r.get("id")), new ArrayList<>());
                }
            }
            case "priority" -> {
                for (String p : List.of("urgent", "high", "medium", "low", "none")) {
                    buckets.put(p, new ArrayList<>());
                }
            }
            case "state_detail.group", "state__group" -> {
                for (String g :
                        List.of("backlog", "unstarted", "started", "completed", "cancelled")) {
                    buckets.put(g, new ArrayList<>());
                }
            }
            default -> {}
        }
        return buckets;
    }

    @SuppressWarnings("unchecked")
    private List<String> extractGroupKeys(
            Map<String, Object> issue, String groupBy, Map<UUID, String> stateGroupByStateId) {
        return switch (groupBy) {
            case "state", "state_id" -> List.of(String.valueOf(issue.get("state_id")));
            case "state_detail.group", "state__group" -> {
                Object sid = issue.get("state_id");
                String grp = sid instanceof UUID u ? stateGroupByStateId.getOrDefault(u, "None") : "None";
                yield List.of(grp);
            }
            case "priority" ->
                    List.of(
                            issue.get("priority") != null
                                    ? String.valueOf(issue.get("priority"))
                                    : "none");
            case "project", "project_id" -> List.of(String.valueOf(issue.get("project_id")));
            case "created_by" -> List.of(String.valueOf(issue.get("created_by")));
            case "cycle", "cycle_id" -> List.of(String.valueOf(issue.get("cycle_id")));
            case "target_date" -> List.of(String.valueOf(issue.get("target_date")));
            case "assignees", "assignees__id" -> {
                List<UUID> list = (List<UUID>) issue.getOrDefault("assignee_ids", List.of());
                yield list.isEmpty()
                        ? List.of("None")
                        : list.stream().map(UUID::toString).toList();
            }
            case "labels", "labels__id" -> {
                List<UUID> list = (List<UUID>) issue.getOrDefault("label_ids", List.of());
                yield list.isEmpty()
                        ? List.of("None")
                        : list.stream().map(UUID::toString).toList();
            }
            case "module", "issue_module__module_id" -> {
                List<UUID> list = (List<UUID>) issue.getOrDefault("module_ids", List.of());
                yield list.isEmpty()
                        ? List.of("None")
                        : list.stream().map(UUID::toString).toList();
            }
            default -> List.of("None");
        };
    }

    private Map<UUID, String> loadStateGroups(UUID projectId, UUID workspaceId) {
        Map<UUID, String> map = new HashMap<>();
        List<Record> rows =
                projectId != null
                        ? dsl.fetch(
                                "SELECT id, \"group\" FROM public.states WHERE project_id = ? AND deleted_at IS NULL",
                                projectId)
                        : dsl.fetch(
                                "SELECT id, \"group\" FROM public.states WHERE workspace_id = ? AND deleted_at IS NULL",
                                workspaceId);
        for (Record r : rows) {
            map.put(r.get("id", UUID.class), r.get("group", String.class));
        }
        return map;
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

    private Map<UUID, UUID> loadCycleIds(List<UUID> issueIds) {
        Map<UUID, UUID> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT issue_id, cycle_id FROM public.cycle_issues "
                                + "WHERE issue_id = ANY(?) AND deleted_at IS NULL",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.putIfAbsent(r.get("issue_id", UUID.class), r.get("cycle_id", UUID.class));
        }
        return map;
    }

    private Map<UUID, List<UUID>> loadModuleIds(List<UUID> issueIds) {
        Map<UUID, List<UUID>> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT issue_id, module_id FROM public.module_issues "
                                + "WHERE issue_id = ANY(?) AND deleted_at IS NULL",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.computeIfAbsent(r.get("issue_id", UUID.class), k -> new ArrayList<>())
                    .add(r.get("module_id", UUID.class));
        }
        return map;
    }

    private Map<UUID, Integer> loadSubIssueCounts(List<UUID> issueIds) {
        Map<UUID, Integer> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT parent_id, count(*)::int AS cnt FROM public.issues "
                                + "WHERE parent_id = ANY(?) AND deleted_at IS NULL AND archived_at IS NULL AND is_draft = false "
                                + "GROUP BY parent_id",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.put(r.get("parent_id", UUID.class), r.get("cnt", Integer.class));
        }
        return map;
    }

    private Map<UUID, Integer> loadLinkCounts(List<UUID> issueIds) {
        Map<UUID, Integer> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        List<Record> rows =
                dsl.fetch(
                        "SELECT issue_id, count(*)::int AS cnt FROM public.issue_links "
                                + "WHERE issue_id = ANY(?) AND deleted_at IS NULL GROUP BY issue_id",
                        (Object) issueIds.toArray(new UUID[0]));
        for (Record r : rows) {
            map.put(r.get("issue_id", UUID.class), r.get("cnt", Integer.class));
        }
        return map;
    }

    private Map<UUID, Integer> loadAttachmentCounts(List<UUID> issueIds) {
        Map<UUID, Integer> map = new HashMap<>();
        if (issueIds.isEmpty()) {
            return map;
        }
        String[] idStrings = issueIds.stream().map(UUID::toString).toArray(String[]::new);
        List<Record> rows =
                dsl.fetch(
                        "SELECT COALESCE(issue_id::text, entity_identifier) AS eid, count(*)::int AS cnt "
                                + "FROM public.file_assets "
                                + "WHERE (issue_id = ANY(?) OR entity_identifier = ANY(?)) "
                                + "AND is_deleted = false AND deleted_at IS NULL "
                                + "GROUP BY COALESCE(issue_id::text, entity_identifier)",
                        (Object) issueIds.toArray(new UUID[0]),
                        (Object) idStrings);
        for (Record r : rows) {
            String eid = r.get("eid", String.class);
            if (eid != null) {
                try {
                    map.put(UUID.fromString(eid), r.get("cnt", Integer.class));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return map;
    }

    private static String normalizeParam(String val) {
        if (val == null || val.isBlank() || "null".equalsIgnoreCase(val) || "false".equalsIgnoreCase(val)) {
            return null;
        }
        return val.trim();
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
            case "start_date" -> "i.start_date ASC NULLS LAST";
            case "-start_date" -> "i.start_date DESC NULLS LAST";
            case "sequence_id" -> "i.sequence_id ASC";
            case "-sequence_id" -> "i.sequence_id DESC";
            case "priority" ->
                    "CASE i.priority WHEN 'urgent' THEN 1 WHEN 'high' THEN 2 WHEN 'medium' THEN 3 WHEN 'low' THEN 4 ELSE 5 END ASC";
            case "-priority" ->
                    "CASE i.priority WHEN 'urgent' THEN 1 WHEN 'high' THEN 2 WHEN 'medium' THEN 3 WHEN 'low' THEN 4 ELSE 5 END DESC";
            default -> "i.created_at DESC";
        };
    }

    private static List<String> parseStringList(String csv) {
        if (csv == null || csv.isBlank() || "null".equalsIgnoreCase(csv)) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !"null".equalsIgnoreCase(s))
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
