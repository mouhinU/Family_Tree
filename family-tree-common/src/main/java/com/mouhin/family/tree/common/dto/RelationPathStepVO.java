package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 关系路径单步明细（节点与指向下一节点的连接关系）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class RelationPathStepVO {

    /**
     * 节点ID
     */
    private final Long nodeId;

    /**
     * 节点姓名
     */
    private final String name;

    /**
     * 连接至下一节点的关系类型（末节点为空）
     */
    private final Integer relationType;

    /**
     * 连接至下一节点的关系ID（末节点为空）
     */
    private final Long relationId;
}
