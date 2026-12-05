package com.mouhin.family.tree.domain.entity;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * AI 录入草稿值对象的 JSON 映射测试。
 * <p>
 * 端口收窄后，基础设施层要把大模型返回的 JSON 直接反序列成本记录（台账 G28），
 * 故在此固定「字段名即 JSON 键」的契约：改字段名等于改 LLM 解析行为，须同步提示词。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class AiEntryDraftTest {

    private static final JsonMapper objectMapper = JsonMapper.builder().build();

    @Test
    void deserializesLlmStylePayload() {
        String json = "{\"nodes\":[{\"name\":\"张三\",\"gender\":1,\"birthDate\":\"1950-01-01\","
                + "\"deathDate\":null,\"lunarBirthDate\":\"1949年腊月初一\",\"lunarDeathDate\":null,"
                + "\"zi\":\"择成\",\"hao\":\"松斋\",\"hui\":\"明\",\"graveLocation\":\"村东祖坟\","
                + "\"spouseName\":\"李氏\",\"spouseOriginFamily\":\"邻村李家\",\"remark\":\"少年过继\"}],"
                + "\"relations\":[{\"fromName\":\"张三\",\"toName\":\"张小五\",\"relationType\":1,"
                + "\"marriageDate\":null}]}";

        AiEntryDraft draft = objectMapper.readValue(json, AiEntryDraft.class);

        AiEntryDraft.AiDraftNode node = draft.nodes().getFirst();
        assertEquals("张三", node.name());
        assertEquals(1, node.gender());
        assertEquals("1950-01-01", node.birthDate());
        assertEquals("1949年腊月初一", node.lunarBirthDate());
        assertEquals("择成", node.zi());
        assertEquals("邻村李家", node.spouseOriginFamily());
        assertEquals("少年过继", node.remark());
        assertNull(node.deathDate());

        AiEntryDraft.AiDraftRelation relation = draft.relations().getFirst();
        assertEquals("张小五", relation.toName());
        assertEquals(1, relation.relationType());
        assertNull(relation.marriageDate());
    }

    @Test
    void absentSectionsStayNull() {
        AiEntryDraft draft = objectMapper.readValue("{}", AiEntryDraft.class);

        assertNull(draft.nodes());
        assertNull(draft.relations());
    }

    @Test
    void equalsComparesByFieldValues() {
        AiEntryDraft.AiDraftNode left = new AiEntryDraft.AiDraftNode("张三", 1, null, null,
                null, null, null, null, null, null, null, null, null);
        AiEntryDraft.AiDraftNode right = new AiEntryDraft.AiDraftNode("张三", 1, null, null,
                null, null, null, null, null, null, null, null, null);

        assertEquals(new AiEntryDraft(List.of(left), null),
                new AiEntryDraft(List.of(right), null));
    }
}
