package com.mouhin.family.tree.domain.gateway;

import com.mouhin.family.tree.domain.entity.AiEntryDraft;

/**
 * AI 聊天网关接口（端口）
 * <p>
 * 抽象大模型调用能力，由基础设施层提供实现（如 Spring AI）。
 * AI 功能未启用时，激活的实现应抛出 BusinessException。
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
public interface AiChatGateway {

    /**
     * 发送提示词并获取纯文本回答
     *
     * @param systemPrompt 系统提示词
     * @param userPrompt   用户提示词
     * @return 模型回复文本
     */
    String chat(String systemPrompt, String userPrompt);

    /**
     * 发送结构化录入提示词，把模型输出映射为领域草稿对象。
     * <p>
     * 端口只回传领域对象：响应 VO 的组装由应用层完成，调用方不得把 Web 契约类型
     * 交给网关序列化（台账 G28）。
     *
     * @param systemPrompt 系统提示词
     * @param userPrompt   要求模型按草稿字段返回 JSON 的用户提示词
     * @return AI 录入草稿，模型未返回的字段为 null
     */
    AiEntryDraft chatForEntryDraft(String systemPrompt, String userPrompt);
}
