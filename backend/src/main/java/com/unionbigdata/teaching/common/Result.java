package com.unionbigdata.teaching.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * 统一响应体。所有接口都返回该结构：
 * <pre>
 * { "code": "200", "msg": "success", "content": { ... } }
 * </pre>
 * code 为 "200" 表示成功，其余表示失败；content 为业务数据，失败时为 null。
 * 业务码及其默认提示统一由 {@link ErrorCode} 维护，本类不再重复定义错误码常量。
 */
@Data
@Accessors(chain = true)
@Schema(description = "统一响应体")
public class Result<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 42L;

    /** 成功响应的固定提示，保持既有接口约定（ErrorCode.SUCCESS 的 msg 为"成功"） */
    private static final String SUCCESS_MSG = "success";

    @Schema(description = "业务码，取值与含义见 ErrorCode 枚举（200 成功，其余为失败）", example = "200")
    private String code;

    @Schema(description = "提示信息", example = "success")
    private String msg;

    @Schema(description = "业务数据，失败时为 null")
    private T content;

    private Result(String code, String msg, T content) {
        this.code = code;
        this.msg = msg;
        this.content = content;
    }

    /** 成功，无数据 */
    public static Result<Void> ok() {
        return new Result<>(ErrorCode.SUCCESS.getCode(), SUCCESS_MSG, null);
    }

    /** 成功，携带数据 */
    public static <T> Result<T> ok(T content) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), SUCCESS_MSG, content);
    }

    /** 失败，使用标准业务错误码及其默认提示 */
    public static Result<Void> error(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMsg(), null);
    }

    /** 失败，使用标准业务错误码并自定义提示信息 */
    public static Result<Void> error(ErrorCode errorCode, String msg) {
        return new Result<>(errorCode.getCode(), msg, null);
    }

    /** 是否成功 */
    public boolean success() {
        return ErrorCode.SUCCESS.getCode().equals(this.code);
    }

}
