package com.unionbigdata.teaching.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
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
    public Result<Void> business(BusinessException e) {
        log.warn("业务异常：{}", e.getMessage());
        return Result.error(e.getCode(), e.getMessage());
    }

    /** 参数校验异常：@Valid 校验 @RequestBody 失败时抛出，把各字段的错误信息拼接后返回 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> validation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return Result.error(Result.PARAM_ERROR_CODE, msg);
    }

    /** 请求参数格式错误：JSON 解析失败、路径/查询参数类型不对、缺少必填查询参数等，统一按规范返回 400 */
    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public Result<Void> badRequest(Exception e) {
        log.warn("请求参数错误：{}", e.getMessage());
        return Result.error(Result.PARAM_ERROR_CODE, "请求参数错误：" + e.getMessage());
    }

    /** 请求方法 / Content-Type 不支持：按参数错误返回 400，比落到底层 500 更明确 */
    @ExceptionHandler({HttpRequestMethodNotSupportedException.class, HttpMediaTypeNotSupportedException.class})
    public Result<Void> methodNotSupported(Exception e) {
        log.warn("请求方法或内容类型不支持：{}", e.getMessage());
        return Result.error(Result.PARAM_ERROR_CODE, "请求方法或内容类型不支持：" + e.getMessage());
    }

    /** 接口不存在：URL 写错时抛出，明确告诉前端请求的路径不对，而不是笼统的"服务器内部错误" */
    @ExceptionHandler(NoHandlerFoundException.class)
    public Result<Void> notFound(NoHandlerFoundException e) {
        log.warn("接口不存在：{}", e.getRequestURL());
        return Result.error(Result.NOT_FOUND_CODE, "接口不存在：" + e.getRequestURL());
    }

    /** 静态资源不存在：请求了不存在的静态文件路径时抛出 */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> resourceNotFound(NoResourceFoundException e) {
        log.warn("资源不存在：{}", e.getResourcePath());
        return Result.error(Result.NOT_FOUND_CODE, "资源不存在：" + e.getResourcePath());
    }

    /** 兜底：未预期的异常只记录完整日志，对外返回通用提示，不暴露内部细节 */
    @ExceptionHandler(Exception.class)
    public Result<Void> unexpected(Exception e) {
        log.error("未处理的异常", e);
        return Result.fail("服务器内部错误");
    }

}
