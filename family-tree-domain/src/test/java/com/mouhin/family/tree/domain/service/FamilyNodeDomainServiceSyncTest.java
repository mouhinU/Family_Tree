package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 后代世代 BFS 同步领域服务单元测试。
 * <p>
 * 台账 G14 体量项拆分 {@code syncDescendantGenerations}（原 83 行）前的特征锚点：
 * 亲子边逐层 +1、后代配偶随该后代同步为同世代、纯配偶边不级联、已访问节点不再展开、悬挂关系边仍继续向下遍历、
 * 超过最大世代深度即中止。该方法此前仅被应用层以 mock 替身驱动，无领域侧断言。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class FamilyNodeDomainServiceSyncTest {

    private static final Long FAMILY_ID = 100L;

    private final FamilyNodeDomainService service = new FamilyNodeDomainService();

    @Test
    void cascadesOneGenerationPerParentChildEdge() {
        FamilyNode root = node(1L, 1);
        FamilyNode child = node(2L, 1);
        FamilyNode grandChild = node(3L, 1);

        List<FamilyNode> updated = service.syncDescendantGenerations(1L, 4,
                List.of(root, child, grandChild),
                List.of(parentChild(10L, 1L, 2L), parentChild(11L, 2L, 3L)));

        assertEquals(List.of(2L, 3L), updated.stream().map(FamilyNode::getId).toList());
        assertEquals(5, child.getGeneration());
        assertEquals(6, grandChild.getGeneration());
        assertEquals(1, root.getGeneration());
    }

    @Test
    void spouseOfDescendantSharesDescendantGenerationAndIsReported() {
        FamilyNode root = node(1L, 1);
        FamilyNode son = node(2L, 1);
        FamilyNode daughterInLaw = node(3L, 2);

        List<FamilyNode> updated = service.syncDescendantGenerations(1L, 2,
                List.of(root, son, daughterInLaw),
                List.of(parentChild(10L, 1L, 2L), spouse(11L, 2L, 3L)));

        assertEquals(List.of(2L, 3L), updated.stream().map(FamilyNode::getId).toList());
        assertEquals(3, son.getGeneration());
        assertEquals(3, daughterInLaw.getGeneration());
    }

    @Test
    void spouseEdgesAloneAreNotWalkedAsDescendantChain() {
        FamilyNode root = node(1L, 1);
        FamilyNode wife = node(2L, 2);
        FamilyNode outsider = node(3L, 1);

        List<FamilyNode> updated = service.syncDescendantGenerations(1L, 5,
                List.of(root, wife, outsider),
                List.of(spouse(10L, 1L, 2L), spouse(11L, 2L, 3L)));

        assertTrue(updated.isEmpty());
        assertEquals(1, root.getGeneration());
        assertEquals(2, wife.getGeneration());
        assertEquals(1, outsider.getGeneration());
    }

    @Test
    void visitedDescendantNotReprocessedThroughSecondParentEdge() {
        FamilyNode root = node(1L, 1);
        FamilyNode elder = node(2L, 1);
        FamilyNode younger = node(3L, 1);
        FamilyNode shared = node(4L, 1);

        List<FamilyNode> updated = service.syncDescendantGenerations(1L, 1,
                List.of(root, elder, younger, shared),
                List.of(parentChild(10L, 1L, 2L), parentChild(11L, 1L, 3L),
                        parentChild(12L, 2L, 4L), parentChild(13L, 3L, 4L)));

        assertEquals(List.of(2L, 3L, 4L), updated.stream().map(FamilyNode::getId).toList());
        assertEquals(3, shared.getGeneration());
    }

    @Test
    void danglingRelationEdgeStillTraversedWithoutRecordingMissingNode() {
        FamilyNode root = node(1L, 1);
        FamilyNode grandChild = node(3L, 1);
        List<FamilyRelation> relations = new ArrayList<>(
                List.of(parentChild(10L, 1L, 2L), parentChild(11L, 2L, 3L)));

        List<FamilyNode> updated = service.syncDescendantGenerations(1L, 1,
                List.of(root, grandChild), relations);

        assertEquals(List.of(3L), updated.stream().map(FamilyNode::getId).toList());
        assertEquals(3, grandChild.getGeneration());
    }

    @Test
    void rejectsDepthBeyondMaxGeneration() {
        FamilyNode root = node(1L, 1);
        FamilyNode child = node(2L, 1);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.syncDescendantGenerations(1L, FamilyTreeConsts.MAX_GENERATION_DEPTH,
                        List.of(root, child), List.of(parentChild(10L, 1L, 2L))));

        assertTrue(error.getMessage().contains("世代层级不能超过"));
        assertEquals(1, root.getGeneration());
        assertEquals(1, child.getGeneration());
    }

    private static FamilyNode node(Long id, int generation) {
        FamilyNode n = new FamilyNode();
        n.setId(id);
        n.setFamilyId(FAMILY_ID);
        n.setName("节点" + id);
        n.setGender(1);
        n.setGeneration(generation);
        return n;
    }

    private static FamilyRelation spouse(Long id, Long from, Long to) {
        return relation(id, from, to, RelationTypeEnum.SPOUSE.getCode());
    }

    private static FamilyRelation parentChild(Long id, Long from, Long to) {
        return relation(id, from, to, RelationTypeEnum.PARENT_CHILD.getCode());
    }

    private static FamilyRelation relation(Long id, Long from, Long to, Integer type) {
        FamilyRelation rel = new FamilyRelation();
        rel.setId(id);
        rel.setFamilyId(FAMILY_ID);
        rel.setFromNodeId(from);
        rel.setToNodeId(to);
        rel.setRelationType(type);
        return rel;
    }
}
