package com.mouhin.family.tree.web.controller.admin;

import com.mouhin.family.tree.web.security.RequireSystemAdmin;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Prometheus 指标端点：仅向平台白名单管理员开放 Micrometer 文本格式指标。
 *
 * <p>原生 Actuator prometheus 端点不经过 Spring MVC Controller 切面，因此使用受
 * {@link RequireSystemAdmin} 保护的代理端点，支持平台管理员会话或独立指标抓取 Token。</p>
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@RestController
public class PrometheusController {

    private static final MediaType PROMETHEUS_TEXT_MEDIA_TYPE =
            MediaType.parseMediaType("text/plain;version=0.0.4;charset=utf-8");

    private final PrometheusMeterRegistry meterRegistry;

    public PrometheusController(PrometheusMeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * 输出当前应用的 Prometheus 文本格式指标。
     *
     * @return 禁止缓存的 Prometheus 指标文本
     */
    @GetMapping("/actuator/prometheus")
    @RequireSystemAdmin(allowMetricsToken = true)
    public ResponseEntity<String> scrape() {
        return ResponseEntity.ok()
                .contentType(PROMETHEUS_TEXT_MEDIA_TYPE)
                .cacheControl(CacheControl.noStore())
                .body(meterRegistry.scrape());
    }
}
