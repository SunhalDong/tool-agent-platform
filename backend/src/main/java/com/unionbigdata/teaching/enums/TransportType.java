package com.unionbigdata.teaching.enums;

/**
 * MCP 传输方式：STDIO、STREAMABLE_HTTP、SSE。
 */
public enum TransportType {

    STDIO,
    STREAMABLE_HTTP,
    SSE;

    public String code() {
        return name();
    }

    public static TransportType fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        for (TransportType value : values()) {
            if (value.name().equalsIgnoreCase(code.trim())) {
                return value;
            }
        }
        return null;
    }
}
