package com.mouhin.family.tree.web.filter;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.time.Duration;
import java.util.List;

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

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        filter = new SessionWriteGateFilter(redisTemplate);
        releaseFilter = new SessionWriteReleaseFilter(redisTemplate);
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
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] invoked = {false};

        execute(writeRequest(), response, (req, res) -> invoked[0] = true);

        assertEquals(409, response.getStatus());
        assertTrue(response.getContentAsString().contains("另一请求处理中"));
        assertFalse(invoked[0]);
        verify(redisTemplate, never()).execute(any(), any(List.class), any());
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
    void serializesAuthMeBecauseItUpdatesSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        request.setSession(session);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        execute(request, new MockHttpServletResponse(), (req, res) -> {});

        verify(valueOperations).setIfAbsent(anyString(), anyString(), any(Duration.class));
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
    void releaseFilterWrapsSessionPersistenceFilter() {
        assertTrue(SessionWriteReleaseFilter.order() < SessionRepositoryFilter.DEFAULT_ORDER);
        assertTrue(SessionRepositoryFilter.DEFAULT_ORDER < SessionWriteGateFilter.order());
    }

    private void execute(MockHttpServletRequest request, MockHttpServletResponse response,
                         jakarta.servlet.FilterChain chain) throws Exception {
        releaseFilter.doFilter(request, response, (req, res) -> filter.doFilter(req, res, chain));
    }

    private MockHttpServletRequest writeRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/node");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        request.setSession(session);
        return request;
    }

    private MockHttpServletRequest logoutRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/logout");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, 1L);
        request.setSession(session);
        return request;
    }
}
