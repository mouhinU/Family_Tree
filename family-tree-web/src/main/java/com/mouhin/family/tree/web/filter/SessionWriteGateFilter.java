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
import java.util.concurrent.TimeUnit;

/**
 * 串行化同一会话的写请求，确保登出返回后不会有已通过认证的在途写请求继续执行。
 *
 * <p>只读方法一律放行。{@code GET /api/auth/me} 过去会按 account.current_family_id 覆写会话家族，
 * 需要与写请求互斥；现改为仅在会话家族缺失或已失效时纠偏，正常请求不动会话属性，
 * Spring Session 因无变更也不会回写，故不再占用闸门。</p>
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class SessionWriteGateFilter implements Filter {

    private static final Logger logger = LoggerFactory.getLogger(SessionWriteGateFilter.class);
    private static final int FILTER_ORDER = 3;
    private static final Duration WRITE_LEASE = Duration.ofMinutes(30);
    private static final String LOCK_SESSION_ID_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".sessionId";
    private static final String LOCK_OWNER_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".owner";
    private static final String LOCK_REQUEST_ATTRIBUTE = SessionWriteGateFilter.class.getName() + ".request";
    /** 冲突响应透出的锁剩余秒数：前端据此区分"马上就好，排队重试"与"确有长操作在跑" */
    private static final String LOCK_REMAINING_HEADER = "X-Session-Lock-Remaining";
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end return 0",
            Long.class);
    private static final JsonMapper OBJECT_MAPPER = JsonMapper.builder().build();

    private final StringRedisTemplate redisTemplate;
    private final SessionWriteLockMetrics metrics;

    public SessionWriteGateFilter(StringRedisTemplate redisTemplate, SessionWriteLockMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        String method = httpRequest.getMethod();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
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
            reject(httpResponse, key);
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

    static void releaseLock(HttpServletRequest request, StringRedisTemplate redisTemplate,
                            SessionWriteLockMetrics metrics) {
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
            metrics.recordRetainedLock();
            return;
        }
        String key = "session:write:" + sessionId;
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(key), (String) owner);
        } catch (RuntimeException e) {
            logger.warn("Failed to release session write lock for sessionId: {}", sessionId, e);
        }
    }

    private void reject(HttpServletResponse response, String key) throws IOException {
        metrics.recordConflict();
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        response.setHeader(LOCK_REMAINING_HEADER, String.valueOf(remainingSeconds(key)));
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(
                Result.fail(409, "另一请求处理中，请稍后重试")));
    }

    /**
     * 读取当前持锁请求的剩余租约秒数。
     *
     * <p>读失败或键已消失一律按 0 返回：冲突响应本身不能因为取 TTL 再失败一次。</p>
     *
     * @param key 会话写锁键
     * @return 剩余秒数，最小 0
     */
    private long remainingSeconds(String key) {
        try {
            Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            return ttl == null || ttl < 0L ? 0L : ttl;
        } catch (RuntimeException e) {
            logger.warn("Failed to read session write lock TTL for key: {}", key, e);
            return 0L;
        }
    }
}
