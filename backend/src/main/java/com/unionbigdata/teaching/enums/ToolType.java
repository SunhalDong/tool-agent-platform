package com.unionbigdata.teaching.enums;

/**
 * tool.tool_type：MCP、BUILTIN、CUSTOM。
 */
public enum ToolType {

    MCP("MCP"),
    BUILTIN("BUILTIN"),
    CUSTOM("CUSTOM");

    private final String code;

    ToolType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
