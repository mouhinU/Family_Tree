package com.mouhin.family.tree.common.dto;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 批量更新节点颜色请求对象
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Getter
@Setter
public class ColorUpdateDTO {

    /**
     * 待标色的节点ID列表
     */
    @NotEmpty(message = "请选择要标注颜色的族人")
    @Size(max = FamilyTreeConsts.MAX_BATCH_SIZE, message = "单次标色的族人数量超出上限")
    private List<Long> nodeIds;

    /**
     * 颜色标签编码，取值由 {@code ColorLabelEnum} 白名单校验
     */
    @NotBlank(message = "请选择颜色标签")
    private String colorLabel;
}
