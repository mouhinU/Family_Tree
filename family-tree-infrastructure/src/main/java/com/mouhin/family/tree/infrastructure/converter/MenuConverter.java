package com.mouhin.family.tree.infrastructure.converter;

import com.mouhin.family.tree.domain.entity.Menu;
import com.mouhin.family.tree.infrastructure.persistence.entity.MenuDO;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Menu 转换器
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
public final class MenuConverter {

    private MenuConverter() {
    }

    public static Menu toDomain(MenuDO doObj) {
        if (doObj == null) {
            return null;
        }
        Menu menu = new Menu();
        menu.setId(doObj.getId());
        menu.setMenuKey(doObj.getMenuKey());
        menu.setTitle(doObj.getTitle());
        menu.setIcon(doObj.getIcon());
        menu.setGroupKey(doObj.getGroupKey());
        menu.setRequiredCapability(doObj.getRequiredCapability());
        menu.setEnabled(doObj.getEnabled() != null && doObj.getEnabled() == 1);
        menu.setLocked(doObj.getLocked() != null && doObj.getLocked() == 1);
        menu.setDisableReason(doObj.getDisableReason());
        menu.setFamilyOverridable(doObj.getFamilyOverridable() != null && doObj.getFamilyOverridable() == 1);
        menu.setOrderNo(doObj.getOrderNo());
        menu.setCreateTime(doObj.getCreateTime());
        menu.setUpdateTime(doObj.getUpdateTime());
        return menu;
    }

    public static MenuDO toDO(Menu menu) {
        if (menu == null) {
            return null;
        }
        MenuDO doObj = new MenuDO();
        doObj.setId(menu.getId());
        doObj.setMenuKey(menu.getMenuKey());
        doObj.setTitle(menu.getTitle());
        doObj.setIcon(menu.getIcon());
        doObj.setGroupKey(menu.getGroupKey());
        doObj.setRequiredCapability(menu.getRequiredCapability());
        doObj.setEnabled(Boolean.TRUE.equals(menu.getEnabled()) ? 1 : 0);
        doObj.setLocked(Boolean.TRUE.equals(menu.getLocked()) ? 1 : 0);
        doObj.setDisableReason(menu.getDisableReason());
        doObj.setFamilyOverridable(Boolean.TRUE.equals(menu.getFamilyOverridable()) ? 1 : 0);
        doObj.setOrderNo(menu.getOrderNo());
        doObj.setCreateTime(menu.getCreateTime());
        doObj.setUpdateTime(menu.getUpdateTime());
        return doObj;
    }

    public static List<Menu> toDomainList(List<MenuDO> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        return records.stream().map(MenuConverter::toDomain).collect(Collectors.toList());
    }
}
