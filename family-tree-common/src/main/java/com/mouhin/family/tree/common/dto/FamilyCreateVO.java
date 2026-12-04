package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 家族创建结果（家族ID同时由服务端写入会话，前端据此跳转首页）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class FamilyCreateVO {

    /**
     * 新建家族ID
     */
    private final Long familyId;
}
