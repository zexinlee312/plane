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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import so.plane.domain.entity.InstanceEntity;
import so.plane.domain.repository.InstanceRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class Phase1AuthAndInstanceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:15.7-alpine")
                    .withDatabaseName("plane_phase1")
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
    @Autowired private InstanceRepository instanceRepository;

    @Test
    void fullInstanceSetupAndAuthLifecycleWorksEndToEnd() throws Exception {
        // 1. Before registration
        mockMvc.perform(get("/api/instances/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_activated").value(false))
                .andExpect(jsonPath("$.is_setup_done").value(false));

        // 2. Register an uninitialized instance (like register_instance management command)
        InstanceEntity instance = new InstanceEntity();
        instance.setInstanceId("inst-test-001");
        instance.setInstanceName("Plane");
        instance.setCurrentVersion("1.5.1");
        instance.setEdition("PLANE_COMMUNITY");
        instance.setDomain("");
        instance.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        instance.setSetupDone(false);
        instanceRepository.save(instance);

        mockMvc.perform(get("/api/instances/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instance.instance_id").value("inst-test-001"))
                .andExpect(jsonPath("$.instance.is_setup_done").value(false))
                .andExpect(jsonPath("$.config.is_self_managed").value(true));

        // 3. Reject weak password during God Mode admin sign-up (5021)
        mockMvc.perform(
                        post("/api/instances/admins/sign-up/")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("email", "admin@example.com")
                                .param("password", "Password123!")
                                .param("first_name", "Plane")
                                .param("last_name", "Admin")
                                .param("company_name", "Plane Local"))
                .andExpect(status().isFound())
                .andExpect(
                        header().string(
                                        "Location",
                                        org.hamcrest.Matchers.containsString(
                                                "error_code=5021")));

        // 4. Complete God Mode admin sign-up with strong password
        MvcResult adminSignUp =
                mockMvc.perform(
                                post("/api/instances/admins/sign-up/")
                                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                        .param("email", "admin@example.com")
                                        .param("password", "Pl@neDev!2026#Zx9")
                                        .param("first_name", "Plane")
                                        .param("last_name", "Admin")
                                        .param("company_name", "Plane Local"))
                        .andExpect(status().isFound())
                        .andExpect(
                                header().string(
                                                "Location",
                                                org.hamcrest.Matchers.endsWith("/god-mode/general/")))
                        .andReturn();

        Cookie adminCookie = extractCookie(adminSignUp, "admin-session-id");
        assertThat(adminCookie).isNotNull();

        // 5. Verify admin session & update instance configuration
        mockMvc.perform(get("/api/instances/admins/session/").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_authenticated").value(true))
                .andExpect(jsonPath("$.user.email").value("admin@example.com"));

        mockMvc.perform(
                        patch("/api/instances/configurations/")
                                .cookie(adminCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"ENABLE_SIGNUP\":\"1\"}"))
                .andExpect(status().isOk());

        // 6. CSRF token & Email check
        mockMvc.perform(get("/auth/get-csrf-token/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csrf_token").isNotEmpty());

        mockMvc.perform(
                        post("/auth/email-check/")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"admin@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existing").value(true))
                .andExpect(jsonPath("$.status").value("CREDENTIAL"));

        // 7. Sign in via /auth/sign-in/
        MvcResult appSignIn =
                mockMvc.perform(
                                post("/auth/sign-in/")
                                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                        .param("email", "admin@example.com")
                                        .param("password", "Pl@neDev!2026#Zx9"))
                        .andExpect(status().isFound())
                        .andExpect(header().string("Location", "http://localhost:3000/"))
                        .andReturn();

        Cookie appCookie = extractCookie(appSignIn, "session-id");
        assertThat(appCookie).isNotNull();

        // 8. Authenticated user endpoints
        mockMvc.perform(get("/api/users/session/").cookie(appCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_authenticated").value(true))
                .andExpect(jsonPath("$.user.email").value("admin@example.com"));

        mockMvc.perform(get("/api/users/me/").cookie(appCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.first_name").value("Plane"));

        mockMvc.perform(
                        patch("/api/users/me/")
                                .cookie(appCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"display_name\":\"Plane Java Admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.display_name").value("Plane Java Admin"));

        mockMvc.perform(get("/api/users/me/settings/").cookie(appCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.workspace.invites").value(0));

        mockMvc.perform(get("/api/users/me/instance-admin/").cookie(appCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_instance_admin").value(true));

        mockMvc.perform(
                        patch("/api/users/me/profile/")
                                .cookie(appCookie)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"is_onboarded\":true,\"language\":\"zh-CN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_onboarded").value(true))
                .andExpect(jsonPath("$.language").value("zh-CN"));

        // 9. Sign out invalidates session
        mockMvc.perform(post("/auth/sign-out/").cookie(appCookie)).andExpect(status().isFound());

        mockMvc.perform(get("/api/users/me/").cookie(appCookie))
                .andExpect(status().isUnauthorized());
    }

    private static Cookie extractCookie(MvcResult result, String name) {
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith(name + "=")) {
                String value = header.substring((name + "=").length()).split(";", 2)[0];
                return new Cookie(name, value);
            }
        }
        return null;
    }
}
