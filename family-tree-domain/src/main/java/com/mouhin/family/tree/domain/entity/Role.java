package com.mouhin.family.tree.domain.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 角色字典实体
 *
 * @p>角色只读字典来自 V42 role 表；角色绑定关系仍由家族成员记录与平台白名单裁决。</p>
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class Role {

    private Long id;
    private String roleKey;
    private String roleName;
    private String scopeType;
    private Integer roleWeight;
    private String remark;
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
        Role that = (Role) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Role{id=" + id + ", roleKey='" + roleKey + "'}";
    }
}
