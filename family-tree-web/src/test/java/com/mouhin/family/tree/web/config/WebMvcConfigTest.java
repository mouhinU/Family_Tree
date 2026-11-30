package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.web.filter.SessionWriteGateFilter;
import com.mouhin.family.tree.web.filter.SessionWriteReleaseFilter;
import com.mouhin.family.tree.web.interceptor.FamilyStatusInterceptor;
import com.mouhin.family.tree.web.interceptor.LoginInterceptor;
import com.mouhin.family.tree.web.interceptor.RateLimitInterceptor;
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

        FilterRegistrationBean<SessionWriteReleaseFilter> release =
                config.sessionWriteReleaseFilter(redisTemplate);
        FilterRegistrationBean<SessionWriteGateFilter> gate = config.sessionWriteGateFilter(redisTemplate);

        assertEquals(Set.of("/api/*"), release.getUrlPatterns());
        assertEquals(Set.of("/api/*"), gate.getUrlPatterns());
        assertTrue(release.getOrder() < SessionRepositoryFilter.DEFAULT_ORDER);
        assertTrue(SessionRepositoryFilter.DEFAULT_ORDER < gate.getOrder());
    }
}
