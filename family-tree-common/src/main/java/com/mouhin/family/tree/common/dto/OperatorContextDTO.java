package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 操作人上下文：把"谁在操作、从哪个客户端发起"随用例请求一起从接入层传到应用层
 *
 * <p>用于审计留痕与版本历史，不参与业务判定。请求侧只读，故不提供 setter。</p>
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class OperatorContextDTO {

    /**
     * 操作用户ID
     */
    private final Long userId;

    /**
     * 操作用户名（会话中的昵称快照，可为空串）
     */
    private final String username;

    /**
     * 客户端IP，无请求上下文时为 null
     */
    private final String ipAddress;
}
