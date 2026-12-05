package com.mouhin.family.tree.web.websocket;

/**
 * 族谱 WebSocket 出站帧契约。
 * <p>
 * 唯一消费方是 {@code static/js/ft/websocket.js}，无 app / domain 侧调用方，
 * 故契约类型落在 web 层而非 {@code common.dto}（后者只承载 HTTP 响应契约）。
 * 键名与层级即线上协议：改字段名不会编译报错，须同步前端并更新
 * {@code WebSocketFrameTest} 的整帧字符串断言。
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
final class WebSocketFrame {

    /** 节点创建事件帧类型。 */
    static final String TYPE_NODE_CREATED = "NODE_CREATED";

    /** 成员加入事件帧类型。 */
    static final String TYPE_MEMBER_JOINED = "MEMBER_JOINED";

    /** 注册成功回执帧类型。 */
    static final String TYPE_REGISTERED = "registered";

    /** pong 帧无业务字段，直发常量，不为其另立类型。 */
    static final String PONG_FRAME = "{\"type\":\"pong\"}";

    private WebSocketFrame() {
    }

    /**
     * 带载荷的事件帧信封。
     *
     * @param type 帧类型
     * @param data 载荷
     * @param <T>  载荷类型，必须是具名类型
     */
    record Envelope<T>(String type, T data) {
    }

    /**
     * 节点创建载荷。
     * <p>
     * 前端仅读取 {@code nodeName}，余下两字段为既有 wire 兼容保留，不表示存在消费方。
     *
     * @param nodeId   新增节点ID
     * @param nodeName 节点姓名
     * @param userId   操作人ID，系统触发时可为空
     */
    record NodeCreatedData(Long nodeId, String nodeName, Long userId) {
    }

    /**
     * 成员加入载荷；前端整段忽略，仅按帧类型触发刷新。
     *
     * @param userId 加入成员的用户ID
     */
    record MemberJoinedData(Long userId) {
    }

    /**
     * 注册回执帧：{@code familyId} 平铺在顶层，不进 data 层。
     *
     * @param type     帧类型
     * @param familyId 服务端会话绑定的家族ID
     */
    record RegisteredAck(String type, Long familyId) {
    }
}
