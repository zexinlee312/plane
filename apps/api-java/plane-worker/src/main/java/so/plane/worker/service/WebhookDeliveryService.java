/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.worker.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import so.plane.common.security.SsrfGuard;
import so.plane.domain.entity.WebhookEntity;

/**
 * Outbound webhook dispatcher with HMAC-SHA256 signing, SSRF validation before dispatch, and
 * persistent delivery logging in {@code public.webhook_logs}.
 */
@Service
public class WebhookDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryService.class);

    private final SsrfGuard ssrfGuard;
    private final DSLContext dsl;
    private final HttpClient httpClient;

    public WebhookDeliveryService(SsrfGuard ssrfGuard, DSLContext dsl) {
        this.ssrfGuard = ssrfGuard;
        this.dsl = dsl;
        this.httpClient =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
    }

    public int deliver(WebhookEntity webhook, String eventType, String payloadJson) {
        ssrfGuard.validateUrl(webhook.getUrl());
        String signature = computeHmacSha256(webhook.getSecretKey(), payloadJson);
        int statusCode = 0;
        String responseBody = "";
        try {
            HttpRequest request =
                    HttpRequest.newBuilder()
                            .uri(URI.create(webhook.getUrl()))
                            .timeout(Duration.ofSeconds(10))
                            .header("Content-Type", "application/json")
                            .header("X-Plane-Event", eventType)
                            .header("X-Plane-Signature-256", signature)
                            .POST(HttpRequest.BodyPublishers.ofString(payloadJson))
                            .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            statusCode = response.statusCode();
            responseBody =
                    response.body() != null && response.body().length() > 4000
                            ? response.body().substring(0, 4000)
                            : (response.body() != null ? response.body() : "");
        } catch (Exception e) {
            log.warn("Webhook delivery failed for {}: {}", webhook.getId(), e.getMessage());
            responseBody = e.getMessage() != null ? e.getMessage() : "Delivery error";
        }

        dsl.execute(
                "INSERT INTO public.webhook_logs "
                        + "(id, created_at, updated_at, workspace_id, webhook, event_type, request_method, "
                        + "request_body, response_status, response_body, retry_count) "
                        + "VALUES (?, NOW(), NOW(), ?, ?, ?, 'POST', ?, ?, ?, 0)",
                UUID.randomUUID(),
                webhook.getWorkspaceId(),
                webhook.getId(),
                eventType,
                payloadJson,
                String.valueOf(statusCode),
                responseBody);
        return statusCode;
    }

    public static String computeHmacSha256(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(
                    new SecretKeySpec(
                            secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 calculation failed", e);
        }
    }
}
