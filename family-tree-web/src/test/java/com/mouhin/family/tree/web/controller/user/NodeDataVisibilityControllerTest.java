package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.AnniversaryApplicationService;
import com.mouhin.family.tree.application.service.BirthdayReminderApplicationService;
import com.mouhin.family.tree.application.service.DeathAnniversaryApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.FamilyRelationApplicationService;
import com.mouhin.family.tree.application.service.TimelineApplicationService;
import com.mouhin.family.tree.application.service.VersionControlApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.AnniversaryDTO;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.TimelineEvent;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 节点附属数据控制器可见性单元测试。
 *
 * @author Family-Tree
 * @date 2026-11-28
 */
@ExtendWith(MockitoExtension.class)
class NodeDataVisibilityControllerTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long USER_ID = 5L;

    @Mock private TimelineApplicationService timelineService;
    @Mock private FamilyRelationApplicationService relationService;
    @Mock private FamilyNodeApplicationService nodeService;
    @Mock private AnniversaryApplicationService anniversaryService;
    @Mock private BirthdayReminderApplicationService birthdayService;
    @Mock private DeathAnniversaryApplicationService deathService;
    @Mock private VersionControlApplicationService versionService;
    @Mock private FamilyNodeVisibilityApplicationService visibilityService;
    @Mock private FamilyRelationRepository relationRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @InjectMocks private TimelineController timelineController;
    @InjectMocks private AnniversaryController anniversaryController;
    @InjectMocks private RelationPathController relationPathController;
    @InjectMocks private BirthdayReminderController birthdayController;
    @InjectMocks private DeathAnniversaryController deathController;
    @InjectMocks private VersionControlController versionController;

    @Test
    void timeline_filtersHiddenNodeAndRelationEndpointsBeforePagination() {
        TimelineEvent visible = event(1L, 1L, null);
        TimelineEvent hiddenNode = event(2L, 99L, null);
        TimelineEvent halfVisibleRelation = event(3L, null, 10L);
        when(timelineService.listEventsByYear(FAMILY_ID, null))
                .thenReturn(List.of(visible, hiddenNode, halfVisibleRelation));
        when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(Set.of(1L, 2L));
        FamilyRelation relation = new FamilyRelation();
        relation.setId(10L);
        relation.setFromNodeId(1L);
        relation.setToNodeId(99L);
        when(relationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(relation));

        var result = timelineController.getTimeline(null, null, 1, 10, session());

        assertEquals(1L, result.getData().getTotal());
        assertEquals(1L, ((Map<?, ?>) result.getData().getRecords().get(0)).get("id"));
    }

    @Test
    void timeline_missingRelationFailsClosed() {
        when(timelineService.listEventsByYear(FAMILY_ID, null)).thenReturn(List.of(event(1L, null, 10L)));
        when(visibilityService.resolveDetailVisibleNodeIds(FAMILY_ID, USER_ID)).thenReturn(Set.of(1L, 2L));
        when(relationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of());

        var result = timelineController.getTimeline(null, null, 1, 10, session());

        assertEquals(0L, result.getData().getTotal());
    }

    @Test
    void relationPath_rejectsInvisibleEndpointBeforeLoadingGraph() {
        doNothing().when(visibilityService).assertDetailVisible(FAMILY_ID, USER_ID, 1L);
        doThrow(new BusinessException("无权查看该族人详情")).when(visibilityService)
                .assertDetailVisible(FAMILY_ID, USER_ID, 2L);

        assertThrows(BusinessException.class, () -> relationPathController.findPath(
                1L, 2L, session(), new MockHttpServletRequest()));

        verify(relationService, never()).listAllRelations(any(), any());
    }

    @Test
    void relationPath_usesOnlyVisibleRelations() {
        FamilyRelationDTO relation = new FamilyRelationDTO();
        relation.setId(10L);
        relation.setFromNodeId(1L);
        relation.setToNodeId(2L);
        relation.setRelationType(1);
        when(relationService.listAllRelations(FAMILY_ID, USER_ID)).thenReturn(List.of(relation));
        when(nodeService.listNodes(FAMILY_ID)).thenReturn(List.of());

        var result = relationPathController.findPath(1L, 2L, session(), new MockHttpServletRequest());

        assertTrue((Boolean) result.getData().get("found"));
        verify(relationService).listAllRelations(FAMILY_ID, USER_ID);
    }

    @Test
    void anniversary_nodeWriteRequiresOperateButFamilyLevelDoesNot() {
        AnniversaryDTO dto = new AnniversaryDTO();
        dto.setNodeId(1L);
        anniversaryController.createAnniversary(dto, session());
        verify(visibilityService).assertOperableNode(FAMILY_ID, USER_ID, 1L);

        dto.setNodeId(null);
        anniversaryController.createAnniversary(dto, session());
        verify(visibilityService, org.mockito.Mockito.times(1)).assertOperableNode(FAMILY_ID, USER_ID, 1L);
    }

    @Test
    void relationVersion_endpointsRequireBothViewsAndDeletedHistoryUsesServiceGuard() {
        versionController.getRelationHistory(10L, 1, 20, session());
        versionController.compareRelationVersions(10L, 1, 2, session());

        verify(versionService, org.mockito.Mockito.times(2)).assertRelationHistoryVisible(10L, FAMILY_ID, USER_ID);
    }

    @Test
    void reminders_passUserIdToService() {
        birthdayController.upcoming(7, session());
        deathController.upcoming(7, session());

        verify(birthdayService).getUpcoming(FAMILY_ID, USER_ID, 7);
        verify(deathService).getUpcoming(FAMILY_ID, USER_ID, 7);
    }

    private TimelineEvent event(Long id, Long nodeId, Long relationId) {
        TimelineEvent event = new TimelineEvent();
        event.setId(id);
        event.setNodeId(nodeId);
        event.setRelationId(relationId);
        event.setEventDate(LocalDate.now());
        return event;
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_FAMILY_ID, FAMILY_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        return session;
    }
}
