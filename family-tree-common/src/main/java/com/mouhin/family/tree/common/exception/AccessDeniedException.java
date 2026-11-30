package com.mouhin.family.tree.common.exception;

/**
 * 权限不足业务异常
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class AccessDeniedException extends BusinessException {

    public AccessDeniedException(String message) {
        super("ACCESS_DENIED", message, 403);
    }
}
