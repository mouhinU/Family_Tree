package com.mouhin.family.tree.web.websocket;

import com.mouhin.family.tree.application.service.FamilyStatusGuardApplicationService;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 族谱 WebSocket 处理器。
 * <p>
 * 客户端连接后发送 {@code {"type":"register","familyId":123}} 注册家族，
 * 服务端通过 {@link #broadcastToFamily} 向同家族所有在线成员推送消息。
 * <p>
 * 心跳：客户端发送 {@code {"type":"ping"}}，服务端回 {@code {"type":"pong"}}，仅证明链路可用，
 * 不参与家族归属与成员关系判定（后者在握手与本类的 register 分支实时校验）。
 *
 * @author Family-Tree
 * @date 2026-08-27
 */
@Slf4j
@Component
public class FamilyWebSocketHandler extends TextWebSocketHandler {

    private final JsonMapper objectMapper = JsonMapper.builder().build();
    private final FamilyStatusGuardApplicationService familyStatusGuardService;

    public FamilyWebSocketHandler(FamilyStatusGuardApplicationService familyStatusGuardService) {
        this.familyStatusGuardService = familyStatusGuardService;
    }

    /** familyId → 在线会话集合 */
    private final ConcurrentHashMap<Long, Set<WebSocketSession>> familySessions = new ConcurrentHashMap<>();

    /** sessionId → familyId（用于断连时清理） */
    private final ConcurrentHashMap<String, Long> sessionFamilyMap = new ConcurrentHashMap<>();

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        try {
            JsonNode json = objectMapper.readTree(message.getPayload());
            String type = json.has("type") ? json.get("type").asText() : "";
            if ("register".equals(type)) {
                // 家族归属以握手阶段注入的服务端会话为准，忽略客户端自报 familyId
                Object familyIdAttr = session.getAttributes()
                        .get(FamilyWebSocketHandshakeInterceptor.ATTR_FAMILY_ID);
                if (!(familyIdAttr instanceof Long familyId)) {
                    log.warn("WebSocket session {} register rejected: no family bound to session",
                            session.getId());
                    session.close(CloseStatus.POLICY_VIOLATION.withReason("no family bound"));
                    return;
                }
                Object userIdAttr = session.getAttributes()
                        .get(FamilyWebSocketHandshakeInterceptor.ATTR_USER_ID);
                if (!(userIdAttr instanceof Long userId)
                        || !familyStatusGuardService.isMember(familyId, userId)) {
                    session.close(CloseStatus.POLICY_VIOLATION.withReason("membership revoked"));
                    return;
                }
                registerSession(familyId, session);
                // 发送确认消息
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(
                        new WebSocketFrame.RegisteredAck(WebSocketFrame.TYPE_REGISTERED, familyId))));
                log.info("WebSocket session {} registered for family {}", session.getId(), familyId);
            } else if ("ping".equals(type)) {
                // 应用层心跳应答：客户端在超时内收不到 pong 即判定链路半开并主动断开重连
                session.sendMessage(new TextMessage(WebSocketFrame.PONG_FRAME));
            }
        } catch (Exception e) {
            log.warn("Failed to handle WebSocket message: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long familyId = sessionFamilyMap.remove(session.getId());
        if (familyId != null) {
            Set<WebSocketSession> sessions = familySessions.get(familyId);
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) {
                    familySessions.remove(familyId);
                }
            }
            log.info("WebSocket session {} disconnected from family {}", session.getId(), familyId);
        }
    }

    /**
     * 向指定家族的所有在线成员广播消息
     *
     * @param familyId 家族ID
     * @param message  JSON 消息内容
     */
    public void broadcastToFamily(Long familyId, String message) {
        Set<WebSocketSession> sessions = familySessions.get(familyId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        TextMessage textMessage = new TextMessage(message);
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                Object userIdAttr = session.getAttributes()
                        .get(FamilyWebSocketHandshakeInterceptor.ATTR_USER_ID);
                if (!(userIdAttr instanceof Long userId)
                        || !familyStatusGuardService.isMember(familyId, userId)) {
                    closeRevokedSession(session);
                    continue;
                }
                try {
                    session.sendMessage(textMessage);
                } catch (IOException e) {
                    log.warn("Failed to send WebSocket message to session {}: {}",
                            session.getId(), e.getMessage());
                }
            }
        }
    }

    private void closeRevokedSession(WebSocketSession session) {
        try {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("membership revoked"));
        } catch (IOException e) {
            log.warn("Failed to close revoked WebSocket session {}: {}", session.getId(), e.getMessage());
        }
    }

    private void registerSession(Long familyId, WebSocketSession session) {
        familySessions.computeIfAbsent(familyId, k -> ConcurrentHashMap.newKeySet()).add(session);
        sessionFamilyMap.put(session.getId(), familyId);
    }
}
