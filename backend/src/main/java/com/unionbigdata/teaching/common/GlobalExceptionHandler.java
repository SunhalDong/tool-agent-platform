package com.unionbigdata.teaching.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理：controller 抛出的异常在这里统一转成 {@link Result}，接口方法里不用逐个 try/catch。
 * <p>
 * 约定：HTTP 状态码固定 200，成败看 Result.code。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：消息来自代码里主动抛出的 BusinessException，可以直接返回给前端 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> business(HttpServletRequest request, BusinessException e) {
        log.warn("业务异常 [{}]：{}", e.getCode(), e.getMessage());
        return jsonError(request, Result.error(e.getErrorCode(), e.getMessage()));
    }

    /** 参数校验异常：@Valid 校验 @RequestBody 失败时抛出，把各字段的错误信息拼接后返回 400 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> validation(HttpServletRequest request, MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return jsonError(request, Result.error(ErrorCode.BAD_REQUEST, msg));
    }

    /** 请求参数缺失、类型错误、JSON 解析失败及约束校验失败，统一返回 400 */
    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            ConstraintViolationException.class
    })
    public ResponseEntity<Result<Void>> badRequest(HttpServletRequest request, Exception e) {
        log.warn("参数错误：{}", e.getMessage());
        String msg;
        if (e instanceof MissingServletRequestParameterException missing) {
            msg = "缺少参数：" + missing.getParameterName();
        } else if (e instanceof MethodArgumentTypeMismatchException mismatch) {
            msg = "参数格式错误：" + mismatch.getName();
        } else if (e instanceof HttpMessageNotReadableException) {
            msg = "请求体缺失或 JSON 格式错误";
        } else {
            msg = "参数校验失败";
        }
        return jsonError(request, Result.error(ErrorCode.BAD_REQUEST, msg));
    }

    /** 唯一键冲突 */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> duplicateKey(HttpServletRequest request, DuplicateKeyException e) {
        log.warn("数据重复：{}", e.getMessage());
        return jsonError(request, Result.error(ErrorCode.CONFLICT, "数据已存在或与现有记录冲突"));
    }

    /** 外键、CHECK 等数据完整性冲突 */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Result<Void>> dataIntegrity(HttpServletRequest request, DataIntegrityViolationException e) {
        log.warn("数据完整性约束失败：{}", e.getMessage());
        return jsonError(request, Result.error(ErrorCode.CONFLICT, "数据不符合约束或与现有记录冲突"));
    }

    /** 上传文件超过 spring.servlet.multipart 上限 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> maxUploadSize(HttpServletRequest request, MaxUploadSizeExceededException e) {
        log.warn("上传文件过大：{}", e.getMessage());
        return jsonError(request, Result.error(ErrorCode.BAD_REQUEST, "上传文件过大，请压缩后重试（单文件与总大小上限 100MB）"));
    }

    /** 接口不存在：URL 写错时抛出，返回 404 */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> notFound(HttpServletRequest request, NoHandlerFoundException e) {
        log.warn("接口不存在：{}", e.getRequestURL());
        return jsonError(request, Result.error(ErrorCode.NOT_FOUND, "接口不存在：" + e.getRequestURL()));
    }

    /** 静态资源不存在：请求了不存在的静态文件路径时抛出，返回 404 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> resourceNotFound(HttpServletRequest request, NoResourceFoundException e) {
        log.warn("资源不存在：{}", e.getResourcePath());
        return jsonError(request, Result.error(ErrorCode.NOT_FOUND, "资源不存在：" + e.getResourcePath()));
    }

    /** 兜底：未预期的异常只记录完整日志，对外返回 500 系统内部错误 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> unexpected(HttpServletRequest request, Exception e) {
        log.error("未处理的异常", e);
        return jsonError(request, Result.error(ErrorCode.INTERNAL_ERROR));
    }

    /**
     * 强制以 JSON 返回错误体，避免在 produces = text/event-stream 的 SSE 接口抛出异常时
     * 因内容协商失败返回空体 HTTP 500。
     */
    private ResponseEntity<Result<Void>> jsonError(HttpServletRequest request, Result<Void> body) {
        request.removeAttribute(HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}