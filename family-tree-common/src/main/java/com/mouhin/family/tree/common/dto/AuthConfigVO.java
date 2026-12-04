package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 登录/注册页公开配置，前端在登录前据此决定注册入口显隐与验证码是否必填
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class AuthConfigVO {

    /**
     * 平台是否开放注册
     */
    private final Boolean registerEnabled;

    /**
     * 注册是否需要短信验证码
     */
    private final Boolean registerSmsVerify;

    /**
     * 是否开放短信验证码登录入口
     */
    private final Boolean smsLoginEnabled;
}
