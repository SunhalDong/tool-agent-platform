package com.unionbigdata.teaching.common;

import java.io.Serial;
import java.util.Objects;

/**
 * 业务异常：service 层遇到不满足业务规则的情况时抛出，
 * 由 {@link GlobalExceptionHandler} 统一转换成 {@link Result} 响应，controller 里不用写 try/catch。
 * <p>
 * 错误码统一使用 {@link ErrorCode}，避免散落字符串导致与错误码定义不一致。
 * <pre>
 * throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在，id=" + id);
 * throw new BusinessException("用户不存在"); // 默认 500 系统内部错误
 * </pre>
 */
public class BusinessException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 42L;

    /** 业务错误码 */
    private final ErrorCode errorCode;

    public BusinessException(String message) {
        this(ErrorCode.INTERNAL_ERROR, message);
    }

    public BusinessException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "errorCode 不能为空").getMsg());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode 不能为空");
    }

    /** 业务错误码枚举 */
    public ErrorCode getErrorCode() {
        return errorCode;
    }

    /** 业务码字符串，兼容只需要 code 的调用方 */
    public String getCode() {
        return errorCode.getCode();
    }

}
