package com.mouhin.family.tree.domain.service;

import com.mouhin.family.tree.common.enums.MenuKeyEnum;
import com.mouhin.family.tree.common.enums.RoleKeyEnum;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * 角色菜单领域服务
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Service
public class RoleMenuDomainService {

    /**
     * 返回角色默认菜单授权
     *
     * @param role 角色
     * @return 默认菜单标识列表
     */
    public List<MenuKeyEnum> defaultMenus(RoleKeyEnum role) {
        List<MenuKeyEnum> menus = new ArrayList<>(MenuKeyEnum.values().length);
        for (MenuKeyEnum menu : MenuKeyEnum.values()) {
            if (isDefaultGrant(role, menu)) {
                menus.add(menu);
            }
        }
        return menus;
    }

    private boolean isDefaultGrant(RoleKeyEnum role, MenuKeyEnum menu) {
        if (!menu.getCapability().allows(role)) {
            return false;
        }
        return switch (role) {
            case FAMILY_OWNER, FAMILY_ADMIN -> true;
            case FAMILY_MEMBER -> !EnumSet.of(MenuKeyEnum.GEDCOM_EXPORT, MenuKeyEnum.GEDCOM_IMPORT,
                    MenuKeyEnum.OPERATION_LOG, MenuKeyEnum.ADD_ROOT).contains(menu);
            case PLATFORM_ADMIN -> menu == MenuKeyEnum.ADMIN;
            case FAMILY_GUEST -> menu == MenuKeyEnum.HOME || menu == MenuKeyEnum.PROFILE
                    || menu == MenuKeyEnum.FAMILY_SWITCH;
        };
    }
}
