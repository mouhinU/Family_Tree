package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.web.filter.CsrfFilter;
import com.mouhin.family.tree.web.filter.OperatorAuditContextFilter;
import com.mouhin.family.tree.web.filter.SecurityHeadersFilter;
import com.mouhin.family.tree.web.filter.SessionWriteGateFilter;
import com.mouhin.family.tree.web.filter.SessionWriteLockMetrics;
import com.mouhin.family.tree.web.filter.SessionWriteReleaseFilter;
import com.mouhin.family.tree.web.interceptor.FamilyStatusInterceptor;
import com.mouhin.family.tree.web.interceptor.LoginInterceptor;
import com.mouhin.family.tree.web.interceptor.RateLimitInterceptor;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /**
     * 免登录公开接口路径：口令登录/注册与短信验证码/短信登录，及登录页读取公开开关的配置接口，
     * 登录认证与家族治理两个拦截器共用同一份排除名单，避免逐处维护漂移
     */
    private static final String[] PUBLIC_API_PATHS = {
            "/api/auth/login", "/api/auth/register",
            "/api/auth/login-sms", "/api/auth/sms/send-code",
            "/api/auth/config", "/api/auth/status"
    };

    private final LoginInterceptor loginInterceptor;
    private final RateLimitInterceptor rateLimitInterceptor;
    private final FamilyStatusInterceptor familyStatusInterceptor;

    public WebMvcConfig(LoginInterceptor loginInterceptor,
                        RateLimitInterceptor rateLimitInterceptor,
                        FamilyStatusInterceptor familyStatusInterceptor) {
        this.loginInterceptor = loginInterceptor;
        this.rateLimitInterceptor = rateLimitInterceptor;
        this.familyStatusInterceptor = familyStatusInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_API_PATHS);

        // 家族冻结 / 归档治理（在登录认证之后执行）
        registry.addInterceptor(familyStatusInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_API_PATHS);

        // 限流要管到匿名请求（登录/注册的 IP 维度规则挂在 Controller 上），所以不排除公开路径：
        // 没有 @RateLimit 的接口仍只是「已登录用户的写限流」，与旧口径一致
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/**");
    }

    /**
     * 安全响应头过滤器：为所有响应添加安全 HTTP 头
     */
    @Bean
    public FilterRegistrationBean<SecurityHeadersFilter> securityHeadersFilter() {
        FilterRegistrationBean<SecurityHeadersFilter> bean = new FilterRegistrationBean<>(new SecurityHeadersFilter());
        bean.setOrder(1);
        return bean;
    }

    /**
     * CSRF 防护过滤器：校验状态变更请求的 CSRF Token
     */
    @Bean
    public FilterRegistrationBean<CsrfFilter> csrfFilter() {
        FilterRegistrationBean<CsrfFilter> bean = new FilterRegistrationBean<>(new CsrfFilter());
        bean.setOrder(2);
        return bean;
    }

    /**
     * 会话写锁指标：闸门与释放过滤器共用同一实例，锁统计按 SCAN 缓存后由 Actuator 暴露。
     */
    @Bean
    public SessionWriteLockMetrics sessionWriteLockMetrics(StringRedisTemplate redisTemplate,
                                                           MeterRegistry meterRegistry) {
        return new SessionWriteLockMetrics(redisTemplate, meterRegistry);
    }

    /**
     * 操作人审计上下文过滤器：把会话中的登录账号绑定到线程上下文，供审计列 creator / modifier 取值。
     * 作用于全部路径（页面与接口都会写库），会话缺失或未登录时不绑定，审计列落数据库默认值 sys。
     */
    @Bean
    public FilterRegistrationBean<OperatorAuditContextFilter> operatorAuditContextFilter() {
        FilterRegistrationBean<OperatorAuditContextFilter> bean = new FilterRegistrationBean<>(
                new OperatorAuditContextFilter());
        bean.setOrder(OperatorAuditContextFilter.order());
        bean.addUrlPatterns("/*");
        return bean;
    }

    @Bean
    public FilterRegistrationBean<SessionWriteReleaseFilter> sessionWriteReleaseFilter(
            StringRedisTemplate redisTemplate, SessionWriteLockMetrics sessionWriteLockMetrics) {
        FilterRegistrationBean<SessionWriteReleaseFilter> bean = new FilterRegistrationBean<>(
                new SessionWriteReleaseFilter(redisTemplate, sessionWriteLockMetrics));
        bean.setOrder(SessionWriteReleaseFilter.order());
        bean.addUrlPatterns("/api/*");
        return bean;
    }

    @Bean
    public FilterRegistrationBean<SessionWriteGateFilter> sessionWriteGateFilter(
            StringRedisTemplate redisTemplate, SessionWriteLockMetrics sessionWriteLockMetrics) {
        FilterRegistrationBean<SessionWriteGateFilter> bean = new FilterRegistrationBean<>(
                new SessionWriteGateFilter(redisTemplate, sessionWriteLockMetrics));
        bean.setOrder(SessionWriteGateFilter.order());
        bean.addUrlPatterns("/api/*");
        return bean;
    }
}
