package com.mouhin.family.tree.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mouhin.family.tree.domain.entity.RoleMenu;
import com.mouhin.family.tree.domain.repository.RoleMenuRepository;
import com.mouhin.family.tree.infrastructure.converter.RoleMenuConverter;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleMenuDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.RoleMenuMapper;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 角色菜单仓储实现
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Repository
public class RoleMenuRepositoryImpl implements RoleMenuRepository {

    private final RoleMenuMapper mapper;

    public RoleMenuRepositoryImpl(RoleMenuMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<RoleMenu> findByRoleKey(String roleKey) {
        LambdaQueryWrapper<RoleMenuDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoleMenuDO::getRoleKey, roleKey).orderByAsc(RoleMenuDO::getId);
        return toDomainList(mapper.selectList(wrapper));
    }

    @Override
    public List<RoleMenu> findByRoleKeys(Collection<String> roleKeys) {
        if (roleKeys == null || roleKeys.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<RoleMenuDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(RoleMenuDO::getRoleKey, roleKeys).orderByAsc(RoleMenuDO::getId);
        return toDomainList(mapper.selectList(wrapper));
    }

    @Override
    public RoleMenu save(RoleMenu roleMenu) {
        RoleMenuDO doObj = RoleMenuConverter.toDO(roleMenu);
        mapper.insert(doObj);
        roleMenu.setId(doObj.getId());
        return roleMenu;
    }

    @Override
    public void removeByRoleKey(String roleKey) {
        LambdaQueryWrapper<RoleMenuDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoleMenuDO::getRoleKey, roleKey);
        mapper.delete(wrapper);
    }

    private List<RoleMenu> toDomainList(List<RoleMenuDO> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        return records.stream().map(RoleMenuConverter::toDomain).collect(Collectors.toList());
    }
}
