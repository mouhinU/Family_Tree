package com.mouhin.family.tree.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.EnumSet;
import java.util.Set;

/**
 * 菜单代码能力目录
 *
 * <p>role_menu 只能收窄可见性；本枚举是服务端渲染时的能力上限，数据库授权不能扩大它。</p>
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@AllArgsConstructor
public enum MenuCapabilityEnum {

    ACCOUNT("ACCOUNT", EnumSet.allOf(RoleKeyEnum.class)),
    FAMILY_READ("FAMILY_READ", EnumSet.of(RoleKeyEnum.FAMILY_OWNER,
            RoleKeyEnum.FAMILY_ADMIN, RoleKeyEnum.FAMILY_MEMBER)),
    FAMILY_MANAGER("FAMILY_MANAGER", EnumSet.of(RoleKeyEnum.FAMILY_OWNER,
            RoleKeyEnum.FAMILY_ADMIN)),
    PLATFORM_ADMIN("PLATFORM_ADMIN", EnumSet.of(RoleKeyEnum.PLATFORM_ADMIN));

    private final String code;
    private final Set<RoleKeyEnum> allowedRoles;

    /**
     * 判断角色是否具备代码能力
     *
     * @param role 菜单角色
     * @return 具备能力返回 true
     */
    public boolean allows(RoleKeyEnum role) {
        return role != null && allowedRoles.contains(role);
    }
}
