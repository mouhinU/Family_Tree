package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 人物节点创建结果（前端以 {@code nodeId} 续接收养、导入等两步操作）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class NodeCreateVO {

    /**
     * 新建节点ID
     */
    private final Long nodeId;
}
