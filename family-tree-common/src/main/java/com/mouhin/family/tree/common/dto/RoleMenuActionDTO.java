package com.mouhin.family.tree.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 角色菜单操作请求对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class RoleMenuActionDTO {

    @NotBlank(message = "角色标识不能为空")
    @Size(max = 32, message = "角色标识长度不能超过32")
    private String roleKey;

    @Override
    public String toString() {
        return "RoleMenuActionDTO{roleKey='" + roleKey + "'}";
    }
}
