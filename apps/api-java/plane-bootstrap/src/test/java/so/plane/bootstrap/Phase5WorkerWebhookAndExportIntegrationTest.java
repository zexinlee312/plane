/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import so.plane.auth.password.DjangoPbkdf2PasswordEncoder;
import so.plane.domain.entity.InstanceEntity;
import so.plane.domain.entity.ProfileEntity;
import so.plane.domain.entity.UserEntity;
import so.plane.domain.repository.InstanceRepository;
import so.plane.domain.repository.ProfileRepository;
import so.plane.domain.repository.UserRepository;
import so.plane.worker.jobs.ScheduledMaintenanceJobs;
import so.plane.worker.service.WebhookDeliveryService;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class Phase5WorkerWebhookAndExportIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:15.7-alpine")
                    .withDatabaseName("plane_phase5")
                    .withUsername("plane")
                    .withPassword("plane");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("plane.worker.scheduling-enabled", () -> "false");
        registry.add("management.health.rabbit.enabled", () -> "false");
        registry.add("management.health.redis.enabled", () -> "false");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private InstanceRepository instanceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProfileRepository profileRepository;
    @Autowired private DjangoPbkdf2PasswordEncoder passwordEncoder;
    @Autowired private ScheduledMaintenanceJobs maintenanceJobs;

    @Test
    void webhooksSsrfExportCsvXlsxAndScheduledJobsWork() throws Exception {
        InstanceEntity inst = new InstanceEntity();
        inst.setInstanceId("inst-p5");
        inst.setInstanceName("Plane P5");
        inst.setCurrentVersion("1.5.1");
        inst.setEdition("PLANE_COMMUNITY");
        inst.setDomain("");
        inst.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        inst.setSetupDone(true);
        instanceRepository.save(inst);

        UserEntity u = new UserEntity();
        u.setEmail("ops@example.com");
        u.setUsername("opsuser");
        u.setFirstName("Ops");
        u.setLastName("User");
        u.setDisplayName("Ops User");
        u.setPassword(passwordEncoder.encode("Pl@neDev!2026#Zx9"));
        u.setActive(true);
        u = userRepository.save(u);
        ProfileEntity p = new ProfileEntity();
        p.setUserId(u.getId());
        profileRepository.save(p);

        MvcResult loginRes =
                mockMvc.perform(
                                post("/auth/sign-in/")
                                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                        .param("email", "ops@example.com")
                                        .param("password", "Pl@neDev!2026#Zx9"))
                        .andExpect(status().isFound())
                        .andReturn();
        Cookie cookie = extractCookie(loginRes, "session-id");

        mockMvc.perform(
                        post("/api/workspaces/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ops\",\"slug\":\"ops\"}"))
                .andExpect(status().isCreated());

        MvcResult projRes =
                mockMvc.perform(
                                post("/api/workspaces/ops/projects/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Infra\",\"identifier\":\"INF\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        post("/api/workspaces/ops/projects/" + projectId + "/issues/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Exportable work item\",\"priority\":\"high\"}"))
                .andExpect(status().isCreated());

        // 1. Webhook SSRF protection rejects private/loopback/metadata IPs
        mockMvc.perform(
                        post("/api/workspaces/ops/webhooks/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"url\":\"http://127.0.0.1:8000/internal\",\"issue\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        post("/api/workspaces/ops/webhooks/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"url\":\"http://169.254.169.254/latest/meta-data/\",\"issue\":true}"))
                .andExpect(status().isBadRequest());

        // 2. HMAC-SHA256 signature verification
        String sig = WebhookDeliveryService.computeHmacSha256("secret", "{\"event\":\"issue\"}");
        assertThat(sig).hasSize(64);

        // 3. CSV Export
        MvcResult csvRes =
                mockMvc.perform(
                                post("/api/workspaces/ops/export-issues/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"provider\":\"csv\",\"project_id\":\"" + projectId + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Content-Disposition", Matchers.containsString(".csv")))
                        .andReturn();
        String csvText = new String(csvRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csvText).contains("Exportable work item").contains("INF");

        // 4. XLSX Export via Apache POI
        MvcResult xlsxRes =
                mockMvc.perform(
                                post("/api/workspaces/ops/export-issues/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"provider\":\"xlsx\",\"project_id\":\"" + projectId + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Content-Disposition", Matchers.containsString(".xlsx")))
                        .andReturn();
        try (XSSFWorkbook wb =
                new XSSFWorkbook(new ByteArrayInputStream(xlsxRes.getResponse().getContentAsByteArray()))) {
            assertThat(wb.getSheetAt(0).getRow(1).getCell(3).getStringCellValue())
                    .isEqualTo("Exportable work item");
        }

        // 5. Scheduled maintenance jobs execute cleanly against PostgreSQL
        assertThat(maintenanceJobs.unsnoozeExpiredIntakeIssues()).isGreaterThanOrEqualTo(0);
        assertThat(maintenanceJobs.cleanupExpiredSessions()).isGreaterThanOrEqualTo(0);
        assertThat(maintenanceJobs.cleanupUnuploadedFileAssets()).isGreaterThanOrEqualTo(0);
        assertThat(maintenanceJobs.cleanupApiActivityLogs()).isGreaterThanOrEqualTo(0);
        assertThat(maintenanceJobs.cleanupWebhookLogs()).isGreaterThanOrEqualTo(0);
        assertThat(maintenanceJobs.hardDeleteSoftDeletedRecords()).isGreaterThanOrEqualTo(0);
    }

    private static Cookie extractCookie(MvcResult result, String name) {
        for (String h : result.getResponse().getHeaders("Set-Cookie")) {
            if (h.startsWith(name + "=")) {
                return new Cookie(name, h.substring((name + "=").length()).split(";", 2)[0]);
            }
        }
        throw new AssertionError("Missing cookie " + name);
    }
}
