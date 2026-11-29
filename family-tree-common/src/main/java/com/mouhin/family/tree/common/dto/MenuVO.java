package com.mouhin.family.tree.common.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 菜单视图对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class MenuVO {

    private String menuKey;
    private String title;
    private String icon;
    private String groupKey;
    private String requiredCapability;
    private Boolean enabled;
    private Boolean locked;
    private String disableReason;
    private Boolean familyOverridable;
    private Integer orderNo;

    @Override
    public String toString() {
        return "MenuVO{menuKey='" + menuKey + "', title='" + title + "', orderNo=" + orderNo + '}';
    }
}
