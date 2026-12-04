package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 单个字段的版本差异
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class VersionDiffVO {

    /**
     * 差异字段名
     */
    private final String field;

    /**
     * 变更前的文本值，字段缺失时为 null
     */
    private final String before;

    /**
     * 变更后的文本值，字段缺失时为 null
     */
    private final String after;
}
