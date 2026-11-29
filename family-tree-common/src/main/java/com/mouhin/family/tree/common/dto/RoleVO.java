package com.mouhin.family.tree.common.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 角色视图对象
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
@Getter
@Setter
public class RoleVO {

    private String roleKey;
    private String roleName;
    private String scopeType;
    private Integer roleWeight;
    private String remark;

    @Override
    public String toString() {
        return "RoleVO{roleKey='" + roleKey + "', roleName='" + roleName + "'}";
    }
}
