package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 两节点间最短关系路径结果
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class RelationPathVO {

    /**
     * 是否存在路径
     */
    private final Boolean found;

    /**
     * 无路径时的提示文案
     */
    private final String message;

    /**
     * 路径节点数
     */
    private final Integer pathLength;

    /**
     * 路径逐步明细（含节点名与相邻关系）
     */
    private final List<RelationPathStepVO> path;
}
