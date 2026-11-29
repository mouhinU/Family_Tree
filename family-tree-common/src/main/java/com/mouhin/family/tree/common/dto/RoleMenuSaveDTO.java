package com.mouhin.family.tree.common.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 角色菜单全量保存请求对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class RoleMenuSaveDTO {

    @NotBlank(message = "角色标识不能为空")
    @Size(max = 32, message = "角色标识长度不能超过32")
    private String roleKey;

    @Size(max = 100, message = "单角色菜单数量不能超过100")
    private List<String> menuKeys = new ArrayList<>();

    @Override
    public String toString() {
        return "RoleMenuSaveDTO{roleKey='" + roleKey + "', menuCount="
                + (menuKeys == null ? 0 : menuKeys.size()) + '}';
    }
}
