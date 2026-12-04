package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 族谱 JSON 导出结果（节点、关系及计数）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class DataExportVO {

    /**
     * 全部可见节点
     */
    private final List<FamilyNodeDTO> nodes;

    /**
     * 全部关系
     */
    private final List<FamilyRelationDTO> relations;

    /**
     * 节点数量
     */
    private final Integer nodeCount;

    /**
     * 关系数量
     */
    private final Integer relationCount;
}
