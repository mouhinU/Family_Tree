package com.mouhin.family.tree.common.dto;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/**
 * 标记当前用户在族谱中位置（本人节点）的请求对象
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@Setter
public class MyNodeBindDTO {

    /**
     * 本人节点ID；为空表示取消标记
     */
    @Positive(message = "族人编号无效")
    private Long nodeId;
}
