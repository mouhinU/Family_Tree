package com.mouhin.family.tree.domain.entity;

import java.util.List;

/**
 * AI 结构化录入草稿（值对象：无标识、按字段值比较、不可变）。
 * <p>
 * 领域端口 {@code AiChatGateway} 的返回契约：大模型输出先映射成本草稿，再由应用层转成
 * 对外响应 VO，避免 Web 契约成为基础设施的序列化目标（台账 G28）。
 * 各字段名即提示词要求模型返回的 JSON 键，改动等于改变 LLM 解析行为。
 *
 * @param nodes     模型解析出的人物草稿，模型未返回该字段时为 null
 * @param relations 模型解析出的人物关系草稿，模型未返回该字段时为 null
 * @author Family-Tree
 * @date 2026-12-04
 */
public record AiEntryDraft(List<AiDraftNode> nodes, List<AiDraftRelation> relations) {

    /**
     * 人物草稿（值对象）：字段与智能录入 / OCR 解析提示词的 JSON 键一一对应
     *
     * @param gender 性别：1=男，2=女，0=未知
     */
    public record AiDraftNode(String name, Integer gender, String birthDate, String deathDate,
                              String lunarBirthDate, String lunarDeathDate, String zi, String hao,
                              String hui, String graveLocation, String spouseName,
                              String spouseOriginFamily, String remark) {
    }

    /**
     * 人物关系草稿（值对象）
     *
     * @param relationType 关系类型：1=亲子（fromName 为父母），2=夫妻，3=收养
     */
    public record AiDraftRelation(String fromName, String toName, Integer relationType,
                                  String marriageDate) {
    }
}
