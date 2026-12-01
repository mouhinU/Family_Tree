package com.mouhin.family.tree.web.filter;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.result.Result;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * 串行化同一会话的写请求，确保登出返回后不会有已通过认证的在途写请求继续执行。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class SessionWriteGateFilter implements Filter {

    private static final Logger logger = LoggerFactory.getLogger(SessionWriteGateFilter.class);
    private static final int FILTER_ORDER = 3;
    private static final Duration WRITE_LEASE = Duration.ofMinutes(30);
    private static final String AUTH_ME_PATH = "/api/auth/me";
    private static final String LOCK_SESSION_ID_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".sessionId";
    private static final String LOCK_OWNER_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".owner";
    private static final String LOCK_REQUEST_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".request";
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end return 0",
            Long.class);
    private static final JsonMapper OBJECT_MAPPER = JsonMapper.builder().build();

    private final StringRedisTemplate redisTemplate;

    public SessionWriteGateFilter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        String method = httpRequest.getMethod();
        if (("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method))
                && !AUTH_ME_PATH.equals(httpRequest.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }
        HttpSession session = httpRequest.getSession(false);
        if (session == null || session.getAttribute(FamilyTreeConsts.SESSION_USER_ID) == null) {
            chain.doFilter(request, response);
            return;
        }

        String sessionId = session.getId();
        String key = "session:write:" + sessionId;
        String owner = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, owner, WRITE_LEASE))) {
            reject(httpResponse);
            return;
        }
        httpRequest.setAttribute(LOCK_SESSION_ID_ATTRIBUTE, sessionId);
        httpRequest.setAttribute(LOCK_OWNER_ATTRIBUTE, owner);
        httpRequest.setAttribute(LOCK_REQUEST_ATTRIBUTE, httpRequest);
        chain.doFilter(request, response);
    }

    public static int order() {
        return FILTER_ORDER;
    }

    static void releaseLock(HttpServletRequest request, StringRedisTemplate redisTemplate) {
        Object sessionId = request.getAttribute(LOCK_SESSION_ID_ATTRIBUTE);
        Object owner = request.getAttribute(LOCK_OWNER_ATTRIBUTE);
        Object gatedRequest = request.getAttribute(LOCK_REQUEST_ATTRIBUTE);
        request.removeAttribute(LOCK_SESSION_ID_ATTRIBUTE);
        request.removeAttribute(LOCK_OWNER_ATTRIBUTE);
        request.removeAttribute(LOCK_REQUEST_ATTRIBUTE);
        if (sessionId == null || owner == null) {
            return;
        }
        // 会话失效或登录换会话后，旧锁必须保留到租约到期。
        // 判定必须用闸门当时收到的请求：Spring Session 只在 SessionRepositoryFilter 包装后的请求上暴露会话，
        // 而本方法由包装之外的释放过滤器调用，直接用它拿到的原始请求会恒得 null，把每个正常写请求的锁泄漏满租约。
        HttpServletRequest gated = gatedRequest instanceof HttpServletRequest
                ? (HttpServletRequest) gatedRequest : request;
        HttpSession currentSession = gated.getSession(false);
        if (currentSession == null || !sessionId.equals(currentSession.getId())) {
            return;
        }
        String key = "session:write:" + sessionId;
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(key), (String) owner);
        } catch (RuntimeException e) {
            logger.warn("Failed to release session write lock for sessionId: {}", sessionId, e);
        }
    }

    private void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(
                Result.fail(409, "另一请求处理中，请稍后重试")));
    }
}
