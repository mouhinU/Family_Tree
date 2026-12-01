package com.mouhin.family.tree.web.filter;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.session.web.http.SessionRepositoryFilter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;

/**
 * 在 Spring Session 写回后释放同一会话的写锁。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class SessionWriteReleaseFilter implements Filter {

    private final StringRedisTemplate redisTemplate;
    private final SessionWriteLockMetrics metrics;

    public SessionWriteReleaseFilter(StringRedisTemplate redisTemplate, SessionWriteLockMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        try {
            chain.doFilter(request, response);
        } finally {
            SessionWriteGateFilter.releaseLock((HttpServletRequest) request, redisTemplate, metrics);
        }
    }

    public static int order() {
        return SessionRepositoryFilter.DEFAULT_ORDER - 10;
    }
}
