package com.mouhin.family.tree.common.exception;

/**
 * 并发冲突业务异常
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
public class ConflictException extends BusinessException {

    public ConflictException(String message) {
        super("CONFLICT", message, 409);
    }
}
