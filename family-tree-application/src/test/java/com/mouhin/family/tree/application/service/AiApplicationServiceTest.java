package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.*;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.domain.entity.AiEntryDraft;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.entity.FamilyRelation;
import com.mouhin.family.tree.domain.gateway.AiChatGateway;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.repository.FamilyRelationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * AI 应用服务单元测试。
 * 覆盖：智能录入（正常/网关异常传播）、自然语言查询、家族故事（正常/节点不存在/家族不匹配）、
 * OCR 解析。大模型调用通过 mock AiChatGateway 隔离。
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
@ExtendWith(MockitoExtension.class)
class AiApplicationServiceTest {

    private static final Long FAMILY_ID = 100L;
    private static final Long NODE_ID = 10L;

    @Mock
    private FamilyNodeRepository familyNodeRepository;

    @Mock
    private FamilyRelationRepository familyRelationRepository;

    @Mock
    private FamilyTreeApplicationService familyTreeApplicationService;

    @Mock
    private AiChatGateway aiChatGateway;

    @InjectMocks
    private AiApplicationService aiApplicationService;

    // ========== 智能录入 ==========

    @Test
    void smartEntry_returnsStructuredResult() {
        when(aiChatGateway.chatForEntryDraft(anyString(), anyString()))
                .thenReturn(buildDraft("张三", "张小五"));

        AiSmartEntryDTO dto = new AiSmartEntryDTO();
        dto.setDescription("张三是张小五的父亲，张三生于1950年");
        AiSmartEntryVO result = aiApplicationService.smartEntry(FAMILY_ID, dto);

        assertNotNull(result);
        assertEquals(2, result.getNodes().size());
        assertEquals("张三", result.getNodes().get(0).getName());
        assertEquals(1, result.getRelations().size());

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(aiChatGateway).chatForEntryDraft(anyString(), promptCaptor.capture());
        assertTrue(promptCaptor.getValue().contains("张三是张小五的父亲"));
    }

    @Test
    void smartEntry_propagatesGatewayBusinessException() {
        when(aiChatGateway.chatForEntryDraft(anyString(), anyString()))
                .thenThrow(new BusinessException("AI 功能未启用，请在配置中设置 ai.llm.enabled=true"));

        AiSmartEntryDTO dto = new AiSmartEntryDTO();
        dto.setDescription("张三生于1950年");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aiApplicationService.smartEntry(FAMILY_ID, dto));
        assertTrue(ex.getMessage().contains("AI 功能未启用"));
    }

    // ========== 自然语言查询 ==========

    @Test
    void query_returnsAnswer() {
        TreeNodeVO root = new TreeNodeVO();
        root.setId(1L);
        root.setName("张三");
        root.setGender(1);
        root.setBirthDate("1950-01-01");
        when(familyTreeApplicationService.getFullTree(FAMILY_ID)).thenReturn(List.of(root));
        when(aiChatGateway.chat(anyString(), anyString())).thenReturn("最高辈分是张三");

        AiQueryDTO dto = new AiQueryDTO();
        dto.setQuestion("族谱里谁是最高辈分？");
        AiQueryVO result = aiApplicationService.query(FAMILY_ID, dto);

        assertEquals("最高辈分是张三", result.getAnswer());

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(aiChatGateway).chat(anyString(), promptCaptor.capture());
        assertTrue(promptCaptor.getValue().contains("张三"));
        assertTrue(promptCaptor.getValue().contains("族谱里谁是最高辈分？"));
    }

    @Test
    void query_emptyTree_buildsEmptySummary() {
        when(familyTreeApplicationService.getFullTree(FAMILY_ID)).thenReturn(List.of());
        when(aiChatGateway.chat(anyString(), anyString())).thenReturn("族谱数据为空");

        AiQueryDTO dto = new AiQueryDTO();
        dto.setQuestion("有几个人？");
        AiQueryVO result = aiApplicationService.query(FAMILY_ID, dto);

        assertEquals("族谱数据为空", result.getAnswer());
    }

    // ========== 家族故事 ==========

    @Test
    void generateStory_returnsStory() {
        FamilyNode node = buildNode(NODE_ID, FAMILY_ID, "张三");
        FamilyNode child = buildNode(11L, FAMILY_ID, "张小五");
        FamilyRelation relation = new FamilyRelation();
        relation.setFromNodeId(NODE_ID);
        relation.setToNodeId(11L);
        relation.setRelationType(1);

        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node);
        when(familyNodeRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(node, child));
        when(familyRelationRepository.findByFamilyId(FAMILY_ID)).thenReturn(List.of(relation));
        when(aiChatGateway.chat(anyString(), anyString())).thenReturn("张三，一位勤劳朴实的父亲……");

        AiStoryDTO dto = new AiStoryDTO();
        dto.setNodeId(NODE_ID);
        AiStoryVO result = aiApplicationService.generateStory(FAMILY_ID, dto);

        assertEquals("张三，一位勤劳朴实的父亲……", result.getStory());

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(aiChatGateway).chat(anyString(), promptCaptor.capture());
        assertTrue(promptCaptor.getValue().contains("张三"));
        assertTrue(promptCaptor.getValue().contains("张小五"));
    }

    @Test
    void generateStory_throwsWhenNodeNotFound() {
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(null);

        AiStoryDTO dto = new AiStoryDTO();
        dto.setNodeId(NODE_ID);

        assertThrows(BusinessException.class, () -> aiApplicationService.generateStory(FAMILY_ID, dto));
        verify(aiChatGateway, never()).chat(anyString(), anyString());
    }

    @Test
    void generateStory_throwsWhenNodeBelongsToOtherFamily() {
        FamilyNode node = buildNode(NODE_ID, 999L, "张三");
        when(familyNodeRepository.findById(NODE_ID)).thenReturn(node);

        AiStoryDTO dto = new AiStoryDTO();
        dto.setNodeId(NODE_ID);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aiApplicationService.generateStory(FAMILY_ID, dto));
        assertTrue(ex.getMessage().contains("节点不存在或无权访问"));
        verify(aiChatGateway, never()).chat(anyString(), anyString());
    }

    // ========== OCR 解析 ==========

    @Test
    void ocrParse_returnsStructuredResult() {
        when(aiChatGateway.chatForEntryDraft(anyString(), anyString()))
                .thenReturn(buildDraft("李四", "李小明"));

        AiOcrParseDTO dto = new AiOcrParseDTO();
        dto.setRecognizedText("四公李四，生于一九三二年，子小明");
        AiSmartEntryVO result = aiApplicationService.ocrParse(FAMILY_ID, dto);

        assertNotNull(result);
        assertEquals("李四", result.getNodes().get(0).getName());

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(aiChatGateway).chatForEntryDraft(anyString(), promptCaptor.capture());
        assertTrue(promptCaptor.getValue().contains("四公李四"));
    }

    // ========== 草稿到 VO 的字段映射（台账 G28 验收） ==========

    @Test
    void smartEntry_mapsEveryDraftFieldToVo() {
        AiEntryDraft.AiDraftNode node = new AiEntryDraft.AiDraftNode("张三", 1, "1950-01-01",
                "2020-03-04", "1949年腊月初一", "2020年二月初六", "字择成", "号松斋", "讳明",
                "村东祖坟", "李氏", "邻村李家", "少年过继");
        AiEntryDraft.AiDraftRelation relation = new AiEntryDraft.AiDraftRelation(
                "张三", "张小五", 2, "1970-05-06");
        when(aiChatGateway.chatForEntryDraft(anyString(), anyString()))
                .thenReturn(new AiEntryDraft(List.of(node), List.of(relation)));

        AiSmartEntryDTO dto = new AiSmartEntryDTO();
        dto.setDescription("张三");
        AiSmartEntryVO result = aiApplicationService.smartEntry(FAMILY_ID, dto);

        AiSmartEntryVO.AiNodeDTO mapped = result.getNodes().getFirst();
        assertEquals("张三", mapped.getName());
        assertEquals(1, mapped.getGender());
        assertEquals("1950-01-01", mapped.getBirthDate());
        assertEquals("2020-03-04", mapped.getDeathDate());
        assertEquals("1949年腊月初一", mapped.getLunarBirthDate());
        assertEquals("2020年二月初六", mapped.getLunarDeathDate());
        assertEquals("字择成", mapped.getZi());
        assertEquals("号松斋", mapped.getHao());
        assertEquals("讳明", mapped.getHui());
        assertEquals("村东祖坟", mapped.getGraveLocation());
        assertEquals("李氏", mapped.getSpouseName());
        assertEquals("邻村李家", mapped.getSpouseOriginFamily());
        assertEquals("少年过继", mapped.getRemark());

        AiSmartEntryVO.AiRelationDTO mappedRelation = result.getRelations().getFirst();
        assertEquals("张三", mappedRelation.getFromName());
        assertEquals("张小五", mappedRelation.getToName());
        assertEquals(2, mappedRelation.getRelationType());
        assertEquals("1970-05-06", mappedRelation.getMarriageDate());
    }

    @Test
    void smartEntry_keepsAbsentListsNull() {
        when(aiChatGateway.chatForEntryDraft(anyString(), anyString()))
                .thenReturn(new AiEntryDraft(null, null));

        AiSmartEntryDTO dto = new AiSmartEntryDTO();
        dto.setDescription("仅有一句描述");
        AiSmartEntryVO result = aiApplicationService.smartEntry(FAMILY_ID, dto);

        assertNull(result.getNodes());
        assertNull(result.getRelations());
    }

    // ========== 辅助方法 ==========

    private AiEntryDraft buildDraft(String parentName, String childName) {
        AiEntryDraft.AiDraftNode parent = new AiEntryDraft.AiDraftNode(parentName, 1, null, null,
                null, null, null, null, null, null, null, null, null);
        AiEntryDraft.AiDraftNode child = new AiEntryDraft.AiDraftNode(childName, 1, null, null,
                null, null, null, null, null, null, null, null, null);
        AiEntryDraft.AiDraftRelation relation = new AiEntryDraft.AiDraftRelation(
                parentName, childName, 1, null);
        return new AiEntryDraft(List.of(parent, child), List.of(relation));
    }

    private FamilyNode buildNode(Long id, Long familyId, String name) {
        FamilyNode node = new FamilyNode();
        node.setId(id);
        node.setFamilyId(familyId);
        node.setName(name);
        node.setGender(1);
        return node;
    }
}
