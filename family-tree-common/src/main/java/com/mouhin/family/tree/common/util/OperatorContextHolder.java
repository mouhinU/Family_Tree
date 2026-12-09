package com.mouhin.family.tree.common.util;

/**
 * 当前操作人的线程上下文。
 * <p>
 * 由 {@code web.filter.OperatorAuditContextFilter} 在请求进入时绑定、请求结束时解绑，
 * 供基础设施层的审计填充器（{@code AuditFieldMetaObjectHandler}）读取，写入审计列
 * {@code creator} / {@code modifier}。定时任务、WebSocket 线程与未登录请求不绑定，
 * 此时审计列由数据库默认值 {@code sys} 兜底——上下文不得为这类写入伪造操作人。
 *
 * @author Family-Tree
 * @date 2026-12-09
 */
public final class OperatorContextHolder {

    /**
     * 线程内操作人标识（账号 ID 的字符串形态，与审计列 {@code varchar(64)} 对齐）
     */
    private static final ThreadLocal<String> OPERATOR = new ThreadLocal<>();

    private OperatorContextHolder() {
    }

    /**
     * 绑定当前线程的操作人。
     *
     * @param accountId 登录账号 ID，为 null 时等价于解绑
     */
    public static void set(Long accountId) {
        if (accountId == null) {
            OPERATOR.remove();
            return;
        }
        OPERATOR.set(String.valueOf(accountId));
    }

    /**
     * 读取当前线程的操作人标识。
     *
     * @return 账号 ID 字符串；无登录态时为 null
     */
    public static String currentOperator() {
        return OPERATOR.get();
    }

    /**
     * 解绑当前线程的操作人，必须在 {@code finally} 中调用以避免线程复用串号。
     */
    public static void clear() {
        OPERATOR.remove();
    }
}
