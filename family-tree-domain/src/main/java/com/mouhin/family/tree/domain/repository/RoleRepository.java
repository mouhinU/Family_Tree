package com.mouhin.family.tree.domain.repository;

import com.mouhin.family.tree.domain.entity.Role;

import java.util.List;

/**
 * 角色字典仓储接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public interface RoleRepository {

    /**
     * 查询全部角色，按权重降序排列
     *
     * @return 角色列表
     */
    List<Role> findAll();

    /**
     * 查询单个角色
     *
     * @param roleKey 角色标识
     * @return 角色实体，不存在返回 null
     */
    Role findByKey(String roleKey);

    /**
     * 锁定并查询单个角色，供角色菜单全量替换使用
     *
     * @param roleKey 角色标识
     * @return 角色实体，不存在返回 null
     */
    Role findByKeyForUpdate(String roleKey);
}
