package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.common.dto.SnapshotCreateVO;
import com.mouhin.family.tree.common.dto.SnapshotPreviewVO;
import com.mouhin.family.tree.common.dto.SnapshotVO;
import com.mouhin.family.tree.common.dto.VersionDiffVO;
import com.mouhin.family.tree.common.dto.VersionHistoryPageVO;
import com.mouhin.family.tree.common.dto.VersionHistoryVO;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilySnapshot;
import com.mouhin.family.tree.domain.entity.NodeHistory;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.RelationHistory;
import com.mouhin.family.tree.domain.event.FamilyTreeUpdatedEvent;
import com.mouhin.family.tree.domain.event.NodeUpdatedEvent;
import com.mouhin.family.tree.domain.event.OperationPerformedEvent;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.repository.HistoryRepository;
import com.mouhin.family.tree.domain.repository.SnapshotRepository;
import com.mouhin.family.tree.domain.service.VersionControlDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 版本控制应用服务单元测试。
 * <p>
 * 覆盖版本回滚的落地写入：历史校验、内容覆盖、世代与昵称联动、回滚历史与操作日志，
 * 以及版本不存在 / 跨家族 / 删除版本 / 节点已消失四类失败关闭。
 *
 * @author Family-Tree
 * @date 2026-11-17
 */
@ExtendWith(MockitoExtension.class)
class VersionControlApplicationServiceTest {

    private static final Long NODE_ID = 7L;
    private static final Long FAMILY_ID = 100L;
    private static final Long OTHER_FAMILY_ID = 200L;
    private static final Long USER_ID = 3L;
    private static final String USERNAME = "蒙斌";
    private static final String IP = "127.0.0.1";
    private static final String VERSION_JSON = "{\"name\":\"蒙一\"}";
    private static final int TARGET_VERSION = 2;
    /**
     * 应用层收敛后的默认每页大小（请求越界时查询用它，回显用请求值）
     */
    private static final int DEFAULT_SIZE = 20;

    @Mock
    private HistoryRepository historyRepository;

    @Mock
    private SnapshotRepository snapshotRepository;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private FamilyRelationRepository familyRelationRepository;

    @Mock
    private VersionControlDomainService versionControlDomainService;

    @Mock
    private FamilyNodeApplicationService familyNodeApplicationService;

    @Mock
    private FamilyUserNodeApplicationService familyUserNodeApplicationService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityService;

    @InjectMocks
    private VersionControlApplicationService service;

    @BeforeEach
    void setUp() {
        lenient().when(familyNodeRepository.update(any(FamilyNode.class))).thenReturn(1);
    }

    @Test
    void rollbackWritesVersionContentAndRecordsRollbackHistory() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        FamilyNode versionNode = node("蒙一", 1);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(versionNode);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node("蒙二", 1));

        String returned = service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext());

        assertEquals(VERSION_JSON, returned);
        ArgumentCaptor<FamilyNode> updated = ArgumentCaptor.forClass(FamilyNode.class);
        verify(familyNodeRepository).update(updated.capture());
        assertEquals("蒙一", updated.getValue().getName());
        assertEquals(NODE_ID, updated.getValue().getId());
        assertEquals(FAMILY_ID, updated.getValue().getFamilyId());
        verify(versionControlDomainService).recordNodeRollback(any(FamilyNode.class), any(FamilyNode.class),
                eq(rollbackCmd()));
        verify(eventPublisher).publishEvent(any(FamilyTreeUpdatedEvent.class));
        verify(eventPublisher).publishEvent(any(NodeUpdatedEvent.class));
        ArgumentCaptor<OperationPerformedEvent> operation =
                ArgumentCaptor.forClass(OperationPerformedEvent.class);
        verify(eventPublisher).publishEvent(operation.capture());
        assertEquals("VERSION_ROLLBACK", operation.getValue().operationType());
        assertEquals(FAMILY_ID, operation.getValue().familyId());
    }

    @Test
    void rollbackSyncsGenerationCascadeWhenGenerationChanged() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 1));
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node("蒙一", 3));

        service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext());

        verify(familyNodeApplicationService).syncGenerationCascade(FAMILY_ID, NODE_ID, 1);
    }

    @Test
    void rollbackSkipsGenerationAndNicknameSyncWhenContentUnchanged() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 2));
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node("蒙一", 2));

        service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext());

        verify(familyNodeApplicationService, never()).syncGenerationCascade(anyLong(), anyLong(), any());
        verify(familyUserNodeApplicationService, never()).syncNicknameFromNode(anyLong(), anyLong(), anyString());
    }

    @Test
    void rollbackSyncsBoundAccountNicknameOnRename() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 2));
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node("蒙二", 2));

        service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext());

        verify(familyUserNodeApplicationService).syncNicknameFromNode(FAMILY_ID, NODE_ID, "蒙一");
    }

    @Test
    void rollbackVersionConflict_stopsBeforeSideEffects() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 2));
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node("蒙二", 1));
        when(familyNodeRepository.update(any(FamilyNode.class))).thenReturn(0);

        ConflictException exception = assertThrows(ConflictException.class, () ->
                service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals(FamilyTreeConsts.OPTIMISTIC_LOCK_CONFLICT_MESSAGE, exception.getMessage());
        verify(familyNodeApplicationService, never()).syncGenerationCascade(anyLong(), anyLong(), any());
        verifyNoInteractions(eventPublisher);
        verify(versionControlDomainService, never()).recordNodeRollback(any(), any(),
                any(VersionControlDomainService.NodeRollbackCmd.class));
    }

    @Test
    void rollbackFailsWhenVersionMissing() {
        when(historyRepository.findNodeHistoryByVersion(NODE_ID, TARGET_VERSION)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals("版本" + TARGET_VERSION + "不存在", ex.getMessage());
        verify(familyNodeRepository, never()).update(any());
    }

    @Test
    void rollbackFailsWhenVersionBelongsToOtherFamily() {
        givenVersionHistory(OTHER_FAMILY_ID, VERSION_JSON);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals("无权回滚该节点版本", ex.getMessage());
        verify(familyNodeRepository, never()).update(any());
    }

    @Test
    void rollbackFailsForDeleteVersionWithoutAfterData() {
        givenVersionHistory(FAMILY_ID, null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals("该版本为删除记录，无法回滚", ex.getMessage());
        verify(familyNodeRepository, never()).update(any());
        verify(versionControlDomainService, never()).recordNodeRollback(any(), any(),
                any(VersionControlDomainService.NodeRollbackCmd.class));
    }

    @Test
    void rollbackFailsWhenNodeAlreadyRemoved() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 1));
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals("节点不存在，无法回滚", ex.getMessage());
        verify(familyNodeRepository, never()).update(any());
    }

    @Test
    void rollbackFailsWhenNodeBelongsToOtherFamily() {
        givenVersionHistory(FAMILY_ID, VERSION_JSON);
        when(versionControlDomainService.parseNodeVersion(VERSION_JSON)).thenReturn(node("蒙一", 1));
        FamilyNode foreignNode = node("蒙二", 1);
        foreignNode.setFamilyId(OTHER_FAMILY_ID);
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(foreignNode);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rollbackNodeToVersion(NODE_ID, TARGET_VERSION, FAMILY_ID, operatorContext()));

        assertEquals("节点不存在，无法回滚", ex.getMessage());
        verify(familyNodeRepository, never()).update(any());
    }

    @Test
    void relationHistory_checksCurrentRelationFamilyAndBothEndpoints() {
        FamilyRelation relation = new FamilyRelation();
        relation.setId(20L);
        relation.setFamilyId(OTHER_FAMILY_ID);
        relation.setFromNodeId(1L);
        relation.setToNodeId(2L);
        when(familyRelationRepository.findById(20L)).thenReturn(relation);

        assertThrows(BusinessException.class,
                () -> service.assertRelationHistoryVisible(20L, FAMILY_ID, USER_ID));

        verify(visibilityService, never()).assertDetailVisible(anyLong(), anyLong(), anyLong());
    }

    @Test
    void relationHistory_deletedRelationParsesEndpointsAndChecksVisibility() {
        RelationHistory history = new RelationHistory();
        history.setFamilyId(FAMILY_ID);
        history.setBeforeData("{\"fromNodeId\":1,\"toNodeId\":2}");
        when(historyRepository.countRelationHistoryByRelationId(20L, FAMILY_ID)).thenReturn(1L);
        when(historyRepository.findRelationHistoryByRelationId(20L, FAMILY_ID, 0, 100))
                .thenReturn(List.of(history));

        service.assertRelationHistoryVisible(20L, FAMILY_ID, USER_ID);

        verify(visibilityService).assertDetailVisible(FAMILY_ID, USER_ID, 1L);
        verify(visibilityService).assertDetailVisible(FAMILY_ID, USER_ID, 2L);
    }

    @Test
    void relationHistory_deletedRelationMalformedEndpointsFailsClosed() {
        RelationHistory history = new RelationHistory();
        history.setFamilyId(FAMILY_ID);
        history.setBeforeData("{\"fromNodeId\":1}");
        when(historyRepository.countRelationHistoryByRelationId(20L, FAMILY_ID)).thenReturn(1L);
        when(historyRepository.findRelationHistoryByRelationId(20L, FAMILY_ID, 0, 100))
                .thenReturn(List.of(history));

        assertThrows(BusinessException.class,
                () -> service.assertRelationHistoryVisible(20L, FAMILY_ID, USER_ID));
    }

    @Test
    void nodeHistoryPageMapsEntitiesAndEchoesRequestedPaging() {
        NodeHistory history = new NodeHistory();
        history.setOperationType("UPDATE");
        history.setVersionNumber(TARGET_VERSION);
        history.setChangeSummary("姓名: 蒙一 → 蒙二");
        history.setOperatorName(USERNAME);
        history.setCreateTime(LocalDateTime.of(2026, 12, 4, 9, 30, 0));
        history.setBeforeData("{\"name\":\"蒙一\"}");
        history.setAfterData("{\"name\":\"蒙二\"}");
        when(historyRepository.findNodeHistoryByNodeId(NODE_ID, FAMILY_ID, 0, DEFAULT_SIZE)).thenReturn(List.of(history));
        when(historyRepository.countNodeHistoryByNodeId(NODE_ID, FAMILY_ID)).thenReturn(3L);

        VersionHistoryPageVO<VersionHistoryVO> page = service.getNodeHistory(NODE_ID, FAMILY_ID, 1, 500);

        assertEquals(3L, page.getTotal());
        assertEquals(1, page.getPage());
        assertEquals(500, page.getSize(), "越界的 size 收敛到查询侧，回显仍保留请求值");
        assertEquals("姓名: 蒙一 → 蒙二", page.getList().get(0).getChangeSummary());
        assertEquals("{\"name\":\"蒙二\"}", page.getList().get(0).getAfterData());
    }

    @Test
    void relationHistoryPageKeepsDeleteRecordWithoutAfterData() {
        RelationHistory history = new RelationHistory();
        history.setOperationType("DELETE");
        history.setVersionNumber(1);
        history.setChangeSummary("删除关系");
        history.setOperatorName(USERNAME);
        history.setBeforeData("{\"fromNodeId\":1,\"toNodeId\":2}");
        when(historyRepository.findRelationHistoryByRelationId(20L, FAMILY_ID, 20, DEFAULT_SIZE))
                .thenReturn(List.of(history));
        when(historyRepository.countRelationHistoryByRelationId(20L, FAMILY_ID)).thenReturn(21L);

        VersionHistoryPageVO<VersionHistoryVO> page = service.getRelationHistory(20L, FAMILY_ID, 2, DEFAULT_SIZE);

        assertEquals(21L, page.getTotal());
        assertEquals(1, page.getList().size());
        assertNull(page.getList().get(0).getAfterData(), "删除记录没有变更后镜像");
    }

    @Test
    void compareNodeVersionsMapsDomainDiffsToVOs() {
        when(historyRepository.findNodeHistoryByVersion(NODE_ID, 1))
                .thenReturn(diffHistory(1, "{\"name\":\"蒙一\"}"));
        when(historyRepository.findNodeHistoryByVersion(NODE_ID, 2))
                .thenReturn(diffHistory(2, "{\"name\":\"蒙二\"}"));
        when(versionControlDomainService.compareVersions("{\"name\":\"蒙一\"}", "{\"name\":\"蒙二\"}"))
                .thenReturn(List.of(new VersionControlDomainService.VersionDiff("name", "蒙一", "蒙二")));

        List<VersionDiffVO> diffs = service.compareNodeVersions(NODE_ID, 1, 2, FAMILY_ID);

        assertEquals(1, diffs.size());
        assertEquals("name", diffs.get(0).getField());
        assertEquals("蒙一", diffs.get(0).getBefore());
        assertEquals("蒙二", diffs.get(0).getAfter());
    }

    @Test
    void compareRelationVersionsFailsClosedWhenVersionMissing() {
        assertThrows(BusinessException.class, () -> service.compareRelationVersions(20L, 1, 2, FAMILY_ID, USER_ID));
    }

    @Test
    void createSnapshotReturnsIdAndCreateTimeWithoutEntity() {
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(familyRelationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(versionControlDomainService.createSnapshot(any(), any(), any()))
                .thenReturn(snapshot("祖谱丁未", 0, 0));

        SnapshotCreateVO created = service.createSnapshot(FAMILY_ID, "祖谱丁未", "", operatorContext());

        assertEquals(9L, created.getSnapshotId().longValue());
        verify(eventPublisher).publishEvent(any(OperationPerformedEvent.class));
    }

    @Test
    void snapshotQueriesReturnEntriesWithoutSnapshotPayload() {
        FamilySnapshot snapshot = snapshot("祖谱丙午", 40, 12);
        when(snapshotRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(snapshot));
        when(snapshotRepository.findById(9L)).thenReturn(snapshot);

        List<SnapshotVO> list = service.listSnapshots(FAMILY_ID);
        SnapshotVO detail = service.getSnapshot(9L, FAMILY_ID);
        SnapshotPreviewVO preview = service.previewSnapshot(9L, FAMILY_ID);

        assertEquals("祖谱丙午", list.get(0).getSnapshotName());
        assertEquals(9L, detail.getId().longValue());
        assertEquals(Integer.valueOf(40), preview.getNodeCount());
        assertEquals(Integer.valueOf(12), preview.getRelationCount());
    }

    @Test
    void snapshotQueryRejectsOtherFamilyAndMissingSnapshot() {
        FamilySnapshot foreign = snapshot("越权快照", 1, 1);
        foreign.setFamilyId(OTHER_FAMILY_ID);
        when(snapshotRepository.findById(9L)).thenReturn(foreign);
        assertThrows(BusinessException.class, () -> service.getSnapshot(9L, FAMILY_ID));

        when(snapshotRepository.findById(10L)).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.previewSnapshot(10L, FAMILY_ID));
    }

    private NodeHistory diffHistory(int version, String afterData) {
        NodeHistory history = new NodeHistory();
        history.setNodeId(NODE_ID);
        history.setFamilyId(FAMILY_ID);
        history.setVersionNumber(version);
        history.setAfterData(afterData);
        return history;
    }

    private FamilySnapshot snapshot(String name, Integer nodeCount, Integer relationCount) {
        FamilySnapshot snapshot = new FamilySnapshot();
        snapshot.setId(9L);
        snapshot.setFamilyId(FAMILY_ID);
        snapshot.setSnapshotName(name);
        snapshot.setDescription("四代同堂");
        snapshot.setCreatorId(USER_ID);
        snapshot.setCreatorName(USERNAME);
        snapshot.setNodeCount(nodeCount);
        snapshot.setRelationCount(relationCount);
        snapshot.setCreateTime(LocalDateTime.of(2026, 12, 4, 10, 0, 0));
        return snapshot;
    }

    private OperatorContextDTO operatorContext() {
        return new OperatorContextDTO(USER_ID, USERNAME, IP);
    }

    private VersionControlDomainService.NodeRollbackCmd rollbackCmd() {
        return new VersionControlDomainService.NodeRollbackCmd(TARGET_VERSION, USER_ID, USERNAME, IP);
    }

    private void givenVersionHistory(Long familyId, String afterData) {
        NodeHistory history = new NodeHistory();
        history.setNodeId(NODE_ID);
        history.setFamilyId(familyId);
        history.setVersionNumber(TARGET_VERSION);
        history.setAfterData(afterData);
        when(historyRepository.findNodeHistoryByVersion(NODE_ID, TARGET_VERSION)).thenReturn(history);
    }

    private FamilyNode node(String name, Integer generation) {
        FamilyNode node = new FamilyNode();
        node.setId(NODE_ID);
        node.setFamilyId(FAMILY_ID);
        node.setName(name);
        node.setGender(1);
        node.setGeneration(generation);
        node.setBirthDate(LocalDate.of(1980, 3, 4));
        return node;
    }
}
