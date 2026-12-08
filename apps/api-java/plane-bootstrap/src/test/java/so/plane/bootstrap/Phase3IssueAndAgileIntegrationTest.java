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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
class Phase3IssueAndAgileIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:15.7-alpine")
                    .withDatabaseName("plane_phase3")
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

    @Test
    void issuesFiltersActivitiesCyclesModulesViewsSearchAndAnalyticsWork() throws Exception {
        InstanceEntity inst = new InstanceEntity();
        inst.setInstanceId("inst-p3");
        inst.setInstanceName("Plane P3");
        inst.setCurrentVersion("1.5.1");
        inst.setEdition("PLANE_COMMUNITY");
        inst.setDomain("");
        inst.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        inst.setSetupDone(true);
        instanceRepository.save(inst);

        UserEntity u = new UserEntity();
        u.setEmail("dev@example.com");
        u.setUsername("devuser");
        u.setFirstName("Dev");
        u.setLastName("Lead");
        u.setDisplayName("Dev Lead");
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
                                        .param("email", "dev@example.com")
                                        .param("password", "Pl@neDev!2026#Zx9"))
                        .andExpect(status().isFound())
                        .andReturn();
        Cookie cookie = extractCookie(loginRes, "session-id");

        // Workspace + Project + Label
        mockMvc.perform(
                        post("/api/workspaces/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Eng\",\"slug\":\"eng\"}"))
                .andExpect(status().isCreated());

        MvcResult projRes =
                mockMvc.perform(
                                post("/api/workspaces/eng/projects/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"API\",\"identifier\":\"API\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult labelRes =
                mockMvc.perform(
                                post("/api/workspaces/eng/projects/" + projectId + "/labels/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"java\",\"color\":\"#e11d48\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String labelId = objectMapper.readTree(labelRes.getResponse().getContentAsString()).get("id").asText();

        // 1. Create two issues -> verify auto-increment sequence_id 1 & 2, assignees & labels
        MvcResult i1Res =
                mockMvc.perform(
                                post("/api/workspaces/eng/projects/" + projectId + "/issues/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"Port auth module\",\"priority\":\"high\",\"description_html\":\"<p>Spring Security</p>\",\"assignee_ids\":[\""
                                                        + u.getId()
                                                        + "\"],\"label_ids\":[\""
                                                        + labelId
                                                        + "\"]}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.sequence_id").value(1))
                        .andExpect(jsonPath("$.assignee_ids[0]").value(u.getId().toString()))
                        .andExpect(jsonPath("$.label_ids[0]").value(labelId))
                        .andReturn();
        String issue1Id = objectMapper.readTree(i1Res.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/issues/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Write jOOQ filters\",\"priority\":\"urgent\",\"parent\":\"" + issue1Id + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sequence_id").value(2));

        // 2. Dynamic jOOQ filters (priority, labels, search, sub-issues)
        mockMvc.perform(
                        get("/api/workspaces/eng/projects/" + projectId + "/issues/?priority=urgent")
                                .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_count").value(1))
                .andExpect(jsonPath("$.results[0].name").value("Write jOOQ filters"));

        mockMvc.perform(
                        get("/api/workspaces/eng/projects/" + projectId + "/issues/?labels=" + labelId)
                                .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_count").value(1))
                .andExpect(jsonPath("$.results[0].id").value(issue1Id));

        mockMvc.perform(
                        get("/api/workspaces/eng/projects/" + projectId + "/issues/" + issue1Id + "/sub-issues/")
                                .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub_issues.length()").value(1));

        // 3. Patch issue + Comments + Links + Activity history
        mockMvc.perform(
                        patch("/api/workspaces/eng/projects/" + projectId + "/issues/" + issue1Id + "/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"priority\":\"medium\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("medium"));

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/issues/" + issue1Id + "/comments/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"comment_html\":\"<p>Looks solid!</p>\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comment_stripped").value("Looks solid!"));

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/issues/" + issue1Id + "/issue-links/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"PR\",\"url\":\"https://github.com/makeplane/plane\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/workspaces/eng/projects/" + projectId + "/issues/" + issue1Id + "/history/")
                                .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 4. Cycles, Modules, Views, Search, Analytics
        MvcResult cycleRes =
                mockMvc.perform(
                                post("/api/workspaces/eng/projects/" + projectId + "/cycles/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Sprint 1\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String cycleId = objectMapper.readTree(cycleRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/cycles/" + cycleId + "/cycle-issues/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"issues\":[\"" + issue1Id + "\"]}"))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/workspaces/eng/projects/" + projectId + "/issues/?cycle=" + cycleId)
                                .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_count").value(1));

        MvcResult modRes =
                mockMvc.perform(
                                post("/api/workspaces/eng/projects/" + projectId + "/modules/")
                                        .cookie(cookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Java Migration\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String modId = objectMapper.readTree(modRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/modules/" + modId + "/module-issues/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"issues\":[\"" + issue1Id + "\"]}"))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/api/workspaces/eng/projects/" + projectId + "/views/")
                                .cookie(cookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Urgent Issues\",\"filters\":{\"priority\":[\"urgent\"]}}"))
                        .andExpect(status().isCreated());

        mockMvc.perform(get("/api/workspaces/eng/search/?search=jOOQ").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.issue.length()").value(1));

        MvcResult analytics =
                mockMvc.perform(get("/api/workspaces/eng/analytics/?x_axis=priority").cookie(cookie))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.total").value(2))
                        .andReturn();
        JsonNode dist = objectMapper.readTree(analytics.getResponse().getContentAsString()).get("distribution");
        assertThat(dist.get("urgent").asLong()).isEqualTo(1L);
        assertThat(dist.get("medium").asLong()).isEqualTo(1L);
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
