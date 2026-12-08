/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.worker.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;

/**
 * Exports workspace/project work items to CSV or Excel (.xlsx via Apache POI), replacing Plane's
 * Python openpyxl exporter task.
 */
@Service
public class IssueExportService {

    private static final String[] HEADERS = {
        "ID", "Project", "Sequence", "Name", "Priority", "State", "Start Date", "Target Date", "Created At"
    };

    private final DSLContext dsl;

    public IssueExportService(DSLContext dsl) {
        this.dsl = dsl;
    }

    public byte[] exportCsv(UUID workspaceId, UUID projectId) {
        List<Record> rows = fetchExportRows(workspaceId, projectId);
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", HEADERS)).append('\n');
        for (Record r : rows) {
            sb.append(csvEscape(r.get("id"))).append(',')
                    .append(csvEscape(r.get("identifier"))).append(',')
                    .append(csvEscape(r.get("sequence_id"))).append(',')
                    .append(csvEscape(r.get("name"))).append(',')
                    .append(csvEscape(r.get("priority"))).append(',')
                    .append(csvEscape(r.get("state_name"))).append(',')
                    .append(csvEscape(r.get("start_date"))).append(',')
                    .append(csvEscape(r.get("target_date"))).append(',')
                    .append(csvEscape(r.get("created_at")))
                    .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportXlsx(UUID workspaceId, UUID projectId) throws IOException {
        List<Record> rows = fetchExportRows(workspaceId, projectId);
        try (XSSFWorkbook wb = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Work Items");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            int rowIdx = 1;
            for (Record r : rows) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(str(r.get("id")));
                row.createCell(1).setCellValue(str(r.get("identifier")));
                row.createCell(2).setCellValue(str(r.get("sequence_id")));
                row.createCell(3).setCellValue(str(r.get("name")));
                row.createCell(4).setCellValue(str(r.get("priority")));
                row.createCell(5).setCellValue(str(r.get("state_name")));
                row.createCell(6).setCellValue(str(r.get("start_date")));
                row.createCell(7).setCellValue(str(r.get("target_date")));
                row.createCell(8).setCellValue(str(r.get("created_at")));
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private List<Record> fetchExportRows(UUID workspaceId, UUID projectId) {
        if (projectId != null) {
            return dsl.fetch(
                    "SELECT i.id, p.identifier, i.sequence_id, i.name, i.priority, "
                            + "COALESCE(s.name, '') AS state_name, i.start_date, i.target_date, i.created_at "
                            + "FROM public.issues i "
                            + "JOIN public.projects p ON p.id = i.project_id "
                            + "LEFT JOIN public.states s ON s.id = i.state_id "
                            + "WHERE i.workspace_id = ? AND i.project_id = ? AND i.deleted_at IS NULL "
                            + "ORDER BY i.sequence_id ASC",
                    workspaceId,
                    projectId);
        }
        return dsl.fetch(
                "SELECT i.id, p.identifier, i.sequence_id, i.name, i.priority, "
                        + "COALESCE(s.name, '') AS state_name, i.start_date, i.target_date, i.created_at "
                        + "FROM public.issues i "
                        + "JOIN public.projects p ON p.id = i.project_id "
                        + "LEFT JOIN public.states s ON s.id = i.state_id "
                        + "WHERE i.workspace_id = ? AND i.deleted_at IS NULL "
                        + "ORDER BY p.identifier ASC, i.sequence_id ASC",
                workspaceId);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String csvEscape(Object o) {
        String s = str(o);
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
