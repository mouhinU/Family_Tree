package com.mouhin.family.tree.common.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 当前登录用户的会话资料：账号信息、节点绑定、CSRF Token 与当前家族概要
 * <p>
 * {@code email} / {@code phone} 仅下发给本人会话，不在成员列表等他人视图暴露；
 * 未加入家族时家族相关字段为空。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class CurrentUserVO {

    /**
     * 登录账号ID
     */
    private final Long userId;

    /**
     * 昵称
     */
    private final String nickname;

    /**
     * 性别（0未知 1男 2女，与 family_node.gender 同口径）
     */
    private final Integer gender;

    /**
     * 出生日期（阳历字符串）
     */
    private final String birthDate;

    /**
     * 农历出生日期（由阳历推导）
     */
    private final String lunarBirthDate;

    /**
     * 出生日期录入历法（1阳历 2阴历，未记录时为空）
     */
    private final Integer birthCalendar;

    /**
     * 邮箱，仅本人会话可见
     */
    private final String email;

    /**
     * 手机号，仅本人会话可见
     */
    private final String phone;

    /**
     * 当前家族内绑定的族谱节点ID，未标记时为空
     */
    private final Long nodeId;

    /**
     * 本次会话签发的 CSRF Token，写请求须原样回传
     */
    private final String csrfToken;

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
     * 是否已归属家族
     */
    private final Boolean hasFamily;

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

    /**
     * 当前家族邀请码，未加入家族时为空
     */
    private final String inviteCode;

    /**
     * 当前家族是否开放数据导出
     */
    private final Boolean dataExportEnabled;

    /**
     * 当前家族是否开放 GEDCOM 导入
     */
    private final Boolean gedcomImportEnabled;
}
