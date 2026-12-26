package com.unionbigdata.teaching.common;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 统一业务错误码枚举。
 */
@Schema(description = "业务错误码")
public enum ErrorCode {

    SUCCESS("200", "成功"),
    BAD_REQUEST("400", "参数错误"),
    UNAUTHORIZED("401", "未登录或身份认证失败"),
    FORBIDDEN("403", "无权限"),
    NOT_FOUND("404", "资源不存在"),
    CONFLICT("409", "资源冲突"),
    INTERNAL_ERROR("500", "系统内部错误"),

    AGENT_NOT_FOUND("1001", "Agent 不存在"),
    SKILL_NOT_FOUND("1002", "Skill 不存在"),
    TOOL_NOT_FOUND("1003", "Tool 不存在"),
    SKILL_NOT_BOUND("1004", "Skill 未绑定到当前 Agent"),
    TOOL_NOT_BOUND("1005", "Tool 未绑定到当前 Agent"),
    MCP_SERVER_CONNECT_FAILED("1006", "MCP Server 连接失败"),
    TOOL_EXECUTION_FAILED("1007", "Tool 执行失败"),
    SKILL_LOAD_FAILED("1008", "Skill 加载失败"),
    AGENT_MAX_ROUNDS_EXCEEDED("1009", "Agent 执行超出最大轮数"),
    MODEL_NOT_CONFIGURED("1010", "模型未配置");

    private final String code;
    private final String msg;

    ErrorCode(String code, String msg) {
        this.code = code;
        this.msg = msg;
    }

    public String getCode() {
        return code;
    }

    public String getMsg() {
        return msg;
    }

}
