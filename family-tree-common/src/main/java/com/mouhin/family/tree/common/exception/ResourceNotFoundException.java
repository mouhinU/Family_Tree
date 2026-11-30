package com.mouhin.family.tree.common.exception;

/**
 * 资源不存在业务异常
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class ResourceNotFoundException extends BusinessException {

    public ResourceNotFoundException(String message) {
        super("NOT_FOUND", message, 404);
    }
}
