package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 时间线事件（前端按 {@code records} 渲染，仅消费 date / type / description）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class TimelineEventVO {

    /**
     * 事件日期（ISO 文本，无日期时为空串）
     */
    private final String date;

    /**
     * 事件类型：BIRTH / DEATH / MARRIAGE / ACTIVITY
     */
    private final String type;

    /**
     * 事件描述
     */
    private final String description;

    /**
     * 关联节点ID（关系事件为空）
     */
    private final Long nodeId;

    /**
     * 关联关系ID（节点事件为空）
     */
    private final Long relationId;

    /**
     * 是否新近生成（原 wire 键 isNew，因红线 #7 布尔字段不得加 is 前缀而改名；前端无消费方）
     */
    private final Boolean newlyAdded;

    /**
     * 时间线事件ID
     */
    private final Long id;

    /** 事件日期的农历串，时间线按该口径排序与展示 */
    private final String lunarDate;
}
