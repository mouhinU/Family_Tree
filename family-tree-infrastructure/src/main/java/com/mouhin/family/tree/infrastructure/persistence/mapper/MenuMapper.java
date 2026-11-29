package com.mouhin.family.tree.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mouhin.family.tree.infrastructure.persistence.entity.MenuDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 菜单 Mapper 接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Mapper
public interface MenuMapper extends BaseMapper<MenuDO> {
}
