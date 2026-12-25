package com.unionbigdata.teaching.common;

/**
 * 业务错误码（来源于团队《接口规范》的「业务错误码」表）。
 * <p>
 * 统一放在 Result.code 字段里返回：200 成功；4xx 通用错误；5xx 系统错误；1001~1009 业务错误。
 */
public final class ErrorCodes {

    private ErrorCodes() {
    }

    public static final String SUCCESS = "200";
    public static final String BAD_REQUEST = "400";
    public static final String UNAUTHORIZED = "401";
    public static final String FORBIDDEN = "403";
    public static final String NOT_FOUND = "404";
    public static final String CONFLICT = "409";
    public static final String INTERNAL_ERROR = "500";

    public static final String AGENT_NOT_FOUND = "1001";
    public static final String SKILL_NOT_FOUND = "1002";
    public static final String TOOL_NOT_FOUND = "1003";
    public static final String SKILL_NOT_BOUND = "1004";
    public static final String TOOL_NOT_BOUND = "1005";
    public static final String MCP_SERVER_CONNECT_FAILED = "1006";
    public static final String TOOL_EXEC_FAILED = "1007";
    public static final String SKILL_LOAD_FAILED = "1008";
    public static final String AGENT_MAX_ROUNDS_EXCEEDED = "1009";

}
