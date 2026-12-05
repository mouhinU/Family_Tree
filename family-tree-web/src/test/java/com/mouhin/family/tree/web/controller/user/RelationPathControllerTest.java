package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.FamilyNodeApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.FamilyRelationApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.FamilyNodeDTO;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.dto.RelationPathVO;
import com.mouhin.family.tree.common.result.Result;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 关系路径控制器的 BFS 行为测试。
 * <p>
 * 覆盖邻接表构建、最短路径回溯与不连通分支，锁定 2026-12-04 台账 G14 体量项拆分前后的等价性。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class RelationPathControllerTest {

    private static final Long FAMILY_ID = 5L;
    private static final Long USER_ID = 7L;
    private static final Long FROM_NODE_ID = 1L;
    private static final Long TO_NODE_ID = 3L;

    @Mock
    private FamilyRelationApplicationService familyRelationService;

    @Mock
    private FamilyNodeApplicationService familyNodeService;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private RelationPathController controller;

    @BeforeEach
    void setUp() {
        controller = new RelationPathController(familyRelationService, familyNodeService,
                visibilityService, eventPublisher);
    }

    @Test
    void findPathReturnsEveryStepWithNameAndConnectingRelation() {
        when(familyRelationService.listAllRelations(FAMILY_ID, USER_ID)).thenReturn(List.of(
                relation(11L, 1L, 2L, 1),
                relation(12L, 2L, 3L, 2)));
        when(familyNodeService.listNodes(FAMILY_ID)).thenReturn(List.of(
                node(1L, "始祖"), node(2L, "次子"), node(3L, "孙辈")));

        RelationPathVO vo = invoke();

        assertTrue(vo.getFound());
        assertEquals(Integer.valueOf(3), vo.getPathLength());
        assertEquals("始祖", vo.getPath().get(0).getName());
        assertEquals(Integer.valueOf(1), vo.getPath().get(0).getRelationType());
        assertEquals(Long.valueOf(11L), vo.getPath().get(0).getRelationId());
        assertEquals(Long.valueOf(12L), vo.getPath().get(1).getRelationId());
        assertNull(vo.getPath().get(2).getRelationId());
        assertNull(vo.getMessage());
        verify(visibilityService).assertDetailVisible(FAMILY_ID, USER_ID, FROM_NODE_ID);
        verify(visibilityService).assertDetailVisible(FAMILY_ID, USER_ID, TO_NODE_ID);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        OperationPerformedEvent event = (OperationPerformedEvent) captor.getValue();
        assertEquals("RELATION_PATH", event.operationType());
        assertEquals(FROM_NODE_ID, event.targetId());
        assertTrue(event.operationDesc().contains("始祖") && event.operationDesc().contains("孙辈"));
    }

    @Test
    void findPathReportsNoRelationPathWithoutLoadingNodeNames() {
        when(familyRelationService.listAllRelations(FAMILY_ID, USER_ID)).thenReturn(List.of(
                relation(11L, 1L, 2L, 1),
                relation(13L, 4L, 5L, 1)));

        RelationPathVO vo = invoke();

        assertFalse(vo.getFound());
        assertEquals("两个节点之间没有关系路径", vo.getMessage());
        assertNull(vo.getPath());
        verify(familyNodeService, never()).listNodes(FAMILY_ID);
        verify(eventPublisher, never()).publishEvent((Object) any());
    }

    /**
     * 起点即终点：BFS 只把新发现的邻居当命中，故自环按「无路径」返回。
     * 拆分前后该口径不变，此处锁定它以免重构把它静默改成"路径长度 1"。
     */
    @Test
    void findPathFromNodeToItselfStaysUnreachable() {
        when(familyRelationService.listAllRelations(FAMILY_ID, USER_ID)).thenReturn(List.of(
                relation(11L, 1L, 2L, 1)));

        RelationPathVO vo = controller.findPath(FROM_NODE_ID, FROM_NODE_ID, session(),
                new MockHttpServletRequest()).getData();

        assertFalse(vo.getFound());
        assertEquals("两个节点之间没有关系路径", vo.getMessage());
    }

    private RelationPathVO invoke() {
        Result<RelationPathVO> result = controller.findPath(FROM_NODE_ID, TO_NODE_ID, session(),
                new MockHttpServletRequest());
        return result.getData();
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_FAMILY_ID, FAMILY_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USERNAME, "tester");
        return session;
    }

    private static FamilyRelationDTO relation(Long id, Long from, Long to, Integer type) {
        FamilyRelationDTO dto = new FamilyRelationDTO();
        dto.setId(id);
        dto.setFromNodeId(from);
        dto.setToNodeId(to);
        dto.setRelationType(type);
        return dto;
    }

    private static FamilyNodeDTO node(Long id, String name) {
        FamilyNodeDTO dto = new FamilyNodeDTO();
        dto.setId(id);
        dto.setName(name);
        return dto;
    }
}
