package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 邀请链接信息（邀请码、完整链接与所属家族ID）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class InviteLinkVO {

    /**
     * 当前邀请码
     */
    private final String inviteCode;

    /**
     * 可外部访问的邀请链接
     */
    private final String inviteUrl;

    /**
     * 家族ID
     */
    private final Long familyId;
}
