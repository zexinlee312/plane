/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class Phase2WorkspaceAndProjectIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:15.7-alpine")
                    .withDatabaseName("plane_phase2")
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
    void workspaceProjectMetadataRbacAndAssetLifecycleWorks() throws Exception {
        // Seed initialized instance + two users (owner & guest/outsider)
        InstanceEntity inst = new InstanceEntity();
        inst.setInstanceId("inst-p2");
        inst.setInstanceName("Plane P2");
        inst.setCurrentVersion("1.5.1");
        inst.setEdition("PLANE_COMMUNITY");
        inst.setDomain("");
        inst.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        inst.setSetupDone(true);
        instanceRepository.save(inst);

        createUser("owner@example.com", "Pl@neDev!2026#Zx9");
        createUser("guest@example.com", "Pl@neDev!2026#Zx9");

        Cookie ownerCookie = signIn("owner@example.com", "Pl@neDev!2026#Zx9");
        Cookie guestCookie = signIn("guest@example.com", "Pl@neDev!2026#Zx9");

        // 1. Slug check & workspace creation
        mockMvc.perform(get("/api/workspace-slug-check/?slug=acme").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true));

        mockMvc.perform(
                        post("/api/workspaces/")
                                .cookie(ownerCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Acme Corp\",\"slug\":\"acme\",\"organization_size\":\"10-50\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("acme"))
                .andExpect(jsonPath("$.role").value(20));

        // 2. Outsider cannot access workspace (403)
        mockMvc.perform(get("/api/workspaces/acme/").cookie(guestCookie))
                .andExpect(status().isForbidden());

        // 3. Invite guest as GUEST (role=5) and accept invitation
        mockMvc.perform(
                        post("/api/workspaces/acme/invitations/")
                                .cookie(ownerCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"emails\":[{\"email\":\"guest@example.com\",\"role\":5}]}"))
                .andExpect(status().isCreated());

        MvcResult invitesRes =
                mockMvc.perform(get("/api/users/me/invitations/workspaces/").cookie(guestCookie))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].email").value("guest@example.com"))
                        .andReturn();
        String inviteId =
                objectMapper.readTree(invitesRes.getResponse().getContentAsString()).get(0).get("id").asText();

        mockMvc.perform(
                        post("/api/workspaces/acme/invitations/" + inviteId + "/join/")
                                .cookie(guestCookie))
                .andExpect(status().isOk());

        // Guest can now read workspace, but cannot create projects (requires MEMBER=15)
        mockMvc.perform(get("/api/workspaces/acme/").cookie(guestCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(5));

        mockMvc.perform(
                        post("/api/workspaces/acme/projects/")
                                .cookie(guestCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Blocked\",\"identifier\":\"BLK\"}"))
                .andExpect(status().isForbidden());

        // 4. Owner creates project -> seeds 5 default states automatically
        MvcResult projRes =
                mockMvc.perform(
                                post("/api/workspaces/acme/projects/")
                                        .cookie(ownerCookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"name\":\"Core Platform\",\"identifier\":\"CORE\",\"network\":2}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.identifier").value("CORE"))
                        .andExpect(jsonPath("$.default_state").isNotEmpty())
                        .andReturn();
        String projectId =
                objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/workspaces/acme/projects/" + projectId + "/states/").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        // 5. Labels, Estimates, Favorites, Stickies
        mockMvc.perform(
                        post("/api/workspaces/acme/projects/" + projectId + "/labels/")
                                .cookie(ownerCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"backend\",\"color\":\"#2563eb\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("backend"));

        mockMvc.perform(
                        post("/api/workspaces/acme/projects/" + projectId + "/estimates/")
                                .cookie(ownerCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Fibonacci\",\"type\":\"points\",\"points\":[{\"key\":0,\"value\":\"1\"},{\"key\":1,\"value\":\"2\"},{\"key\":2,\"value\":\"3\"}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.points.length()").value(3));

        MvcResult stickyRes =
                mockMvc.perform(
                                post("/api/workspaces/acme/stickies/")
                                        .cookie(ownerCookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Java note\",\"description_html\":\"<p>Hello</p>\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String stickyId =
                objectMapper.readTree(stickyRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        patch("/api/workspaces/acme/stickies/" + stickyId + "/")
                                .cookie(ownerCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Updated note\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated note"));

        // 6. Asset presigned URL & inline MIME safety (SVG forced to attachment)
        MvcResult svgRes =
                mockMvc.perform(
                                post("/api/assets/v2/workspaces/acme/projects/" + projectId + "/")
                                        .cookie(ownerCookie)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"xss.svg\",\"type\":\"image/svg+xml\",\"size\":1024}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.upload_data.url").isNotEmpty())
                        .andReturn();
        JsonNode svgJson = objectMapper.readTree(svgRes.getResponse().getContentAsString());
        String svgId = svgJson.get("asset_id").asText();

        mockMvc.perform(
                        get("/api/assets/v2/workspaces/acme/projects/" + projectId + "/" + svgId + "/?disposition=inline")
                                .cookie(ownerCookie))
                .andExpect(status().isFound())
                .andExpect(
                        header().string(
                                        "Location",
                                        Matchers.containsString("response-content-disposition=attachment")));

        // Clean soft-delete project
        mockMvc.perform(delete("/api/workspaces/acme/projects/" + projectId + "/").cookie(ownerCookie))
                .andExpect(status().isNoContent());
        assertThat(projectId).isNotBlank();
    }

    private void createUser(String email, String password) {
        UserEntity u = new UserEntity();
        u.setEmail(email);
        u.setUsername(email.replaceAll("[^a-z0-9]", ""));
        u.setFirstName("Test");
        u.setLastName("User");
        u.setDisplayName(email);
        u.setPassword(passwordEncoder.encode(password));
        u.setActive(true);
        u = userRepository.save(u);

        ProfileEntity p = new ProfileEntity();
        p.setUserId(u.getId());
        profileRepository.save(p);
    }

    private Cookie signIn(String email, String password) throws Exception {
        MvcResult res =
                mockMvc.perform(
                                post("/auth/sign-in/")
                                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                        .param("email", email)
                                        .param("password", password))
                        .andExpect(status().isFound())
                        .andReturn();
        for (String h : res.getResponse().getHeaders("Set-Cookie")) {
            if (h.startsWith("session-id=")) {
                return new Cookie("session-id", h.substring("session-id=".length()).split(";", 2)[0]);
            }
        }
        throw new AssertionError("Missing session-id cookie");
    }
}
