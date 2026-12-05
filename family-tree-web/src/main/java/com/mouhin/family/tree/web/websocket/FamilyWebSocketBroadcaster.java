package com.mouhin.family.tree.web.websocket;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;
import com.mouhin.family.tree.domain.event.MemberJoinedEvent;
import com.mouhin.family.tree.domain.event.NodeCreatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 领域事件 WebSocket 广播器。
 * <p>
 * 监听领域事件并通过 WebSocket 实时推送给在线家族成员。
 *
 * @author Family-Tree
 * @date 2026-08-27
 */
@Slf4j
@Component
public class FamilyWebSocketBroadcaster {

    private final FamilyWebSocketHandler webSocketHandler;
    private final JsonMapper objectMapper = JsonMapper.builder().build();

    public FamilyWebSocketBroadcaster(FamilyWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    @EventListener
    public void onNodeCreated(NodeCreatedEvent event) {
        broadcast(event.familyId(), WebSocketFrame.TYPE_NODE_CREATED,
                new WebSocketFrame.NodeCreatedData(event.nodeId(), event.nodeName(), event.userId()));
    }

    @EventListener
    public void onMemberJoined(MemberJoinedEvent event) {
        broadcast(event.familyId(), WebSocketFrame.TYPE_MEMBER_JOINED,
                new WebSocketFrame.MemberJoinedData(event.userId()));
    }

    private <T> void broadcast(Long familyId, String type, T data) {
        try {
            String json = objectMapper.writeValueAsString(new WebSocketFrame.Envelope<>(type, data));
            webSocketHandler.broadcastToFamily(familyId, json);
        } catch (Exception e) {
            log.warn("Failed to broadcast {} for family {}: {}", type, familyId, e.getMessage());
        }
    }
}
