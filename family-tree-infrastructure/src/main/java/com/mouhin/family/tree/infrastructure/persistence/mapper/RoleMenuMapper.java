package com.mouhin.family.tree.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleMenuDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色菜单 Mapper 接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Mapper
public interface RoleMenuMapper extends BaseMapper<RoleMenuDO> {
}
