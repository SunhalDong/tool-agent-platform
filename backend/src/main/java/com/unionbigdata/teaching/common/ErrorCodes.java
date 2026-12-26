package com.unionbigdata.teaching.common;

/**
 * 接口规范中的业务错误码。Result.code 沿用现有 String 约定。
 */
public final class ErrorCodes {

    private ErrorCodes() {
    }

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
    public static final String MCP_CONNECT_FAILED = "1006";
    public static final String TOOL_EXECUTE_FAILED = "1007";
    public static final String SKILL_LOAD_FAILED = "1008";
    public static final String AGENT_MAX_ROUNDS = "1009";
    public static final String MODEL_NOT_CONFIGURED = "1010";
}
