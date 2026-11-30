package com.mouhin.family.tree.web.security;

import com.mouhin.family.tree.application.service.PlatformAdminApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.exception.AccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 平台管理员端点切面：统一执行 {@link RequireSystemAdmin} 声明的身份裁决。
 *
 * <p>裁决完全在服务端进行，前端隐藏入口只用于体验优化，不构成安全边界。
 * 未登录或缺席白名单均抛出 {@link AccessDeniedException}，由全局异常处理器统一转化返回。
 * 指标端点可额外使用独立 Bearer Token，其他平台端点不得启用该通道。</p>
 *
 * @author Family-Tree
 * @date 2026-11-15
 */
@Aspect
@Component
public class SystemAccessAspect {

    private static final Logger logger = LoggerFactory.getLogger(SystemAccessAspect.class);

    /**
     * 会话缺失（未登录）时的统一提示
     */
    private static final String NO_SESSION_MESSAGE = "未登录";
    private static final String BEARER_PREFIX = "Bearer ";

    private final PlatformAdminApplicationService platformAdminService;
    private final byte[] metricsToken;

    public SystemAccessAspect(PlatformAdminApplicationService platformAdminService,
                              @Value("${family-tree.monitoring.scrape-token:}") String metricsToken) {
        this.platformAdminService = platformAdminService;
        this.metricsToken = metricsToken.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * 平台管理员端点裁决
     *
     * @param joinPoint         连接点
     * @param requireSystemAdmin 注解实例
     * @return 方法执行结果
     * @throws Throwable 目标方法抛出的异常
     */
    @Around("@annotation(requireSystemAdmin)")
    public Object checkSystemAdmin(ProceedingJoinPoint joinPoint,
                                   RequireSystemAdmin requireSystemAdmin) throws Throwable {
        if (requireSystemAdmin.allowMetricsToken() && validMetricsToken()) {
            return joinPoint.proceed();
        }
        Long userId = currentUserId();
        if (userId == null) {
            throw new AccessDeniedException(NO_SESSION_MESSAGE);
        }
        if (!platformAdminService.isPlatformAdmin(userId)) {
            logger.warn("Blocked platform admin endpoint for userId: {}", userId);
            throw new AccessDeniedException("无系统管理权限");
        }
        return joinPoint.proceed();
    }

    private boolean validMetricsToken() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return false;
        }
        HttpServletRequest request = servletAttributes.getRequest();
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return false;
        }
        byte[] supplied = authorization.substring(BEARER_PREFIX.length())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return metricsToken.length >= 32 && MessageDigest.isEqual(metricsToken, supplied);
    }

    /**
     * 读取当前会话中的用户ID（登录拦截器已保证存在，缺失时返回 null 由裁决失败关闭）
     */
    private Long currentUserId() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            logger.debug("No servlet request bound to current thread while enforcing platform admin access");
            return null;
        }
        HttpSession session = servletAttributes.getRequest().getSession(false);
        return session == null ? null : (Long) session.getAttribute(FamilyTreeConsts.SESSION_USER_ID);
    }
}
