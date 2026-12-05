package com.mouhin.family.tree.web.integration;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ServerHttpObservationFilter;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Prometheus 端点权限与指标产出集成测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@SpringBootTest(properties = {
        "spring.session.store-type=none",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:prometheus_endpoint_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "family-tree.platform.admin-usernames=metrics-admin",
        "family-tree.monitoring.scrape-token=metrics-test-token-0123456789abcdef0123456789abcdef"
})
@ActiveProfiles("h2")
@Transactional
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class PrometheusEndpointIntegrationTest {

    private static final long ADMIN_USER_ID = 920L;
    private static final long ORDINARY_USER_ID = 921L;
    private static final String SCRAPE_TOKEN = "metrics-test-token-0123456789abcdef0123456789abcdef";

    private final JdbcTemplate jdbcTemplate;
    private final WebApplicationContext applicationContext;
    private final FilterRegistrationBean<ServerHttpObservationFilter> observationFilter;
    private MockMvc mockMvc;

    PrometheusEndpointIntegrationTest(
            JdbcTemplate jdbcTemplate,
            WebApplicationContext applicationContext,
            @Qualifier("webMvcObservationFilter")
            FilterRegistrationBean<ServerHttpObservationFilter> observationFilter) {
        this.jdbcTemplate = jdbcTemplate;
        this.applicationContext = applicationContext;
        this.observationFilter = observationFilter;
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("INSERT INTO account (id, username, password_hash) VALUES "
                + "(920, 'metrics-admin', 'test-hash'), (921, 'metrics-user', 'test-hash')");
        mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .addFilters(observationFilter.getFilter())
                .build();
    }

    @Test
    void anonymousRequestIsRejectedWithoutMetrics() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("未登录"))
                .andExpect(content().string(not(containsString("http_server_requests"))));
    }

    @Test
    void ordinaryUserIsRejectedWithoutMetrics() throws Exception {
        mockMvc.perform(get("/actuator/prometheus").session(userSession(ORDINARY_USER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无系统管理权限"))
                .andExpect(content().string(not(containsString("http_server_requests"))));
    }

    @Test
    void platformAdminCanScrapeHttpServerMetrics() throws Exception {
        mockMvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus").session(userSession(ADMIN_USER_ID)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("http_server_requests")));
    }

    @Test
    void dedicatedBearerTokenCanScrapeWithoutSession() throws Exception {
        mockMvc.perform(get("/actuator/prometheus")
                        .header("Authorization", "Bearer " + SCRAPE_TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http_server_requests")));
    }

    @Test
    void invalidBearerTokenIsRejected() throws Exception {
        mockMvc.perform(get("/actuator/prometheus")
                        .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("http_server_requests"))));
    }

    @Test
    void sensitiveActuatorEndpointsAreNotExposed() throws Exception {
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/heapdump"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isNotFound());
    }

    private MockHttpSession userSession(long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, userId);
        return session;
    }
}
