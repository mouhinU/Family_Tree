package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 能力可用性，前端据此决定 AI 助手入口显隐
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class AiStatusVO {

    /**
     * 是否已配置且当前家族已开启 AI
     */
    private final Boolean configured;
}
