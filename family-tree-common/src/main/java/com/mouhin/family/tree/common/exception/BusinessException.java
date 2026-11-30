package com.mouhin.family.tree.common.exception;

import lombok.Getter;

/**
 * 业务异常
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Getter
public class BusinessException extends RuntimeException {

    private final String errorCode;
    private final int httpStatus;

    public BusinessException(String errorCode, String errorMessage, int httpStatus) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public BusinessException(String errorCode, String errorMessage) {
        this(errorCode, errorMessage, 400);
    }

    public BusinessException(String errorMessage) {
        this("BIZ_ERROR", errorMessage);
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
