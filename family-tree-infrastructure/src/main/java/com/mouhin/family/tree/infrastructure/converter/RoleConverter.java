package com.mouhin.family.tree.infrastructure.converter;

import com.mouhin.family.tree.domain.entity.Role;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleDO;

/**
 * Role 转换器
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public final class RoleConverter {

    private RoleConverter() {
    }

    public static Role toDomain(RoleDO doObj) {
        if (doObj == null) {
            return null;
        }
        Role role = new Role();
        role.setId(doObj.getId());
        role.setRoleKey(doObj.getRoleKey());
        role.setRoleName(doObj.getRoleName());
        role.setScopeType(doObj.getScopeType());
        role.setRoleWeight(doObj.getRoleWeight());
        role.setRemark(doObj.getRemark());
        role.setCreateTime(doObj.getCreateTime());
        role.setUpdateTime(doObj.getUpdateTime());
        return role;
    }

    public static RoleDO toDO(Role role) {
        if (role == null) {
            return null;
        }
        RoleDO doObj = new RoleDO();
        doObj.setId(role.getId());
        doObj.setRoleKey(role.getRoleKey());
        doObj.setRoleName(role.getRoleName());
        doObj.setScopeType(role.getScopeType());
        doObj.setRoleWeight(role.getRoleWeight());
        doObj.setRemark(role.getRemark());
        doObj.setCreateTime(role.getCreateTime());
        doObj.setUpdateTime(role.getUpdateTime());
        return doObj;
    }
}
