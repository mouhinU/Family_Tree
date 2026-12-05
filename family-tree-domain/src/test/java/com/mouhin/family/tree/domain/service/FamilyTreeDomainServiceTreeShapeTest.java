package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilyTreeNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 族谱树挂载规则的特征测试（characterization test）。
 * <p>
 * 台账 G14 体量项拆分 {@code buildSubTree}（原 132 行）与 {@code buildSubTreeForNode} 前后的等价性锚点：
 * 入嫁方作卫星配偶并带反向引用、双本支血亲配偶各留本支、离异入前配偶组、丧偶仍在婚组、
 * 改嫁争议仅优先丈夫（关系ID最大）可挂载、子女按 birthOrder（null 末位）排序、已访问节点不再展开。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class FamilyTreeDomainServiceTreeShapeTest {

    private static final Long FAMILY_ID = 100L;

    private final FamilyTreeDomainService service = new FamilyTreeDomainService();

    @Test
    void marriedInSpouseHangsAsSatelliteWithReverseReference() {
        FamilyNode husband = node(1L, "蒙夫", 1, 1);
        FamilyNode wife = node(2L, "王氏", 1, null);

        List<FamilyTreeNode> tree = service.buildTree(List.of(husband, wife),
                List.of(spouse(10L, 1L, 2L)));

        assertEquals(1, tree.size());
        assertEquals(1L, tree.get(0).getId());
        FamilyTreeNode satellite = tree.get(0).getSpouses().get(0);
        assertEquals(2L, satellite.getId());
        assertEquals(10L, satellite.getRelationId());
        assertEquals(1L, satellite.getSpouses().get(0).getId());
        assertTrue(tree.get(0).getFormerSpouses().isEmpty());
        assertTrue(tree.get(0).getBloodSpouses().isEmpty());
    }

    @Test
    void bothNativeSpousesStayInTheirOwnBranches() {
        FamilyNode grandpa = node(500L, "蒙祖", 1, null);
        FamilyNode selfParent = node(200L, "蒙大伯", 2, 1);
        FamilyNode wifeParent = node(100L, "蒙二伯", 2, 2);
        FamilyNode self = node(1L, "蒙甲", 3, 1);
        FamilyNode cousinWife = node(2L, "表妹", 3, 1);
        List<FamilyNode> nodes = List.of(grandpa, selfParent, wifeParent, self, cousinWife);
        List<FamilyRelation> relations = new ArrayList<>(List.of(
                spouse(10L, 1L, 2L),
                parentChild(20L, 500L, 200L),
                parentChild(21L, 500L, 100L),
                parentChild(22L, 200L, 1L),
                parentChild(23L, 100L, 2L)));

        FamilyTreeNode root = service.buildTree(nodes, relations).get(0);
        FamilyTreeNode selfBranch = sub(root, 200L);
        FamilyTreeNode wifeBranch = sub(root, 100L);

        assertEquals(1, selfBranch.getChildren().size());
        assertEquals(2L, byId(selfBranch.getChildren(), 1L).getBloodSpouses().get(0).getId());
        assertEquals(10L, byId(selfBranch.getChildren(), 1L).getBloodSpouses().get(0).getRelationId());
        assertEquals(1L, byId(wifeBranch.getChildren(), 2L).getBloodSpouses().get(0).getId());
        assertTrue(byId(selfBranch.getChildren(), 1L).getSpouses().isEmpty());
        assertTrue(byId(wifeBranch.getChildren(), 2L).getSpouses().isEmpty());
    }

    @Test
    void divorcedSpouseGoesToFormerGroupInsteadOfSatellite() {
        FamilyNode husband = node(1L, "蒙夫", 1, 1);
        FamilyNode wife = node(2L, "前妻", 1, 2);
        FamilyRelation divorced = spouse(10L, 1L, 2L);
        divorced.setDivorced(true);

        FamilyTreeNode root = service.buildTree(List.of(husband, wife), List.of(divorced)).get(0);

        assertTrue(root.getSpouses().isEmpty());
        FamilyTreeNode former = root.getFormerSpouses().get(0);
        assertEquals(2L, former.getId());
        assertEquals(10L, former.getRelationId());
        assertTrue(Boolean.TRUE.equals(former.getDivorced()));
        assertTrue(Boolean.TRUE.equals(former.getSpouses().get(0).getDivorced()));
    }

    @Test
    void widowedSpouseStaysSatelliteAndIsNotRepeatedAsFormer() {
        FamilyNode husband = node(1L, "蒙夫", 1, 1);
        FamilyNode wife = node(2L, "亡妻", 1, 2);
        FamilyRelation marriage = spouse(10L, 1L, 2L);
        marriage.setWidowed(true);

        FamilyTreeNode root = service.buildTree(List.of(husband, wife), List.of(marriage)).get(0);

        assertEquals(1, root.getSpouses().size());
        assertEquals(2L, root.getSpouses().get(0).getId());
        assertTrue(root.getFormerSpouses().isEmpty());
    }

    @Test
    void contestedSpouseHangsOnlyOnPreferredHusband() {
        FamilyNode firstHusband = node(1L, "前夫", 1, null);
        FamilyNode wife = node(2L, "改嫁氏", 1, null);
        FamilyNode secondHusband = node(3L, "后夫", 1, null);

        List<FamilyTreeNode> tree = service.buildTree(List.of(firstHusband, wife, secondHusband),
                List.of(spouse(10L, 1L, 2L), spouse(11L, 3L, 2L)));

        FamilyTreeNode first = byId(tree, 1L);
        FamilyTreeNode second = byId(tree, 3L);
        assertTrue(first.getSpouses().isEmpty());
        assertEquals(2L, second.getSpouses().get(0).getId());
        assertEquals(11L, second.getSpouses().get(0).getRelationId());
    }

    @Test
    void childrenOrderedByBirthOrderWithNullsLast() {
        FamilyNode root = node(1L, "蒙父", 1, null);
        FamilyNode eldest = node(2L, "长子", 2, 1);
        FamilyNode unranked = node(3L, "失序", 2, null);
        FamilyNode secondSon = node(4L, "次子", 2, 2);
        List<FamilyRelation> relations = List.of(
                parentChild(10L, 1L, 2L), parentChild(11L, 1L, 3L), parentChild(12L, 1L, 4L));

        FamilyTreeNode treeRoot = service.buildTree(List.of(root, eldest, unranked, secondSon),
                relations).get(0);

        assertEquals(List.of(2L, 4L, 3L),
                treeRoot.getChildren().stream().map(FamilyTreeNode::getId).toList());
    }

    @Test
    void alreadyVisitedNodeIsNotExpandedTwice() {
        FamilyNode root = node(1L, "蒙祖", 1, null);
        FamilyNode elder = node(2L, "蒙大伯", 2, 1);
        FamilyNode younger = node(3L, "蒙二伯", 2, 2);
        FamilyNode sharedChild = node(4L, "过继子", 3, 1);
        List<FamilyRelation> relations = List.of(
                parentChild(10L, 1L, 2L), parentChild(11L, 1L, 3L),
                parentChild(12L, 2L, 4L), parentChild(13L, 3L, 4L));

        FamilyTreeNode treeRoot = service.buildTree(List.of(root, elder, younger, sharedChild),
                relations).get(0);

        assertEquals(4L, sub(treeRoot, 2L).getChildren().get(0).getId());
        FamilyTreeNode underYounger = sub(treeRoot, 3L).getChildren().get(0);
        assertEquals(4L, underYounger.getId());
        assertTrue(underYounger.getChildren().isEmpty());
    }

    @Test
    void subTreeForNodeHangsSpouseFromGivenRoot() {
        FamilyNode husband = node(1L, "蒙夫", 1, 1);
        FamilyNode wife = node(2L, "王氏", 1, 2);
        FamilyNode outsider = node(3L, "他支", 1, 3);

        FamilyTreeNode subTree = service.buildSubTreeForNode(husband,
                List.of(husband, wife, outsider), List.of(spouse(10L, 1L, 2L)));

        assertEquals(1L, subTree.getId());
        assertEquals(2L, subTree.getSpouses().get(0).getId());
        assertEquals(10L, subTree.getSpouses().get(0).getRelationId());
        assertTrue(subTree.getChildren().isEmpty());
    }

    private static FamilyTreeNode sub(FamilyTreeNode parent, Long childId) {
        return byId(parent.getChildren(), childId);
    }

    private static FamilyTreeNode byId(List<FamilyTreeNode> nodes, Long id) {
        return nodes.stream().filter(n -> n.getId().equals(id)).findFirst().orElseThrow();
    }

    private static FamilyNode node(Long id, String name, int generation, Integer birthOrder) {
        FamilyNode n = new FamilyNode();
        n.setId(id);
        n.setFamilyId(FAMILY_ID);
        n.setName(name);
        n.setGender(1);
        n.setGeneration(generation);
        n.setBirthOrder(birthOrder);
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
