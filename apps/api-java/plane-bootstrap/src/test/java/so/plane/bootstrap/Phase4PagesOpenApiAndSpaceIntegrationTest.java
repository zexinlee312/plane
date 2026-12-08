/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import org.jooq.DSLContext;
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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class Phase4PagesOpenApiAndSpaceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:15.7-alpine")
                    .withDatabaseName("plane_phase4")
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
    @Autowired private DSLContext dsl;
    @Autowired private InstanceRepository instanceRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ProfileRepository profileRepository;
    @Autowired private DjangoPbkdf2PasswordEncoder passwordEncoder;

    @Test
    void pagesLiveCollaborationApiKeyV1AndSpacePublicBoardsWork() throws Exception {
        InstanceEntity inst = new InstanceEntity();
        inst.setInstanceId("inst-p4");
        inst.setInstanceName("Plane P4");
        inst.setCurrentVersion("1.5.1");
        inst.setEdition("PLANE_COMMUNITY");
        inst.setDomain("");
        inst.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        inst.setSetupDone(true);
        instanceRepository.save(inst);

        UserEntity u = new UserEntity();
        u.setEmail("collab@example.com");
        u.setUsername("collabuser");
        u.setFirstName("Collab");
        u.setLastName("User");
        u.setDisplayName("Collab User");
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
                                        .param("email", "collab@example.com")
                                        .param("password", "Pl@neDev!2026#Zx9"))
                        .andExpect(status().isFound())
                        .andReturn();
        Cookie cookie = extractCookie(loginRes, "session-id");

        mockMvc.perform(
                        post("/api/workspaces/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Docs\",\"slug\":\"docs\"}"))
                .andExpect(status().isCreated());

        MvcResult projRes =
                mockMvc.perform(
                                post("/api/workspaces/docs/projects/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Wiki\",\"identifier\":\"WIKI\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        // 1. Page creation + Yjs binary persistence + apps/live live-access endpoint
        MvcResult pageRes =
                mockMvc.perform(
                                post("/api/workspaces/docs/projects/" + projectId + "/pages/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Architecture Spec\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String pageId = objectMapper.readTree(pageRes.getResponse().getContentAsString()).get("id").asText();

        String yjsSample = Base64.getEncoder().encodeToString("yjs-binary-doc-v1".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(
                        patch("/api/workspaces/docs/projects/" + projectId + "/pages/" + pageId + "/description/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"description_binary\":\""
                                                + yjsSample
                                                + "\",\"description_html\":\"<h1>Spec</h1>\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description_binary").value(yjsSample));

        mockMvc.perform(get("/api/workspaces/docs/pages/" + pageId + "/live-access/").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.can_view").value(true))
                .andExpect(jsonPath("$.can_edit").value(true));

        // 2. Mint API token & call /api/v1/* with X-API-Key (no cookie!) + verify audit log
        MvcResult tokRes =
                mockMvc.perform(
                                post("/api/workspaces/docs/api-tokens/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"label\":\"CI Token\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.token").isNotEmpty())
                        .andReturn();
        String apiKey = objectMapper.readTree(tokRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(
                        post("/api/v1/workspaces/docs/projects/" + projectId + "/work-items/")
                                .header("X-API-Key", apiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Created via OpenAPI v1\",\"priority\":\"high\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sequence_id").value(1));

        Long auditCount =
                dsl.fetchOne("SELECT count(*) FROM public.api_activity_logs").into(Long.class);
        assertThat(auditCount).isGreaterThanOrEqualTo(1L);

        // 3. Publish project Deploy Board & read anonymously via /api/public/* (apps/space SSR)
        MvcResult boardRes =
                mockMvc.perform(
                                post("/api/workspaces/docs/projects/" + projectId + "/project-deploy-boards/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"is_comments_enabled\":true,\"is_votes_enabled\":true}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String anchor = objectMapper.readTree(boardRes.getResponse().getContentAsString()).get("anchor").asText();

        mockMvc.perform(get("/api/public/workspaces/docs/project-boards/" + anchor + "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.project_details.identifier").value("WIKI"));

        mockMvc.perform(get("/api/public/workspaces/docs/project-boards/" + anchor + "/issues/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_count").value(1))
                .andExpect(jsonPath("$.results[0].name").value("Created via OpenAPI v1"));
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
