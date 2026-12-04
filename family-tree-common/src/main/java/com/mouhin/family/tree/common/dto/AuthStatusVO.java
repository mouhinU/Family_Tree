package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 公开登录状态，仅表示当前会话是否已认证，不携带账号资料
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class AuthStatusVO {

    /**
     * 当前会话是否已登录
     */
    private final Boolean loggedIn;
}
