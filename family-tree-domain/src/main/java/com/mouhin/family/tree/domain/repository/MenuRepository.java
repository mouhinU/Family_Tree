package com.mouhin.family.tree.domain.repository;

import com.mouhin.family.tree.domain.entity.Menu;

import java.util.List;

/**
 * 菜单仓储接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public interface MenuRepository {

    /**
     * 查询全部菜单，按渲染顺序排列
     *
     * @return 菜单列表
     */
    List<Menu> findAll();

    /**
     * 查询全部启用菜单，按渲染顺序排列
     *
     * @return 启用菜单列表
     */
    List<Menu> findAllEnabled();
}
