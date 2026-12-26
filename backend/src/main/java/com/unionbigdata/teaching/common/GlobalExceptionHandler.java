package com.unionbigdata.teaching.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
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
        return jsonError(request, Result.error(e.getCode(), e.getMessage()));
    }

    /** 参数校验异常：@Valid 校验 @RequestBody 失败时抛出，返回 400 参数错误 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> validation(HttpServletRequest request, MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
<<<<<<< HEAD
        return jsonError(request, Result.error(ErrorCode.BAD_REQUEST, msg));
=======
        return Result.error(Result.PARAM_ERROR_CODE, msg);
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
    }

    /** 请求参数缺失、类型错误或 JSON 解析失败，统一返回 400 参数错误 */
    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<Result<Void>> badRequest(HttpServletRequest request, Exception e) {
        log.warn("参数错误：{}", e.getMessage());
        return jsonError(request, Result.error(ErrorCode.BAD_REQUEST, "参数错误：" + e.getMessage()));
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
