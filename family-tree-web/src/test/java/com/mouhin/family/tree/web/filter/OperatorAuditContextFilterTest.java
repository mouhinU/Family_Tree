package com.mouhin.family.tree.web.filter;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.util.OperatorContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link OperatorAuditContextFilter} 的绑定生命周期。
 * <p>
 * 该过滤器是审计列操作人进入持久化层的唯一入口，因此必须证明：链内可见绑定、链后必定解绑（含异常路径）、
 * 匿名请求不创建会话、以及会话里的值非 {@code Long} 时不得误绑。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
class OperatorAuditContextFilterTest {

    private static final String UNINVOKED = "uninvoked";

    private final OperatorAuditContextFilter filter = new OperatorAuditContextFilter();

    @AfterEach
    void clearContext() {
        OperatorContextHolder.clear();
    }

    @Test
    void bindsTheSessionAccountForTheDurationOfTheChain() throws IOException, ServletException {
        MockHttpServletRequest request = requestWithSessionUser(4242L);
        BindingProbe probe = new BindingProbe();

        filter.doFilter(request, new MockHttpServletResponse(), probe);

        assertTrue(probe.invoked.get(), "过滤器必须把请求交给下游");
        assertEquals("4242", probe.binding.get(), "业务代码执行时必须能读到当前登录人");
        assertNull(OperatorContextHolder.currentOperator(), "线程复用不得残留上一个请求的操作人");
    }

    @Test
    void clearsTheBindingWhenTheChainThrows() {
        MockHttpServletRequest request = requestWithSessionUser(4242L);

        assertThrows(IllegalStateException.class, () -> filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> {
                    throw new IllegalStateException("下游异常");
                }));

        assertNull(OperatorContextHolder.currentOperator(), "异常路径同样要经过 finally 解绑");
    }

    @Test
    void anonymousRequestBindsNothingAndCreatesNoSession() throws IOException, ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/status");
        BindingProbe probe = new BindingProbe();

        filter.doFilter(request, new MockHttpServletResponse(), probe);

        assertTrue(probe.invoked.get());
        assertNull(probe.binding.get(), "未登录请求不得绑定任何操作人");
        assertNull(request.getSession(false), "只读会话，不得为匿名请求创建会话");
    }

    @Test
    void nonLongSessionValueIsIgnored() throws IOException, ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/family/node");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, "4242");
        request.setSession(session);
        BindingProbe probe = new BindingProbe();

        filter.doFilter(request, new MockHttpServletResponse(), probe);

        assertNull(probe.binding.get(), "会话值类型异常时宁可不绑，也不把任意字符串写进审计列");
    }

    @Test
    void registeredInsideTheExistingFilterChain() {
        assertTrue(OperatorAuditContextFilter.order() > SessionWriteGateFilter.order(),
                "审计绑定应在 CSRF 与会话写闸门之后执行");
    }

    private static MockHttpServletRequest requestWithSessionUser(Long accountId) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/family/node");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, accountId);
        request.setSession(session);
        return request;
    }

    /** 记录下游被调用时上下文里可见的操作人；初始值用于区分"没调用"与"调用但未绑定"。 */
    private static final class BindingProbe implements FilterChain {

        private final AtomicReference<String> binding = new AtomicReference<>(UNINVOKED);
        private final AtomicBoolean invoked = new AtomicBoolean();

        @Override
        public void doFilter(ServletRequest request, ServletResponse response) {
            invoked.set(true);
            binding.set(OperatorContextHolder.currentOperator());
        }
    }
}
