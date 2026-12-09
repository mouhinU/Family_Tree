package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.web.filter.OperatorAuditContextFilter;
import com.mouhin.family.tree.web.filter.SessionWriteGateFilter;
import com.mouhin.family.tree.web.filter.SessionWriteLockMetrics;
import com.mouhin.family.tree.web.filter.SessionWriteReleaseFilter;
import com.mouhin.family.tree.web.interceptor.FamilyStatusInterceptor;
import com.mouhin.family.tree.web.interceptor.LoginInterceptor;
import com.mouhin.family.tree.web.interceptor.RateLimitInterceptor;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Web 过滤器注册测试
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class WebMvcConfigTest {

    @Test
    void sessionWriteReleaseFilterWrapsSessionPersistenceAndGate() {
        WebMvcConfig config = new WebMvcConfig(mock(LoginInterceptor.class),
                mock(RateLimitInterceptor.class), mock(FamilyStatusInterceptor.class));
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        SessionWriteLockMetrics metrics = new SessionWriteLockMetrics(redisTemplate, new SimpleMeterRegistry());

        FilterRegistrationBean<SessionWriteReleaseFilter> release =
                config.sessionWriteReleaseFilter(redisTemplate, metrics);
        FilterRegistrationBean<SessionWriteGateFilter> gate = config.sessionWriteGateFilter(redisTemplate, metrics);

        assertEquals(Set.of("/api/*"), release.getUrlPatterns());
        assertEquals(Set.of("/api/*"), gate.getUrlPatterns());
        assertTrue(release.getOrder() < SessionRepositoryFilter.DEFAULT_ORDER);
        assertTrue(SessionRepositoryFilter.DEFAULT_ORDER < gate.getOrder());
    }

    @Test
    void operatorAuditContextFilterRunsInsideSessionAndWriteGate() {
        WebMvcConfig config = new WebMvcConfig(mock(LoginInterceptor.class),
                mock(RateLimitInterceptor.class), mock(FamilyStatusInterceptor.class));

        FilterRegistrationBean<OperatorAuditContextFilter> audit = config.operatorAuditContextFilter();

        assertEquals(Set.of("/*"), audit.getUrlPatterns(), "页面与接口都可能写库，操作人绑定须覆盖全部路径");
        assertEquals(OperatorAuditContextFilter.order(), audit.getOrder());
        assertTrue(SessionRepositoryFilter.DEFAULT_ORDER < audit.getOrder(),
                "顺序大于 Spring Session 的包装过滤器，此处才读得到已就绪的会话");
        assertTrue(SessionWriteGateFilter.order() < audit.getOrder(),
                "被 CSRF 与会话写闸门拒绝的请求不应占用绑定");
    }
}
