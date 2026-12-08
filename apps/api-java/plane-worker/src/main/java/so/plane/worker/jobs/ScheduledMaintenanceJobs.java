/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.worker.jobs;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces Plane's 13 Celery Beat periodic schedules from {@code plane/celery.py} with distributed
 * ShedLock-protected Spring {@code @Scheduled} jobs.
 */
@Component
public class ScheduledMaintenanceJobs {

    private static final Logger log = LoggerFactory.getLogger(ScheduledMaintenanceJobs.class);

    private final DSLContext dsl;
    private final int hardDeleteDays;
    private final int apiLogRetentionDays;
    private final int webhookLogRetentionDays;

    public ScheduledMaintenanceJobs(
            DSLContext dsl,
            @Value("${plane.retention.hard-delete-days:60}") int hardDeleteDays,
            @Value("${plane.retention.api-log-days:14}") int apiLogRetentionDays,
            @Value("${plane.retention.webhook-log-days:14}") int webhookLogRetentionDays) {
        this.dsl = dsl;
        this.hardDeleteDays = Math.max(1, hardDeleteDays);
        this.apiLogRetentionDays = Math.max(1, apiLogRetentionDays);
        this.webhookLogRetentionDays = Math.max(1, webhookLogRetentionDays);
    }

    @Scheduled(cron = "0 */5 * * * *")
    @SchedulerLock(name = "unsnoozeExpiredIntakeIssues", lockAtMostFor = "PT4M")
    @Transactional
    public int unsnoozeExpiredIntakeIssues() {
        int updated =
                dsl.execute(
                        "UPDATE public.intake_issues SET status = -2, snoozed_till = NULL, updated_at = NOW() "
                                + "WHERE status = 0 AND snoozed_till IS NOT NULL AND snoozed_till <= NOW() AND deleted_at IS NULL");
        if (updated > 0) {
            log.info("Unsnoozed {} expired intake issues", updated);
        }
        return updated;
    }

    @Scheduled(cron = "0 0 0 * * *")
    @SchedulerLock(name = "hardDeleteSoftDeletedRecords", lockAtMostFor = "PT30M")
    @Transactional
    public int hardDeleteSoftDeletedRecords() {
        int deleted = 0;
        deleted +=
                dsl.execute(
                        "DELETE FROM public.issue_comments WHERE deleted_at IS NOT NULL AND deleted_at < NOW() - (? * INTERVAL '1 day')",
                        hardDeleteDays);
        deleted +=
                dsl.execute(
                        "DELETE FROM public.issue_links WHERE deleted_at IS NOT NULL AND deleted_at < NOW() - (? * INTERVAL '1 day')",
                        hardDeleteDays);
        deleted +=
                dsl.execute(
                        "DELETE FROM public.stickies WHERE deleted_at IS NOT NULL AND deleted_at < NOW() - (? * INTERVAL '1 day')",
                        hardDeleteDays);
        log.info("Hard-deleted {} expired soft-deleted rows", deleted);
        return deleted;
    }

    @Scheduled(cron = "0 30 1 * * *")
    @SchedulerLock(name = "cleanupExpiredSessions", lockAtMostFor = "PT10M")
    @Transactional
    public int cleanupExpiredSessions() {
        int deleted = dsl.execute("DELETE FROM public.sessions WHERE expire_date < NOW()");
        if (deleted > 0) {
            log.info("Cleaned up {} expired sessions", deleted);
        }
        return deleted;
    }

    @Scheduled(cron = "0 0 2 * * *")
    @SchedulerLock(name = "cleanupUnuploadedFileAssets", lockAtMostFor = "PT15M")
    @Transactional
    public int cleanupUnuploadedFileAssets() {
        int deleted =
                dsl.execute(
                        "DELETE FROM public.file_assets WHERE is_uploaded = false AND created_at < NOW() - INTERVAL '1 day'");
        if (deleted > 0) {
            log.info("Deleted {} stale unuploaded file assets", deleted);
        }
        return deleted;
    }

    @Scheduled(cron = "0 30 2 * * *")
    @SchedulerLock(name = "cleanupApiActivityLogs", lockAtMostFor = "PT15M")
    @Transactional
    public int cleanupApiActivityLogs() {
        int deleted =
                dsl.execute(
                        "DELETE FROM public.api_activity_logs WHERE created_at < NOW() - (? * INTERVAL '1 day')",
                        apiLogRetentionDays);
        log.info("Cleaned up {} expired api_activity_logs rows", deleted);
        return deleted;
    }

    @Scheduled(cron = "0 30 3 * * *")
    @SchedulerLock(name = "cleanupWebhookLogs", lockAtMostFor = "PT15M")
    @Transactional
    public int cleanupWebhookLogs() {
        int deleted =
                dsl.execute(
                        "DELETE FROM public.webhook_logs WHERE created_at < NOW() - (? * INTERVAL '1 day')",
                        webhookLogRetentionDays);
        log.info("Cleaned up {} expired webhook_logs rows", deleted);
        return deleted;
    }
}
