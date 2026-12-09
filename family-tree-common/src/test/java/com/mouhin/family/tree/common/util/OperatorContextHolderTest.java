package com.mouhin.family.tree.common.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link OperatorContextHolder} 的绑定 / 读取 / 解绑契约。
 * <p>
 * 该上下文是审计列 {@code creator} / {@code modifier} 的唯一操作人真源，两个必须锁死的性质是：
 * 未绑定时读为 null（让数据库默认值 sys 兜底，而不是伪造操作人），以及新线程不继承父线程的操作人
 * （线程池复用与异步派发不得串号）。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
class OperatorContextHolderTest {

    private static final Long ACCOUNT_ID = 4242L;
    private static final Long OTHER_ACCOUNT_ID = 9001L;
    private static final long AWAIT_SECONDS = 2L;

    @AfterEach
    void clearContext() {
        OperatorContextHolder.clear();
    }

    @Test
    void setThenCurrentReturnsAccountId() {
        OperatorContextHolder.set(ACCOUNT_ID);

        assertEquals("4242", OperatorContextHolder.currentOperator(), "审计列是 varchar，操作人以账号 ID 字符串形态落列");
    }

    @Test
    void setNullUnbindsSoDatabaseDefaultApplies() {
        OperatorContextHolder.set(ACCOUNT_ID);

        OperatorContextHolder.set(null);

        assertNull(OperatorContextHolder.currentOperator(), "set(null) 必须等价于解绑，否则系统作业会沿用上一个请求的操作人");
    }

    @Test
    void clearRemovesTheBinding() {
        OperatorContextHolder.set(ACCOUNT_ID);

        OperatorContextHolder.clear();

        assertNull(OperatorContextHolder.currentOperator());
    }

    @Test
    void workerThreadDoesNotInheritTheBinding() throws Exception {
        ThreadPoolExecutor executor = newExecutor();
        OperatorContextHolder.set(ACCOUNT_ID);
        AtomicReference<String> bindingOnArrival = new AtomicReference<>("sentinel");
        AtomicReference<String> bindingAfterOwnSet = new AtomicReference<>("sentinel");
        try {
            Future<?> task = executor.submit(() -> {
                bindingOnArrival.set(OperatorContextHolder.currentOperator());
                OperatorContextHolder.set(OTHER_ACCOUNT_ID);
                bindingAfterOwnSet.set(OperatorContextHolder.currentOperator());
            });
            task.get(AWAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            executor.shutdown();
        }

        assertNull(bindingOnArrival.get(), "线程池里的新线程不得继承提交者的操作人");
        assertEquals("9001", bindingAfterOwnSet.get(), "工作线程自身的绑定应在该线程内生效");
        assertEquals("4242", OperatorContextHolder.currentOperator(), "工作线程的绑定不得回写提交线程");
        assertTrue(executor.awaitTermination(AWAIT_SECONDS, TimeUnit.SECONDS));
    }

    /** 按 A6 口径显式构造的受控线程池：单线程、有界队列、命名线程。 */
    private static ThreadPoolExecutor newExecutor() {
        return new ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(2), runnable -> {
            Thread thread = new Thread(runnable);
            thread.setName("operator-context-test-" + thread.threadId());
            return thread;
        });
    }
}
