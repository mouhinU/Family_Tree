package com.mouhin.family.tree.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mouhin.family.tree.domain.entity.Role;
import com.mouhin.family.tree.domain.repository.RoleRepository;
import com.mouhin.family.tree.infrastructure.converter.RoleConverter;
import com.mouhin.family.tree.infrastructure.persistence.entity.RoleDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.RoleMapper;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 角色字典仓储实现
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Repository
public class RoleRepositoryImpl implements RoleRepository {

    private final RoleMapper mapper;

    public RoleRepositoryImpl(RoleMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Role> findAll() {
        LambdaQueryWrapper<RoleDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(RoleDO::getRoleWeight).orderByAsc(RoleDO::getId);
        return toDomainList(mapper.selectList(wrapper));
    }

    @Override
    public Role findByKey(String roleKey) {
        LambdaQueryWrapper<RoleDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoleDO::getRoleKey, roleKey).last("LIMIT 1");
        return RoleConverter.toDomain(mapper.selectOne(wrapper));
    }

    @Override
    public Role findByKeyForUpdate(String roleKey) {
        return RoleConverter.toDomain(mapper.selectByKeyForUpdate(roleKey));
    }

    private List<Role> toDomainList(List<RoleDO> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        return records.stream().map(RoleConverter::toDomain).collect(Collectors.toList());
    }
}
