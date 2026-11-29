package com.mouhin.family.tree.domain.repository;

import com.mouhin.family.tree.domain.entity.RoleMenu;

import java.util.Collection;
import java.util.List;

/**
 * 角色菜单仓储接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public interface RoleMenuRepository {

    /**
     * 查询角色已授权菜单
     *
     * @param roleKey 角色标识
     * @return 授权列表
     */
    List<RoleMenu> findByRoleKey(String roleKey);

    /**
     * 查询多个角色已授权菜单
     *
     * @param roleKeys 角色标识集合
     * @return 授权列表
     */
    List<RoleMenu> findByRoleKeys(Collection<String> roleKeys);

    /**
     * 保存角色菜单授权
     *
     * @param roleMenu 授权实体
     * @return 保存后的授权
     */
    RoleMenu save(RoleMenu roleMenu);

    /**
     * 删除角色全部菜单授权
     *
     * @param roleKey 角色标识
     */
    void removeByRoleKey(String roleKey);
}
