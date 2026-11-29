package com.mouhin.family.tree.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Optional;

/**
 * 导航菜单稳定标识目录
 *
 * <p>仅登记可由前端执行并由服务端能力断言的导航动作；工具栏、右键菜单与账号常驻控件不在内。</p>
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@AllArgsConstructor
public enum MenuKeyEnum {

    TIMELINE("TIMELINE", MenuCapabilityEnum.FAMILY_READ),
    RELATION_PATH("RELATION_PATH", MenuCapabilityEnum.FAMILY_READ),
    MESSAGE("MESSAGE", MenuCapabilityEnum.FAMILY_READ),
    PROFILE("PROFILE", MenuCapabilityEnum.ACCOUNT),
    FAMILY_SWITCH("FAMILY_SWITCH", MenuCapabilityEnum.ACCOUNT),
    GENERATION("GENERATION", MenuCapabilityEnum.FAMILY_READ),
    FAMILY("FAMILY", MenuCapabilityEnum.FAMILY_READ),
    HOME("HOME", MenuCapabilityEnum.ACCOUNT),
    FAMILY_PORTAL("FAMILY_PORTAL", MenuCapabilityEnum.ACCOUNT),
    INVITE("INVITE", MenuCapabilityEnum.FAMILY_READ),
    DEATH_ANNIVERSARY("DEATH_ANNIVERSARY", MenuCapabilityEnum.FAMILY_READ),
    BIRTHDAY("BIRTHDAY", MenuCapabilityEnum.FAMILY_READ),
    ANNIVERSARY("ANNIVERSARY", MenuCapabilityEnum.FAMILY_READ),
    ALBUM("ALBUM", MenuCapabilityEnum.FAMILY_READ),
    FORUM("FORUM", MenuCapabilityEnum.FAMILY_READ),
    CHAT("CHAT", MenuCapabilityEnum.FAMILY_READ),
    EVENT("EVENT", MenuCapabilityEnum.FAMILY_READ),
    EXPORT_PDF("EXPORT_PDF", MenuCapabilityEnum.FAMILY_READ),
    GEDCOM_EXPORT("GEDCOM_EXPORT", MenuCapabilityEnum.FAMILY_MANAGER),
    GEDCOM_IMPORT("GEDCOM_IMPORT", MenuCapabilityEnum.FAMILY_MANAGER),
    OPERATION_LOG("OPERATION_LOG", MenuCapabilityEnum.FAMILY_MANAGER),
    ADD_ROOT("ADD_ROOT", MenuCapabilityEnum.FAMILY_MANAGER),
    ADMIN("ADMIN", MenuCapabilityEnum.PLATFORM_ADMIN);

    private final String code;
    private final MenuCapabilityEnum capability;

    /**
     * 根据菜单标识查找枚举
     *
     * @param code 菜单标识
     * @return 匹配菜单，未知时返回空
     */
    public static Optional<MenuKeyEnum> findByCode(String code) {
        for (MenuKeyEnum menu : values()) {
            if (menu.code.equals(code)) {
                return Optional.of(menu);
            }
        }
        return Optional.empty();
    }
}
