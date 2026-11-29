package com.mouhin.family.tree.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 导航菜单实体
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class Menu {

    private Long id;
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
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Menu that = (Menu) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Menu{id=" + id + ", menuKey='" + menuKey + "', orderNo=" + orderNo + '}';
    }
}
