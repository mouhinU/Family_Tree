package com.mouhin.family.tree.web.filter;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 会话写屏障过滤器测试
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class SessionWriteGateFilterTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private SessionWriteGateFilter filter;
    private SessionWriteReleaseFilter releaseFilter;
    private SessionWriteLockMetrics metrics;
    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        meterRegistry = new SimpleMeterRegistry();
        metrics = new SessionWriteLockMetrics(redisTemplate, meterRegistry);
        filter = new SessionWriteGateFilter(redisTemplate, metrics);
        releaseFilter = new SessionWriteReleaseFilter(redisTemplate, metrics);
    }

    @Test
    void serializesAuthenticatedWrites() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(writeRequest(), new MockHttpServletResponse(), (req, res) -> {});

        verify(valueOperations).setIfAbsent(anyString(), anyString(), any(Duration.class));
        verify(redisTemplate).execute(any(), any(List.class), any());
    }

    @Test
    void rejectsConcurrentWriteWithConflict() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire(anyString(), any(TimeUnit.class))).thenReturn(12L);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] invoked = {false};

        execute(writeRequest(), response, (req, res) -> invoked[0] = true);

        assertEquals(409, response.getStatus());
        assertEquals("12", response.getHeader("X-Session-Lock-Remaining"));
        assertTrue(response.getContentAsString().contains("另一请求处理中"));
        assertFalse(invoked[0]);
        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void conflictResponseStillCarriesZeroTtlWhenRedisTtlReadFails() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire(anyString(), any(TimeUnit.class)))
                .thenThrow(new IllegalStateException("redis unavailable"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        execute(writeRequest(), response, (req, res) -> {});

        assertEquals(409, response.getStatus());
        assertEquals("0", response.getHeader("X-Session-Lock-Remaining"));
    }

    @Test
    void absentLockKeyReportsZeroRemaining() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire(anyString(), any(TimeUnit.class))).thenReturn(-2L);
        MockHttpServletResponse response = new MockHttpServletResponse();

        execute(writeRequest(), response, (req, res) -> {});

        assertEquals("0", response.getHeader("X-Session-Lock-Remaining"));
    }

    @Test
    void rejectedWriteCountsLockConflictMetric() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire(anyString(), any(TimeUnit.class))).thenReturn(7L);

        execute(writeRequest(), new MockHttpServletResponse(), (req, res) -> {});

        assertEquals(1.0, meterRegistry.get("ft.session.write.lock.conflicts").counter().count());
        assertEquals(0.0, meterRegistry.get("ft.session.write.lock.retained").counter().count());
    }

    @Test
    void retainedLockCountsRetentionMetric() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(logoutRequest(), new MockHttpServletResponse(), (req, res) ->
                ((MockHttpServletRequest) req).getSession(false).invalidate());

        assertEquals(1.0, meterRegistry.get("ft.session.write.lock.retained").counter().count());
        assertEquals(0.0, meterRegistry.get("ft.session.write.lock.conflicts").counter().count());
    }

    @Test
    void releasedLockCountsNeitherMetric() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(writeRequest(), new MockHttpServletResponse(), (req, res) -> {});

        assertEquals(0.0, meterRegistry.get("ft.session.write.lock.retained").counter().count());
        assertEquals(0.0, meterRegistry.get("ft.session.write.lock.conflicts").counter().count());
    }

    @Test
    void lockStatsGaugeScansKeysAndMaxTtl() {
        Cursor<String> cursor = lockCursor("session:write:a", "session:write:b");
        when(redisTemplate.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(redisTemplate.getExpire("session:write:a", TimeUnit.SECONDS)).thenReturn(30L);
        when(redisTemplate.getExpire("session:write:b", TimeUnit.SECONDS)).thenReturn(1_780L);

        assertEquals(2.0, metrics.lockKeyCount());
        assertEquals(1_780.0, metrics.lockMaxTtlSeconds());
    }

    @Test
    void lockStatsGaugeSurvivesRedisFailure() {
        when(redisTemplate.scan(any(ScanOptions.class))).thenThrow(new IllegalStateException("redis unavailable"));

        assertEquals(0.0, metrics.lockKeyCount());
        assertEquals(0.0, metrics.lockMaxTtlSeconds());
    }

    @Test
    void releasesOwnedLockWhenChainThrows() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> execute(writeRequest(), new MockHttpServletResponse(),
                (req, res) -> {
                    throw new IllegalStateException("failure");
                }));

        verify(redisTemplate).execute(any(), any(List.class), any());
    }

    @Test
    void retainsLockAfterLogoutInvalidatesSession() throws Exception {
        MockHttpServletRequest request = logoutRequest();
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(request, new MockHttpServletResponse(), (req, res) ->
                ((MockHttpServletRequest) req).getSession(false).invalidate());

        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void retainsOldLockWhenLoginReplacesSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpSession oldSession = new MockHttpSession();
        oldSession.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        request.setSession(oldSession);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(request, new MockHttpServletResponse(), (req, res) -> {
            MockHttpServletRequest httpRequest = (MockHttpServletRequest) req;
            httpRequest.getSession(false).invalidate();
            MockHttpSession newSession = new MockHttpSession();
            newSession.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 2L);
            httpRequest.setSession(newSession);
        });

        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void lockReleaseFailureDoesNotOverrideSuccessfulWrite() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(redisTemplate.execute(any(), any(List.class), any()))
                .thenThrow(new IllegalStateException("redis unavailable"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        execute(writeRequest(), response, (req, res) ->
                ((MockHttpServletResponse) res).setStatus(204));

        assertEquals(204, response.getStatus());
    }

    @Test
    void bypassesAuthMeSinceItOnlyRepairsDeadSessionFamily() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        request.setSession(session);

        execute(request, new MockHttpServletResponse(), (req, res) -> {});

        verify(redisTemplate, never()).opsForValue();
        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void bypassesReadsAndAnonymousWrites() throws Exception {
        MockHttpServletRequest read = new MockHttpServletRequest("GET", "/api/tree/full");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        read.setSession(session);

        execute(read, new MockHttpServletResponse(), (req, res) -> {});
        execute(new MockHttpServletRequest("POST", "/api/auth/login"),
                new MockHttpServletResponse(), (req, res) -> {});

        verify(redisTemplate, never()).opsForValue();
        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void releasesOnlyAfterSessionPersistenceCompletes() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        MockHttpServletRequest request = writeRequest();
        InOrder order = inOrder(valueOperations, redisTemplate);

        releaseFilter.doFilter(request, new MockHttpServletResponse(), (req, res) ->
                filter.doFilter(req, res, (innerReq, innerRes) -> {
                    verify(redisTemplate, never()).execute(any(), any(List.class), any());
                    order.verify(valueOperations).setIfAbsent(anyString(), anyString(), any(Duration.class));
                }));

        order.verify(redisTemplate).execute(any(), any(List.class), any());
    }

    @Test
    void releasesLockThroughRealSessionRepositoryFilterChain() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        executeThroughSessionStore(new MockHttpServletRequest("POST", "/api/node"), new MockHttpServletResponse(),
                (req, res) -> {});

        verify(redisTemplate).execute(any(), any(List.class), any());
    }

    @Test
    void retainsLockThroughRealSessionRepositoryFilterChainWhenLogoutInvalidatesSession() throws Exception {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/logout");

        executeThroughSessionStore(request, new MockHttpServletResponse(), (req, res) ->
                ((HttpServletRequest) req).getSession(false).invalidate());

        verify(redisTemplate, never()).execute(any(), any(List.class), any());
    }

    @Test
    void releaseFilterWrapsSessionPersistenceFilter() {
        assertTrue(SessionWriteReleaseFilter.order() < SessionRepositoryFilter.DEFAULT_ORDER);
        assertTrue(SessionRepositoryFilter.DEFAULT_ORDER < SessionWriteGateFilter.order());
    }

    /**
     * 造一个只遍历给定键名的 SCAN 游标，替代真实 Redis 连接。
     *
     * @param keys 游标要返回的锁键
     * @return 依次为 keys 出数的游标
     */
    @SuppressWarnings("unchecked")
    private Cursor<String> lockCursor(String... keys) {
        Cursor<String> cursor = mock(Cursor.class);
        Iterator<String> iterator = List.of(keys).iterator();
        when(cursor.hasNext()).thenAnswer(invocation -> iterator.hasNext());
        when(cursor.next()).thenAnswer(invocation -> iterator.next());
        return cursor;
    }

    private void execute(MockHttpServletRequest request, MockHttpServletResponse response,
                         jakarta.servlet.FilterChain chain) throws Exception {
        releaseFilter.doFilter(request, response, (req, res) -> filter.doFilter(req, res, chain));
    }

    private MockHttpServletRequest writeRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/node");
        request.setSession(authenticatedSession());
        return request;
    }

    private MockHttpServletRequest logoutRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/logout");
        request.setSession(authenticatedSession());
        return request;
    }

    private MockHttpSession authenticatedSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        return session;
    }

    /**
     * 按生产链路顺序执行：释放过滤器 → SessionRepositoryFilter → 写闸门 → 业务链。
     *
     * <p>会话只在 {@code SessionRepositoryFilter} 包装后的请求上可见，包装之外的原始请求恒得 null。
     * 释放判定必须越过这层包装差异拿到闸门当时的请求，否则每个正常写请求的锁都会泄漏到租约到期。</p>
     *
     * <p>会话 Cookie 先由登录请求经同一过滤器下发再原样回传：序列化器只读容器解析出的 Cookie 数组，
     * 且按自身编码规则解码，测试手拼明文 {@code SESSION=<id>} 会被判为无效 Cookie 而退化成匿名请求。</p>
     */
    private void executeThroughSessionStore(MockHttpServletRequest request, MockHttpServletResponse response,
                                            jakarta.servlet.FilterChain chain) throws Exception {
        MapSessionRepository sessionRepository = new MapSessionRepository(new ConcurrentHashMap<>());
        SessionRepositoryFilter<MapSession> sessionFilter = new SessionRepositoryFilter<>(sessionRepository);

        MockHttpServletResponse loginResponse = new MockHttpServletResponse();
        MockHttpServletRequest loginRequest = new MockHttpServletRequest("POST", "/api/auth/login");
        sessionFilter.doFilter(loginRequest, loginResponse, (req, res) -> ((HttpServletRequest) req).getSession()
                .setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L));
        request.setCookies(sessionCookies(loginResponse.getHeader("Set-Cookie")));

        releaseFilter.doFilter(request, response, (req, res) -> sessionFilter.doFilter(req, res,
                (innerReq, innerRes) -> filter.doFilter(innerReq, innerRes, chain)));
    }

    /**
     * 把响应的 {@code Set-Cookie} 还原成后续请求要携带的 Cookie。
     *
     * @param setCookieHeader 登录响应下发的 Set-Cookie 头
     * @return 仅含会话 Cookie 的数组
     */
    private Cookie[] sessionCookies(String setCookieHeader) {
        String[] nameAndValue = setCookieHeader.split(";")[0].split("=", 2);
        return new Cookie[] {new Cookie(nameAndValue[0], nameAndValue[1])};
    }
}
