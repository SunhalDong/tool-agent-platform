package com.unionbigdata.teaching.enums;

/**
 * mcp_server.health_status：ok 可用，fail 异常；null/空 表示待检测。
 */
public enum HealthStatus {

    OK("ok"),
    FAIL("fail");

    /** 状态筛选专用：health=none 表示 health_status IS NULL（待检测） */
    public static final String FILTER_NONE = "none";

    private final String code;

    HealthStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static HealthStatus fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (HealthStatus value : values()) {
            if (value.code.equalsIgnoreCase(code.trim())) {
                return value;
            }
        }
        return null;
    }
}
