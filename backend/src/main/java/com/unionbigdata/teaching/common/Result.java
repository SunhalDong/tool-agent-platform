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

<<<<<<< HEAD
    public static final String SUCCESS_CODE = "200";
    public static final String BAD_REQUEST_CODE = "400";
    public static final String UNAUTHORIZED_CODE = "401";
    public static final String FORBIDDEN_CODE = "403";
    public static final String NOT_FOUND_CODE = "404";
    public static final String CONFLICT_CODE = "409";
    public static final String FAIL_CODE = "500";
=======
    /** 通用状态码 */
    public static final String SUCCESS_CODE = "200";           // 成功
    public static final String PARAM_ERROR_CODE = "400";       // 参数错误
    public static final String UNAUTHORIZED_CODE = "401";      // 未登录或身份认证失败
    public static final String FORBIDDEN_CODE = "403";         // 无权限
    public static final String NOT_FOUND_CODE = "404";         // 接口不存在
    public static final String CONFLICT_CODE = "409";          // 资源冲突
    public static final String FAIL_CODE = "500";              // 系统内部错误

    /** 业务错误码 */
    public static final String AGENT_NOT_FOUND_CODE = "1001";  // Agent 不存在
    public static final String SKILL_NOT_FOUND_CODE = "1002";  // Skill 不存在
    public static final String TOOL_NOT_FOUND_CODE = "1003";   // Tool 不存在
    public static final String SKILL_NOT_BOUND_CODE = "1004";  // Skill 未绑定到当前 Agent
    public static final String TOOL_NOT_BOUND_CODE = "1005";   // Tool 未绑定到当前 Agent
    public static final String MCP_CONNECT_FAIL_CODE = "1006"; // MCP Server 连接失败
    public static final String TOOL_EXEC_FAIL_CODE = "1007";   // Tool 执行失败
    public static final String SKILL_LOAD_FAIL_CODE = "1008";  // Skill 加载失败
    public static final String AGENT_MAX_ROUND_CODE = "1009";  // Agent 执行超出最大轮数
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2

    public static final String SUCCESS_MSG = "success";
    public static final String FAIL_MSG = "fail";

<<<<<<< HEAD
    @Schema(description = "业务码：200 成功，400 参数错误，401 未认证，403 无权限，404 资源不存在，409 资源冲突，500 系统内部错误，1001~1009 业务错误", example = "200")
=======
    @Schema(description = "业务码：200 成功，400 参数错误，401 未登录或身份认证失败，403 无权限，404 接口不存在，409 资源冲突，500 系统内部错误，1001 Agent 不存在，1002 Skill 不存在，1003 Tool 不存在，1004 Skill 未绑定到当前 Agent，1005 Tool 未绑定到当前 Agent，1006 MCP Server 连接失败，1007 Tool 执行失败，1008 Skill 加载失败，1009 Agent 执行超出最大轮数", example = "200")
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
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
    public static <T> Result<T>  ok(T content) {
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

    /** 失败，使用标准业务错误码 */
    public static Result<Void> error(ErrorCode errorCode) {
        return error(errorCode.getCode(), errorCode.getMsg());
    }

    /** 失败，使用标准业务错误码并自定义提示信息 */
    public static Result<Void> error(ErrorCode errorCode, String msg) {
        return error(errorCode.getCode(), msg);
    }

    /** 是否成功 */
    public boolean success() {
        return SUCCESS_CODE.equals(this.code);
    }

}