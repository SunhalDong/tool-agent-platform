package com.unionbigdata.teaching.common;

import java.io.Serial;

/**
 * 业务异常：service 层遇到不满足业务规则的情况时抛出，
 * 由 {@link GlobalExceptionHandler} 统一转换成 {@link Result} 响应，controller 里不用写 try/catch。
 * <p>
 * 用法：throw new BusinessException("用户不存在");
 */
public class BusinessException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 42L;

    /** 业务码，默认 "500"；需要区分错误类型时可自定义 */
    private final String code;

    public BusinessException(String message) {
        this(Result.FAIL_CODE, message);
    }

    public BusinessException(ErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getMsg());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode.getCode(), message);
    }

    public BusinessException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

}
