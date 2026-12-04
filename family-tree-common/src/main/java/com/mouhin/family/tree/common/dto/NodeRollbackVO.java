package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 节点版本回滚结果
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class NodeRollbackVO {

    /**
     * 回滚后生效的节点数据JSON
     */
    private final String nodeData;

    /**
     * 回滚来源的版本号
     */
    private final Integer versionId;
}
