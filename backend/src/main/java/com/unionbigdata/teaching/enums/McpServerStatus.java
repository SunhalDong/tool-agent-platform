package com.unionbigdata.teaching.enums;

/**
 * mcp_server.status：0 禁用，1 启用，2 已归档（等同删除，不物理删行）。
 */
public enum McpServerStatus {

    DISABLED(0),
    ENABLED(1),
    ARCHIVED(2);

    private final int code;

    McpServerStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /** 是否可作为启用/禁用状态（0 或 1） */
    public static boolean isValidEnableStatus(Integer code) {
        return code != null && (code == DISABLED.code || code == ENABLED.code);
    }

    public static boolean isArchived(Integer code) {
        return code != null && code == ARCHIVED.code;
    }
}
