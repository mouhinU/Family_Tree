package com.mouhin.family.tree.common.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 角色菜单授权视图对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class RoleMenuVO {

    private String roleKey;
    private String roleName;
    private List<String> menuKeys = new ArrayList<>();

    @Override
    public String toString() {
        return "RoleMenuVO{roleKey='" + roleKey + "', menuCount=" + menuKeys.size() + '}';
    }
}
