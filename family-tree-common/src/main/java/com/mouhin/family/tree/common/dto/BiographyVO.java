package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 人物传记（富文本）与乐观锁版本号，前端提交更新时回传 version
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class BiographyVO {

    /**
     * 所属节点ID
     */
    private final Long nodeId;

    /**
     * 传记富文本
     */
    private final String biography;

    /**
     * 节点当前版本号
     */
    private final Integer version;
}
