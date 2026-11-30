package com.mouhin.family.tree.web.filter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * CSRF 过滤器测试
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class CsrfFilterTest {

    private final CsrfFilter filter = new CsrfFilter();

    @Test
    void tokenRemainsStableWithinSession() {
        MockHttpSession session = new MockHttpSession();
        String first = CsrfFilter.generateToken(session);
        assertEquals(first, CsrfFilter.generateToken(session));
        assertNotEquals(first, CsrfFilter.generateToken(new MockHttpSession()));
    }

    @Test
    void acceptsStableTokenAndRejectsInvalidToken() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = CsrfFilter.generateToken(session);
        MockHttpServletRequest valid = new MockHttpServletRequest("POST", "/api/node");
        valid.setSession(session);
        valid.addHeader(CsrfFilter.CSRF_TOKEN_HEADER, token);
        filter.doFilter(valid, new MockHttpServletResponse(), (req, res) -> { });

        MockHttpServletRequest invalid = new MockHttpServletRequest("POST", "/api/node");
        invalid.setSession(session);
        invalid.addHeader(CsrfFilter.CSRF_TOKEN_HEADER, "stale");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(invalid, response, (req, res) -> {
            throw new AssertionError("invalid token must not reach controller");
        });
        assertEquals(403, response.getStatus());
    }
}
