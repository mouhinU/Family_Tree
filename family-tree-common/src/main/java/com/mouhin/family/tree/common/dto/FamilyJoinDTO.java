package com.mouhin.family.tree.common.dto;

import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 加入家族请求 DTO
 *
 * @author Family-Tree
 * @date 2026-08-03
 */
@Getter
@Setter
public class FamilyJoinDTO {

    /**
     * 邀请码
     */
    @NotBlank(message = "请输入邀请码")
    @Size(max = FamilyTreeConsts.INVITE_CODE_LENGTH, message = "邀请码长度不正确")
    private String inviteCode;
}
