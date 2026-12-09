package com.mouhin.family.tree.web.filter;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.util.OperatorContextHolder;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * 把会话中的登录账号绑定到线程上下文，供审计列 {@code creator} / {@code modifier} 取值。
 * <p>
 * 只读会话、不做鉴权判断：是否放行由 {@code LoginInterceptor} / {@code FamilyStatusInterceptor}
 * 与 CSRF、写锁闸门决定，本过滤器排在 CSRF（2）与会话写闸门（3）之后，Spring Session 的包装过滤器
 * 顺序更小故此处会话已就绪。它早于拦截器执行，被拒请求也会经过这里——但绑定本身无副作用，
 * 被拒的请求不会产生写操作，故两列仍落数据库默认值。
 * 读会话用 {@code getSession(false)}，避免为匿名请求凭空创建会话。
 * <p>
 * 解绑落在 {@code finally}：线程池复用线程时残留的操作人会污染下一个请求（红线 #8）。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
public class OperatorAuditContextFilter implements Filter {

    /**
     * 过滤器顺序：写锁闸门为 3，Spring Session 的包装顺序为极小值，故本过滤器取会话已就绪的最内层。
     */
    private static final int FILTER_ORDER = 4;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        try {
            bind((HttpServletRequest) request);
            chain.doFilter(request, response);
        } finally {
            OperatorContextHolder.clear();
        }
    }

    private void bind(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        if (session.getAttribute(FamilyTreeConsts.SESSION_USER_ID) instanceof Long accountId) {
            OperatorContextHolder.set(accountId);
        }
    }

    public static int order() {
        return FILTER_ORDER;
    }
}
