package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 邀请码刷新结果（前端刷新家族设置面板与邀请弹窗中的邀请码文案）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class InviteCodeVO {

    /**
     * 刷新后的邀请码
     */
    private final String inviteCode;
}
