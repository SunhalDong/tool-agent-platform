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
 */
@Data
@Accessors(chain = true)
@Schema(description = "统一响应体")
public class Result<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 42L;

    public static final String SUCCESS_CODE = "200";
    public static final String FAIL_CODE = "500";
    public static final String NOT_FOUND_CODE = "404";

    public static final String SUCCESS_MSG = "success";
    public static final String FAIL_MSG = "fail";

    @Schema(description = "业务码：200 成功，404 接口不存在，500 失败", example = "200")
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
        return new Result<>(SUCCESS_CODE, SUCCESS_MSG, null);
    }

    /** 成功，携带数据 */
    public static <T> Result<T> ok(T content) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MSG, content);
    }

    /** 失败，默认提示 "fail" */
    public static Result<Void> fail() {
        return fail(FAIL_MSG);
    }

    /** 失败，自定义提示信息 */
    public static Result<Void> fail(String msg) {
        return error(FAIL_CODE, msg);
    }

    /** 失败，自定义业务码与提示信息 */
    public static Result<Void> error(String code, String msg) {
        return new Result<>(code, msg, null);
    }

    /** 是否成功 */
    public boolean success() {
        return SUCCESS_CODE.equals(this.code);
    }

}
