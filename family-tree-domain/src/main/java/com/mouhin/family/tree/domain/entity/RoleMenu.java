package com.mouhin.family.tree.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 角色菜单授权实体
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class RoleMenu {

    private Long id;
    private String roleKey;
    private String menuKey;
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
        RoleMenu that = (RoleMenu) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "RoleMenu{id=" + id + ", roleKey='" + roleKey + "', menuKey='" + menuKey + "'}";
    }
}
