package com.mouhin.family.tree.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.domain.repository.MenuRepository;
import com.mouhin.family.tree.infrastructure.converter.MenuConverter;
import com.mouhin.family.tree.infrastructure.persistence.entity.MenuDO;
import com.mouhin.family.tree.infrastructure.persistence.mapper.MenuMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 菜单仓储实现
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Repository
public class MenuRepositoryImpl implements MenuRepository {

    private final MenuMapper mapper;

    public MenuRepositoryImpl(MenuMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Menu> findAll() {
        return MenuConverter.toDomainList(mapper.selectList(orderedWrapper()));
    }

    @Override
    public List<Menu> findAllEnabled() {
        LambdaQueryWrapper<MenuDO> wrapper = orderedWrapper();
        wrapper.eq(MenuDO::getEnabled, 1);
        return MenuConverter.toDomainList(mapper.selectList(wrapper));
    }

    private LambdaQueryWrapper<MenuDO> orderedWrapper() {
        LambdaQueryWrapper<MenuDO> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByAsc(MenuDO::getOrderNo).orderByAsc(MenuDO::getId);
        return wrapper;
    }
}
