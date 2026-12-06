package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器
 *
 * @author Family-Tree
 * @date 2026-07-30
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException e) {
        log.warn("Business exception: code={} message={}", e.getErrorCode(), e.getMessage());
        return ResponseEntity.status(e.getHttpStatus()).body(Result.fail(e.getHttpStatus(), e.getMessage()));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("Duplicate key conflict", e);
        return ResponseEntity.status(409).body(Result.fail(409, "数据已存在或发生冲突，请刷新后重试"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("Illegal argument: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.fail(400, e.getMessage()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResourceFound(NoResourceFoundException e) {
        log.debug("Resource not found: {}", e.getResourcePath());
        return ResponseEntity.notFound().build();
    }

    /**
     * 请求方法不被支持时返回 405；扫描器反复命中，不记 ERROR 堆栈。
     *
     * @param e 方法不匹配异常
     * @return 405 响应
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.debug("Unsupported request method: {}", e.getMessage());
        return ResponseEntity.status(405).body(Result.fail(405, "请求方法不被支持"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {}", message);
        return ResponseEntity.badRequest().body(Result.fail(400, message));
    }

    /**
     * 处理器方法级校验失败时返回 400：{@code @Valid} 标注的集合请求体（如
     * {@code List<XxxDTO>}）由 Spring 的 {@code HandlerMethodValidator} 抛出本异常，
     * 若不单独处理会落入兜底分支被记成 500 系统内部错误。
     *
     * @param e 方法校验异常
     * @return 400 响应
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Result<Void>> handleMethodValidation(HandlerMethodValidationException e) {
        String message = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream())
                .map(error -> error.getDefaultMessage() != null
                        ? error.getDefaultMessage() : error.toString())
                .collect(Collectors.joining("; "));
        log.warn("Handler method validation failed: {}", message);
        return ResponseEntity.badRequest().body(Result.fail(400, message));
    }

    /**
     * 路径变量 / 查询参数类型不匹配（如把数字 ID 端点写成 {@code /api/photo/abc}）时返回 400：
     * Spring 在参数绑定阶段抛出本异常，若不单独处理会落入兜底分支被记成 500 系统内部错误。
     * 日志只记参数名与目标类型，不回显请求原值（红线 #5）。
     *
     * @param e 参数类型不匹配异常
     * @return 400 响应
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("Request parameter type mismatch: name={} targetType={}", e.getName(),
                e.getParameter() != null ? e.getParameter().getParameterType().getSimpleName() : "unknown");
        return ResponseEntity.badRequest().body(Result.fail(400, "请求参数格式不正确"));
    }

    /**
     * 请求体无法解析（JSON 语法错误、字段类型不符）时返回 400。
     * Jackson 的异常文本会夹带请求原文片段，故日志只记最内层异常类型而不落 {@code getMessage()}，
     * 避免把用户提交内容写进日志（红线 #5）。
     *
     * @param e 请求体解析异常
     * @return 400 响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        log.warn("Malformed request body: {}", e.getMostSpecificCause().getClass().getSimpleName());
        return ResponseEntity.badRequest().body(Result.fail(400, "请求体格式不正确"));
    }

    /**
     * 必需的查询参数缺失时返回 400：{@code MissingServletRequestParameterException} 属本类子类，
     * 由该条覆盖；上传部件缺失是另一条继承链，见下方 {@code MissingServletRequestPartException} 处理。
     *
     * @param e 请求绑定异常
     * @return 400 响应
     */
    @ExceptionHandler(ServletRequestBindingException.class)
    public ResponseEntity<Result<Void>> handleRequestBinding(ServletRequestBindingException e) {
        log.warn("Missing request parameter: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.fail(400, "缺少必需的请求参数"));
    }

    /**
     * 上传部件缺失时返回 400：{@code MissingServletRequestPartException} 直接继承
     * {@code ServletException}，**不是** {@link ServletRequestBindingException} 的子类，故必须单列一条。
     *
     * @param e 上传部件缺失异常
     * @return 400 响应
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Result<Void>> handleMissingPart(MissingServletRequestPartException e) {
        log.warn("Missing upload part: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.fail(400, "缺少必需的上传文件"));
    }

    /**
     * 文件上传请求本身不合法（如以 JSON 调用 {@code multipart} 端点）时返回 400。
     *
     * @param e 上传请求异常
     * @return 400 响应
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Result<Void>> handleMultipart(MultipartException e) {
        log.warn("Invalid multipart request: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.fail(400, "请求不是有效的文件上传"));
    }

    /**
     * 请求体内容类型不被端点支持时返回 415：该情形属调用方用法错误而非服务端故障。
     *
     * @param e 内容类型不支持异常
     * @return 415 响应
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
        log.warn("Unsupported request content type: {}", e.getContentType());
        return ResponseEntity.status(415).body(Result.fail(415, "请求内容类型不被支持"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("Unexpected error: {}", e.getMessage(), e);
        return ResponseEntity.internalServerError().body(Result.fail(500, "系统内部错误"));
    }
}
