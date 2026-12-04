package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 亲缘关系创建结果
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class RelationCreateVO {

    /**
     * 新建关系ID
     */
    private final Long relationId;
}
