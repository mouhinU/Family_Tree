package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.SmsConsts;
import com.mouhin.family.tree.common.enums.SmsSceneEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.gateway.SmsGateway;
import com.mouhin.family.tree.domain.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import redis.embedded.RedisServer;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 短信验证码 Redis 集成测试：通过内嵌 Redis 执行真实 Lua 脚本，验证一次性消费与失败上限的原子性。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class SmsCodeApplicationServiceRedisIntegrationTest {

    private static final String PHONE = "13800138000";
    private static final String VALID_CODE = "123456";
    private static final String WRONG_CODE = "000000";
    private static final String CODE_KEY = "sms:code:LOGIN:" + PHONE;
    private static final String FAIL_KEY = "sms:fail:LOGIN:" + PHONE;
    private static final int CONCURRENT_ATTEMPTS = 16;

    private RedisServer redisServer;
    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate stringRedisTemplate;
    private SmsCodeApplicationService service;

    @BeforeEach
    void setUp() throws IOException {
        int port = findAvailablePort();
        redisServer = RedisServer.newRedisServer()
                .bind("127.0.0.1")
                .port(port)
                .setting("save \"\"")
                .setting("appendonly no")
                .build();
        redisServer.start();

        connectionFactory = new LettuceConnectionFactory("127.0.0.1", port);
        connectionFactory.afterPropertiesSet();
        stringRedisTemplate = new StringRedisTemplate();
        stringRedisTemplate.setConnectionFactory(connectionFactory);
        stringRedisTemplate.afterPropertiesSet();
        service = new SmsCodeApplicationService(stringRedisTemplate, mock(SmsGateway.class),
                mock(PlatformSettingApplicationService.class), mock(UserRepository.class));
    }

    @AfterEach
    void tearDown() throws IOException {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        if (redisServer != null && redisServer.isActive()) {
            redisServer.stop();
        }
    }

    @Test
    @DisplayName("同一验证码并发消费最多成功一次")
    void shouldConsumeCodeAtMostOnceWhenConcurrentVerification() throws Exception {
        storeCode(VALID_CODE, Duration.ofMinutes(SmsConsts.CODE_TTL_MINUTES));
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                CONCURRENT_ATTEMPTS,
                CONCURRENT_ATTEMPTS,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(CONCURRENT_ATTEMPTS),
                Thread.ofPlatform().name("sms-code-verify-", 0).factory());
        CountDownLatch ready = new CountDownLatch(CONCURRENT_ATTEMPTS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>(CONCURRENT_ATTEMPTS);

        try {
            for (int index = 0; index < CONCURRENT_ATTEMPTS; index++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(5L, TimeUnit.SECONDS)) {
                        return "等待并发启动超时";
                    }
                    try {
                        service.verifyCode(SmsSceneEnum.LOGIN, PHONE, VALID_CODE);
                        return "success";
                    } catch (BusinessException exception) {
                        return exception.getMessage();
                    }
                }));
            }

            assertTrue(ready.await(5L, TimeUnit.SECONDS), "并发校验线程应全部就绪");
            start.countDown();

            int successCount = 0;
            int expiredCount = 0;
            for (Future<String> result : results) {
                String outcome = result.get(10L, TimeUnit.SECONDS);
                if ("success".equals(outcome)) {
                    successCount++;
                } else if ("验证码已过期，请重新获取".equals(outcome)) {
                    expiredCount++;
                }
            }

            assertEquals(1, successCount, "同一验证码只能成功消费一次");
            assertEquals(CONCURRENT_ATTEMPTS - 1, expiredCount, "后续并发请求应返回验证码已过期");
            assertFalse(Boolean.TRUE.equals(stringRedisTemplate.hasKey(CODE_KEY)), "成功后验证码应被删除");
            assertFalse(Boolean.TRUE.equals(stringRedisTemplate.hasKey(FAIL_KEY)), "成功后失败计数应被删除");
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5L, TimeUnit.SECONDS), "并发校验线程应及时退出");
        }
    }

    @Test
    @DisplayName("错误次数达到阈值后立即删除验证码和失败计数")
    void shouldDeleteCodeAndFailCounterWhenWrongAttemptsReachThreshold() {
        storeCode(VALID_CODE, Duration.ofMinutes(SmsConsts.CODE_TTL_MINUTES));

        for (int attempt = 1; attempt < SmsConsts.MAX_VERIFY_ATTEMPTS; attempt++) {
            BusinessException exception = assertThrows(BusinessException.class,
                    () -> service.verifyCode(SmsSceneEnum.LOGIN, PHONE, WRONG_CODE));

            assertTrue(exception.getMessage().contains("验证码不正确"));
            assertEquals(String.valueOf(attempt), stringRedisTemplate.opsForValue().get(FAIL_KEY));
            assertTrue(Boolean.TRUE.equals(stringRedisTemplate.hasKey(CODE_KEY)), "未达阈值时验证码仍应保留");
        }

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.verifyCode(SmsSceneEnum.LOGIN, PHONE, WRONG_CODE));

        assertTrue(exception.getMessage().contains("验证码输错次数过多"));
        assertFalse(Boolean.TRUE.equals(stringRedisTemplate.hasKey(CODE_KEY)), "达到阈值后验证码应立即删除");
        assertFalse(Boolean.TRUE.equals(stringRedisTemplate.hasKey(FAIL_KEY)), "达到阈值后失败计数应立即删除");

        BusinessException expiredException = assertThrows(BusinessException.class,
                () -> service.verifyCode(SmsSceneEnum.LOGIN, PHONE, VALID_CODE));
        assertTrue(expiredException.getMessage().contains("验证码已过期"));
    }

    @Test
    @DisplayName("验证码过期后返回过期提示")
    void shouldReturnExpiredWhenCodeTtlElapsed() {
        storeCode(VALID_CODE, Duration.ofMillis(100L));

        await().atMost(Duration.ofSeconds(3L))
                .until(() -> Boolean.FALSE.equals(stringRedisTemplate.hasKey(CODE_KEY)));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.verifyCode(SmsSceneEnum.LOGIN, PHONE, VALID_CODE));

        assertTrue(exception.getMessage().contains("验证码已过期"));
    }

    private void storeCode(String code, Duration ttl) {
        stringRedisTemplate.opsForValue().set(CODE_KEY, code, ttl);
    }

    private static int findAvailablePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
