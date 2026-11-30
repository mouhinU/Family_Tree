package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.common.exception.AccessDeniedException;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.exception.ConflictException;
import com.mouhin.family.tree.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HTTP 错误契约测试
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsBusinessExceptionsToMatchingHttpStatus() {
        assertStatus(403, handler.handleBusinessException(new AccessDeniedException("无权查看")));
        assertStatus(404, handler.handleBusinessException(new ResourceNotFoundException("不存在")));
        assertStatus(409, handler.handleBusinessException(new ConflictException("已被修改")));
        assertStatus(409, handler.handleDuplicateKey(new DuplicateKeyException("duplicate")));
        assertStatus(400, handler.handleBusinessException(new BusinessException("参数错误")));
        assertStatus(500, handler.handleException(new IllegalStateException("failure")));
    }

    @Test
    void mapsUnsupportedMethodTo405() {
        assertStatus(405, handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("GET")));
    }

    private void assertStatus(int expected, ResponseEntity<?> response) {
        assertEquals(expected, response.getStatusCode().value());
    }
}
