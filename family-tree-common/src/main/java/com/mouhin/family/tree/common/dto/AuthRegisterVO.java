package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 注册成功回执，仅回传新建账号ID，凭据由前端另行走登录流程
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class AuthRegisterVO {

    /**
     * 新注册账号ID
     */
    private final Long userId;
}
