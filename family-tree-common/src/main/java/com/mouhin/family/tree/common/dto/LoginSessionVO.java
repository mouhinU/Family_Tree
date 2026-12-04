package com.mouhin.family.tree.common.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 登录成功回执：会话属性、CSRF Token 与当前家族概要
 * <p>
 * 未加入家族时家族相关字段为空，前端据 {@code hasFamily} 跳转家族创建页。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class LoginSessionVO {

    /**
     * 登录账号ID
     */
    private final Long userId;

    /**
     * 昵称
     */
    private final String nickname;

    /**
     * 本次会话签发的 CSRF Token，写请求须原样回传
     */
    private final String csrfToken;

    /**
     * 是否已归属家族
     */
    private final Boolean hasFamily;

    /**
     * 是否因初始口令需要强制改密
     */
    private final Boolean mustChangePassword;

    /**
     * 是否平台管理员；wire 键保持 isSystemAdmin 以兼容既有前端（admin.js 读取该键）
     */
    @JsonProperty("isSystemAdmin")
    private final Boolean systemAdmin;

    /**
     * 当前家族ID，未加入家族时为空
     */
    private final Long familyId;

    /**
     * 当前家族名称，未加入家族时为空
     */
    private final String familyName;

    /**
     * 当前家族内的角色（OWNER/ADMIN/MEMBER），未加入家族时为空
     */
    private final String familyRole;
}
