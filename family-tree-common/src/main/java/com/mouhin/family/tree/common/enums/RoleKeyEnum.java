package com.mouhin.family.tree.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Optional;

/**
 * 菜单 RBAC 角色枚举
 *
 * <p>家族角色来自 family_member.role，平台角色来自配置白名单，未入族角色为查询派生态。</p>
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@AllArgsConstructor
public enum RoleKeyEnum {

    PLATFORM_ADMIN("PLATFORM_ADMIN", "平台管理员", "PLATFORM", 100),
    FAMILY_OWNER("FAMILY_OWNER", "族长", "FAMILY", 40),
    FAMILY_ADMIN("FAMILY_ADMIN", "家族管理员", "FAMILY", 30),
    FAMILY_MEMBER("FAMILY_MEMBER", "家族成员", "FAMILY", 20),
    FAMILY_GUEST("FAMILY_GUEST", "未入族用户", "ACCOUNT", 10);

    private final String code;
    private final String name;
    private final String scopeType;
    private final int weight;

    /**
     * 根据角色标识查找枚举
     *
     * @param code 角色标识
     * @return 匹配角色，未知时返回空
     */
    public static Optional<RoleKeyEnum> findByCode(String code) {
        for (RoleKeyEnum role : values()) {
            if (role.code.equals(code)) {
                return Optional.of(role);
            }
        }
        return Optional.empty();
    }

    /**
     * 将家族成员角色转换为菜单角色
     *
     * @param familyRole OWNER / ADMIN / MEMBER
     * @return 菜单角色
     */
    public static RoleKeyEnum fromFamilyRole(String familyRole) {
        return switch (familyRole) {
            case "OWNER" -> FAMILY_OWNER;
            case "ADMIN" -> FAMILY_ADMIN;
            case "MEMBER" -> FAMILY_MEMBER;
            default -> throw new IllegalArgumentException("未知的家族成员角色：" + familyRole);
        };
    }
}
