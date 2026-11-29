package com.mouhin.family.tree.infrastructure.converter;

import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleMenuDO;

/**
 * RoleMenu 转换器
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public final class RoleMenuConverter {

    private RoleMenuConverter() {
    }

    public static RoleMenu toDomain(RoleMenuDO doObj) {
        if (doObj == null) {
            return null;
        }
        RoleMenu roleMenu = new RoleMenu();
        roleMenu.setId(doObj.getId());
        roleMenu.setRoleKey(doObj.getRoleKey());
        roleMenu.setMenuKey(doObj.getMenuKey());
        roleMenu.setCreateTime(doObj.getCreateTime());
        roleMenu.setUpdateTime(doObj.getUpdateTime());
        return roleMenu;
    }

    public static RoleMenuDO toDO(RoleMenu roleMenu) {
        if (roleMenu == null) {
            return null;
        }
        RoleMenuDO doObj = new RoleMenuDO();
        doObj.setId(roleMenu.getId());
        doObj.setRoleKey(roleMenu.getRoleKey());
        doObj.setMenuKey(roleMenu.getMenuKey());
        doObj.setCreateTime(roleMenu.getCreateTime());
        doObj.setUpdateTime(roleMenu.getUpdateTime());
        return doObj;
    }
}
