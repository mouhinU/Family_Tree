package com.mouhin.family.tree.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 角色字典 Mapper 接口
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Mapper
public interface RoleMapper extends BaseMapper<RoleDO> {

    /**
     * 锁定并查询角色，避免角色菜单全量替换并发覆盖
     *
     * @param roleKey 角色标识
     * @return 角色数据对象
     */
    @Select("SELECT id, role_key, role_name, scope_type, role_weight, remark, "
            + "gmt_create AS create_time, gmt_modified AS update_time "
            + "FROM role WHERE role_key = #{roleKey} FOR UPDATE")
    RoleDO selectByKeyForUpdate(@Param("roleKey") String roleKey);
}
