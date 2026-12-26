package com.unionbigdata.teaching.enums;

/**
 * 启停状态：0 禁用，1 启用（用于 tool.status 等）。
 */
public enum EnableStatus {

    DISABLED(0),
    ENABLED(1);

    private final int code;

    EnableStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static boolean isValid(Integer code) {
        return code != null && (code == DISABLED.code || code == ENABLED.code);
    }

    public static boolean isEnabled(Integer code) {
        return code != null && code == ENABLED.code;
    }

    public static boolean isDisabled(Integer code) {
        return code != null && code == DISABLED.code;
    }
}
