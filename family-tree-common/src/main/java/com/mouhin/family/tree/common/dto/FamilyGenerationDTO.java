package com.mouhin.family.tree.common.dto;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 族谱辈分（世代名称）数据传输对象
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Getter
@Setter
public class FamilyGenerationDTO {

    private Long id;

    /**
     * 世代（从1开始）
     */
    @NotNull(message = "请填写世代")
    @Min(value = 1, message = "世代从第1世开始")
    @Max(value = FamilyTreeConsts.MAX_GENERATION_DEPTH, message = "世代超出上限")
    private Integer generation;

    /**
     * 辈分名称（字辈），空字符串表示清除该世代名称
     */
    @Size(max = FamilyTreeConsts.MAX_NAME_LENGTH, message = "辈分名称长度超出上限")
    private String name;
}
