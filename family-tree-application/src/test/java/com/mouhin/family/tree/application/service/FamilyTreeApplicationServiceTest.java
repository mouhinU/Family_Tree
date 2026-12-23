package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.NodeDetailVO;
import com.mouhin.family.tree.common.dto.TreeNodeVO;
import com.mouhin.family.tree.common.enums.ColorLabelEnum;
import com.mouhin.family.tree.common.enums.RelationTypeEnum;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyNodeDetail;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.entity.FamilyTreeNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import com.mouhin.family.tree.domain.service.FamilyTreeDomainService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 族谱树形结构应用服务单元测试。
 * 覆盖：空树、普通父子结构、配偶挂载、血亲配偶、同胞排次、
 * 已故节点保留、离异丧偶改嫁、缓存命中与失效。
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@ExtendWith(MockitoExtension.class)
class FamilyTreeApplicationServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long FAMILY_ID = 100L;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private FamilyRelationRepository familyRelationRepository;

    @Mock
    private FamilyTreeDomainService familyTreeDomainService;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    /**
     * 假 Redis 存储：让 mock 具备 Redis 的读写与删除语义，否则缓存命中永远不成立
     */
    private final Map<String, Object> cacheStore = new HashMap<>();

    private FamilyTreeApplicationService familyTreeApplicationService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().doAnswer(invocation -> {
            cacheStore.put(invocation.getArgument(0), invocation.getArgument(1));
            return Boolean.TRUE;
        }).when(valueOperations).set(anyString(), any(), any(Duration.class));
        lenient().when(valueOperations.get(anyString()))
                .thenAnswer(invocation -> cacheStore.get(invocation.getArgument(0)));
        lenient().when(redisTemplate.delete(anyString()))
                .thenAnswer(invocation -> cacheStore.remove(invocation.<String>getArgument(0)) != null);
        familyTreeApplicationService = new FamilyTreeApplicationService(
                familyNodeRepository, familyRelationRepository,
                familyTreeDomainService, new SimpleMeterRegistry(), redisTemplate);
    }

    // ========== 领域视图 → 响应 VO 的字段映射（台账 G19 验收） ==========

    @Test
    void getFullTreeMapsEveryTreeNodeField() {
        FamilyTreeNode spouse = new FamilyTreeNode();
        spouse.setId(20L);
        spouse.setRelationId(300L);
        spouse.setDivorced(Boolean.FALSE);
        FamilyTreeNode bloodSpouse = new FamilyTreeNode();
        bloodSpouse.setId(21L);
        FamilyTreeNode formerSpouse = new FamilyTreeNode();
        formerSpouse.setId(22L);
        formerSpouse.setDivorced(Boolean.TRUE);
        FamilyTreeNode child = new FamilyTreeNode();
        child.setId(23L);

        FamilyTreeNode root = new FamilyTreeNode();
        root.setId(1L);
        root.setVersion(7);
        root.setName("蒙甲");
        root.setGender(1);
        root.setBirthDate("1950-05-06");
        root.setLunarBirthYear(1949);
        root.setDeathDate("2010-01-02");
        root.setGeneration(3);
        root.setColorLabel(ColorLabelEnum.DEFAULT.getCode());
        root.setBirthOrder(2);
        root.getSpouses().add(spouse);
        root.getBloodSpouses().add(bloodSpouse);
        root.getFormerSpouses().add(formerSpouse);
        root.getChildren().add(child);

        List<FamilyNode> nodes = List.of(node(1L, "蒙甲", 3));
        List<FamilyRelation> relations = List.of();
        stubTree(nodes, relations, List.of(root));

        TreeNodeVO vo = familyTreeApplicationService.getFullTree(FAMILY_ID).getFirst();

        assertEquals(1L, vo.getId());
        assertEquals(7, vo.getVersion());
        assertEquals("蒙甲", vo.getName());
        assertEquals(1, vo.getGender());
        assertEquals("1950-05-06", vo.getBirthDate());
        assertEquals(1949, vo.getLunarBirthYear());
        assertEquals("2010-01-02", vo.getDeathDate());
        assertEquals(3, vo.getGeneration());
        assertEquals(ColorLabelEnum.DEFAULT.getCode(), vo.getColorLabel());
        assertEquals(2, vo.getBirthOrder());
        assertEquals(20L, vo.getSpouses().getFirst().getId());
        assertEquals(300L, vo.getSpouses().getFirst().getRelationId());
        assertEquals(Boolean.FALSE, vo.getSpouses().getFirst().getDivorced());
        assertEquals(21L, vo.getBloodSpouses().getFirst().getId());
        assertEquals(22L, vo.getFormerSpouses().getFirst().getId());
        assertEquals(Boolean.TRUE, vo.getFormerSpouses().getFirst().getDivorced());
        assertEquals(23L, vo.getChildren().getFirst().getId());
    }

    @Test
    void getNodeDetailMapsEveryField() {
        FamilyNode target = node(1L, "蒙甲", 3);
        FamilyNodeDetail.SpouseRelation row = new FamilyNodeDetail.SpouseRelation();
        row.setNodeId(2L);
        row.setName("李妻");
        row.setRelationId(10L);
        row.setVersion(8);
        row.setDivorced(Boolean.TRUE);
        row.setWidowed(Boolean.FALSE);
        row.setMarriageDate("2000-01-01");
        row.setDivorceDate("2005-06-06");
        row.setMarriageCalendar(2);
        row.setDivorceCalendar(1);
        row.setBloodRelationLabel("亲表兄妹");

        FamilyNodeDetail detail = new FamilyNodeDetail();
        detail.setId(1L);
        detail.setVersion(7);
        detail.setName("蒙甲");
        detail.setGender(2);
        detail.setBirthDate("1950-05-06");
        detail.setDeathDate("2010-01-02");
        detail.setGeneration(3);
        detail.setBirthOrder(2);
        detail.setColorLabel(ColorLabelEnum.DEFAULT.getCode());
        detail.setRemark("族谱主编");
        detail.setLunarBirthDate("庚寅年三月二十");
        detail.setBirthCalendar(2);
        detail.setLunarDeathDate("二〇〇九年冬月十七");
        detail.setZi("子明");
        detail.setHao("静庵");
        detail.setHui("甲");
        detail.setGraveLocation("东山祖茔");
        detail.setSpouseName("外嫁王氏");
        detail.setSpouseOriginFamily("王氏家族");
        detail.getSpouses().add(row);
        detail.getBloodSpouses().add(row);
        detail.getFormerSpouses().add(row);

        when(familyNodeRepository.findById(1L)).thenReturn(target);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(target));
        when(familyRelationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of());
        when(familyTreeDomainService.buildNodeDetail(eq(target), any(), any()))
                .thenReturn(detail);

        NodeDetailVO vo = familyTreeApplicationService.getNodeDetail(FAMILY_ID, 1L);

        assertEquals(1L, vo.getId());
        assertEquals(7, vo.getVersion());
        assertEquals("蒙甲", vo.getName());
        assertEquals(2, vo.getGender());
        assertEquals("1950-05-06", vo.getBirthDate());
        assertEquals("2010-01-02", vo.getDeathDate());
        assertEquals(3, vo.getGeneration());
        assertEquals(2, vo.getBirthOrder());
        assertEquals(ColorLabelEnum.DEFAULT.getCode(), vo.getColorLabel());
        assertEquals("族谱主编", vo.getRemark());
        assertEquals("庚寅年三月二十", vo.getLunarBirthDate());
        assertEquals(2, vo.getBirthCalendar());
        assertEquals("二〇〇九年冬月十七", vo.getLunarDeathDate());
        assertEquals("子明", vo.getZi());
        assertEquals("静庵", vo.getHao());
        assertEquals("甲", vo.getHui());
        assertEquals("东山祖茔", vo.getGraveLocation());
        assertEquals("外嫁王氏", vo.getSpouseName());
        assertEquals("王氏家族", vo.getSpouseOriginFamily());

        NodeDetailVO.SpouseRelation mapped = vo.getSpouses().getFirst();
        assertEquals(2L, mapped.getNodeId());
        assertEquals("李妻", mapped.getName());
        assertEquals(10L, mapped.getRelationId());
        assertEquals(8, mapped.getVersion());
        assertEquals(Boolean.TRUE, mapped.getDivorced());
        assertEquals(Boolean.FALSE, mapped.getWidowed());
        assertEquals("2000-01-01", mapped.getMarriageDate());
        assertEquals(2, mapped.getMarriageCalendar());
        assertEquals("2005-06-06", mapped.getDivorceDate());
        assertEquals(1, mapped.getDivorceCalendar());
        assertEquals("亲表兄妹", mapped.getBloodRelationLabel());
        assertEquals(1, vo.getBloodSpouses().size());
        assertEquals(1, vo.getFormerSpouses().size());
    }

    // ========== 数据构造辅助 ==========

    private FamilyNode node(long id, String name, int generation) {
        FamilyNode n = new FamilyNode();
        n.setId(id);
        n.setUserId(USER_ID);
        n.setFamilyId(FAMILY_ID);
        n.setName(name);
        n.setGender(1);
        n.setGeneration(generation);
        n.setColorLabel(ColorLabelEnum.DEFAULT.getCode());
        return n;
    }

    private FamilyRelation relation(long fromNodeId, long toNodeId, int type) {
        FamilyRelation rel = new FamilyRelation();
        rel.setId(System.currentTimeMillis() + fromNodeId + toNodeId);
        rel.setUserId(USER_ID);
        rel.setFamilyId(FAMILY_ID);
        rel.setFromNodeId(fromNodeId);
        rel.setToNodeId(toNodeId);
        rel.setRelationType(type);
        return rel;
    }

    private FamilyRelation parentChild(long from, long to) {
        return relation(from, to, RelationTypeEnum.PARENT_CHILD.getCode());
    }

    private FamilyRelation spouse(long from, long to) {
        return relation(from, to, RelationTypeEnum.SPOUSE.getCode());
    }

    private void stubTree(List<FamilyNode> nodes, List<FamilyRelation> relations,
                          List<FamilyTreeNode> treeResult) {
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(nodes);
        when(familyRelationRepository.findByFamilyId(FAMILY_ID)).thenReturn(relations);
        when(familyTreeDomainService.buildTree(eq(nodes), eq(relations)))
                .thenReturn(treeResult);
    }

    // ========== 测试用例 ==========

    @Test
    void emptyTreeReturnsEmptyList() {
        List<FamilyTreeNode> emptyTree = new ArrayList<>();
        stubTree(new ArrayList<>(), new ArrayList<>(), emptyTree);

        List<TreeNodeVO> tree = familyTreeApplicationService.getFullTree(FAMILY_ID);

        assertNotNull(tree);
        assertTrue(tree.isEmpty());
    }

    @Test
    void simpleParentChildTreeBuildsCorrectly() {
        FamilyNode father = node(1L, "蒙父", 1);
        father.setDeathDate(LocalDate.of(2020, 5, 5));
        List<FamilyNode> nodes = List.of(father, node(2L, "蒙甲", 2), node(3L, "蒙乙", 2));
        List<FamilyRelation> relations = List.of(parentChild(1L, 2L), parentChild(1L, 3L));

        // 领域服务返回构建好的树（领域视图对象，由应用层转成响应 VO）
        FamilyTreeNode rootVO = new FamilyTreeNode();
        rootVO.setId(1L);
        rootVO.setName("蒙父");
        rootVO.setGeneration(1);
        rootVO.setDeathDate("2020-05-05");
        FamilyTreeNode child1 = new FamilyTreeNode();
        child1.setId(2L);
        child1.setName("蒙甲");
        child1.setGeneration(2);
        FamilyTreeNode child2 = new FamilyTreeNode();
        child2.setId(3L);
        child2.setName("蒙乙");
        child2.setGeneration(2);
        rootVO.getChildren().add(child1);
        rootVO.getChildren().add(child2);

        stubTree(nodes, relations, List.of(rootVO));

        List<TreeNodeVO> tree = familyTreeApplicationService.getFullTree(FAMILY_ID);

        assertEquals(1, tree.size(), "应只有一个根节点");
        TreeNodeVO root = tree.get(0);
        assertEquals(1L, root.getId());
        assertEquals(2, root.getChildren().size());
        assertEquals(2L, root.getChildren().get(0).getId());
        assertEquals(3L, root.getChildren().get(1).getId());
        assertEquals("2020-05-05", root.getDeathDate(),
                "已故节点的卒日期应完整映射到 VO");
    }

    @Test
    void satelliteSpouseAttachedWithMutualReference() {
        FamilyRelation marriage = spouse(1L, 2L);
        marriage.setMarriageDate(LocalDate.of(2000, 1, 1));
        List<FamilyNode> nodes = List.of(node(1L, "蒙夫", 1), node(2L, "李妻", 1));
        List<FamilyRelation> relations = List.of(marriage);

        // 领域服务返回含配偶的树
        FamilyTreeNode husbandVO = new FamilyTreeNode();
        husbandVO.setId(1L);
        husbandVO.setName("蒙夫");
        husbandVO.setGeneration(1);
        FamilyTreeNode wifeVO = new FamilyTreeNode();
        wifeVO.setId(2L);
        wifeVO.setName("李妻");
        wifeVO.setGeneration(1);
        wifeVO.setRelationId(marriage.getId());
        // 反向引用
        FamilyTreeNode reverseRef = new FamilyTreeNode();
        reverseRef.setId(1L);
        reverseRef.setName("蒙夫");
        reverseRef.setGeneration(1);
        wifeVO.getSpouses().add(reverseRef);
        husbandVO.getSpouses().add(wifeVO);

        stubTree(nodes, relations, List.of(husbandVO));

        List<TreeNodeVO> tree = familyTreeApplicationService.getFullTree(FAMILY_ID);

        assertEquals(1, tree.size());
        TreeNodeVO husband = tree.get(0);
        assertEquals(1L, husband.getId());
        assertEquals(1, husband.getSpouses().size());

        TreeNodeVO wife = husband.getSpouses().get(0);
        assertEquals(2L, wife.getId());
        assertEquals(marriage.getId(), wife.getRelationId(),
                "配偶 VO 应携带关系ID供前端绘制跨分支连线去重");

        // 配偶（妻子）的详情需能回显丈夫
        assertEquals(1, wife.getSpouses().size());
        assertEquals(1L, wife.getSpouses().get(0).getId());
    }

    @Test
    void getFullTreeUsesCacheUntilEvicted() {
        List<FamilyNode> nodes = List.of(node(1L, "蒙甲", 1));
        List<FamilyRelation> relations = new ArrayList<>();
        FamilyTreeNode rootVO = new FamilyTreeNode();
        rootVO.setId(1L);
        rootVO.setName("蒙甲");
        rootVO.setGeneration(1);
        List<FamilyTreeNode> treeResult = List.of(rootVO);

        stubTree(nodes, relations, treeResult);

        familyTreeApplicationService.getFullTree(FAMILY_ID);
        familyTreeApplicationService.getFullTree(FAMILY_ID);

        // 第二次读取应命中缓存，不再查库
        verify(familyNodeRepository, times(1)).findByFamilyId(FAMILY_ID);
        verify(familyRelationRepository, times(1)).findByFamilyId(FAMILY_ID);

        familyTreeApplicationService.evictFamilyTree(FAMILY_ID);
        familyTreeApplicationService.getFullTree(FAMILY_ID);

        // 失效后重新构建
        verify(familyNodeRepository, times(2)).findByFamilyId(FAMILY_ID);
        verify(familyRelationRepository, times(2)).findByFamilyId(FAMILY_ID);
    }
}
