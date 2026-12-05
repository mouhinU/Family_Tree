package com.mouhin.family.tree.web.websocket;

import com.mouhin.family.tree.application.service.FamilyStatusGuardApplicationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 族谱 WebSocket 处理器成员权限与心跳应答测试。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@ExtendWith(MockitoExtension.class)
class FamilyWebSocketHandlerTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long USER_ID = 7L;

    @Mock
    private FamilyStatusGuardApplicationService familyStatusGuardService;
    @Mock
    private WebSocketSession session;

    private FamilyWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new FamilyWebSocketHandler(familyStatusGuardService);
        // 心跳类报文不查属性，故该桩对部分用例是多余的
        lenient().when(session.getAttributes()).thenReturn(Map.of(
                FamilyWebSocketHandshakeInterceptor.ATTR_USER_ID, USER_ID,
                FamilyWebSocketHandshakeInterceptor.ATTR_FAMILY_ID, FAMILY_ID));
    }

    @Test
    void revokedMemberCannotRegister() throws Exception {
        when(familyStatusGuardService.isMember(FAMILY_ID, USER_ID)).thenReturn(false);

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"register\"}"));

        verify(session).close(CloseStatus.POLICY_VIOLATION.withReason("membership revoked"));
        verify(session, never()).sendMessage(any(TextMessage.class));
    }

    @Test
    void activeMemberCanRegister() throws Exception {
        when(session.getId()).thenReturn("session-1");
        when(familyStatusGuardService.isMember(FAMILY_ID, USER_ID)).thenReturn(true);

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"register\"}"));

        verify(session).sendMessage(any(TextMessage.class));
    }

    @Test
    void pingRepliesPongWithoutRegister() throws Exception {
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"ping\"}"));

        ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
        verify(session).sendMessage(sent.capture());
        assertEquals("{\"type\":\"pong\"}", sent.getValue().getPayload());
        verify(session, never()).close(any(CloseStatus.class));
        verify(familyStatusGuardService, never()).isMember(any(), any());
    }

    @Test
    void unknownTypeGetsNoReply() throws Exception {
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"NODE_CREATED\"}"));

        verify(session, never()).sendMessage(any(TextMessage.class));
    }

    @Test
    void broadcastSkipsAndClosesRevokedMember() throws Exception {
        when(session.getId()).thenReturn("session-1");
        when(session.isOpen()).thenReturn(true);
        when(familyStatusGuardService.isMember(FAMILY_ID, USER_ID)).thenReturn(true);
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"register\"}"));
        when(familyStatusGuardService.isMember(FAMILY_ID, USER_ID)).thenReturn(false);

        handler.broadcastToFamily(FAMILY_ID, "{\"type\":\"node.changed\"}");

        verify(session).close(CloseStatus.POLICY_VIOLATION.withReason("membership revoked"));
        verify(session, times(1)).sendMessage(any(TextMessage.class));
    }
}
