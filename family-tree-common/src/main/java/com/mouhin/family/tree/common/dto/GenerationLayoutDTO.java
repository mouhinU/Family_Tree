package com.mouhin.family.tree.common.dto;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

/**
 * 辈分管理行列布局 DTO
 *
 * @author Family-Tree
 * @date 2026-08-04
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GenerationLayoutDTO {

    /**
     * 列数
     */
    @NotNull(message = "请填写列数")
    @Min(value = 1, message = "列数至少为1")
    @Max(value = FamilyTreeConsts.MAX_GENERATION_DEPTH, message = "列数超出上限")
    private Integer cols;

    /**
     * 行数
     */
    @NotNull(message = "请填写行数")
    @Min(value = 1, message = "行数至少为1")
    @Max(value = FamilyTreeConsts.MAX_GENERATION_DEPTH, message = "行数超出上限")
    private Integer rows;
}
