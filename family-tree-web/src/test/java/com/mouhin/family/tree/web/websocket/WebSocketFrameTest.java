package com.mouhin.family.tree.web.websocket;

import com.mouhin.family.tree.domain.event.MemberJoinedEvent;
import com.mouhin.family.tree.domain.event.NodeCreatedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * WebSocket 出站帧的 wire 契约测试。
 * <p>
 * 逐帧断言序列化后的完整字符串：前端 {@code js/ft/websocket.js} 按 type 与 data 键名硬编码取值，
 * 而类型改名不会触发编译失败，故以字符串断言充当跨语言契约锚。
 *
 * @author Family-Tree
 * @date 2026-12-05
 */
@ExtendWith(MockitoExtension.class)
class WebSocketFrameTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long NODE_ID = 7L;
    private static final Long OPERATOR_ID = 3L;
    private static final String NODE_NAME = "张三";

    private static final String NODE_CREATED_FRAME =
            "{\"type\":\"NODE_CREATED\",\"data\":{\"nodeId\":7,\"nodeName\":\"张三\",\"userId\":3}}";

    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private FamilyWebSocketHandler webSocketHandler;

    @Test
    void nodeCreatedFrameKeepsWireContract() {
        String json = objectMapper.writeValueAsString(new WebSocketFrame.Envelope<>(
                WebSocketFrame.TYPE_NODE_CREATED,
                new WebSocketFrame.NodeCreatedData(NODE_ID, NODE_NAME, OPERATOR_ID)));

        assertEquals(NODE_CREATED_FRAME, json);
    }

    @Test
    void memberJoinedFrameKeepsWireContract() {
        String json = objectMapper.writeValueAsString(new WebSocketFrame.Envelope<>(
                WebSocketFrame.TYPE_MEMBER_JOINED, new WebSocketFrame.MemberJoinedData(OPERATOR_ID)));

        assertEquals("{\"type\":\"MEMBER_JOINED\",\"data\":{\"userId\":3}}", json);
    }

    @Test
    void registeredAckKeepsFamilyIdFlatInsteadOfNested() {
        String json = objectMapper.writeValueAsString(
                new WebSocketFrame.RegisteredAck(WebSocketFrame.TYPE_REGISTERED, FAMILY_ID));

        assertEquals("{\"type\":\"registered\",\"familyId\":100}", json);
    }

    @Test
    void pongConstantIsSingleFieldFrame() {
        String json = objectMapper.writeValueAsString(objectMapper.readTree(WebSocketFrame.PONG_FRAME));

        assertEquals(WebSocketFrame.PONG_FRAME, json);
    }

    @Test
    void broadcasterEmitsContractedNodeCreatedFrame() {
        FamilyWebSocketBroadcaster broadcaster = new FamilyWebSocketBroadcaster(webSocketHandler);

        broadcaster.onNodeCreated(NodeCreatedEvent.of(FAMILY_ID, NODE_ID, NODE_NAME, OPERATOR_ID,
                "tester", "127.0.0.1"));

        assertEquals(NODE_CREATED_FRAME, captureBroadcastFrame());
    }

    @Test
    void nullOperatorStillDeliversFrameInsteadOfBeingDropped() {
        FamilyWebSocketBroadcaster broadcaster = new FamilyWebSocketBroadcaster(webSocketHandler);

        broadcaster.onMemberJoined(MemberJoinedEvent.of(FAMILY_ID, null, null));

        assertEquals("{\"type\":\"MEMBER_JOINED\",\"data\":{\"userId\":null}}", captureBroadcastFrame());
    }

    private String captureBroadcastFrame() {
        ArgumentCaptor<String> frame = ArgumentCaptor.forClass(String.class);
        verify(webSocketHandler).broadcastToFamily(eq(FAMILY_ID), frame.capture());
        return frame.getValue();
    }
}
