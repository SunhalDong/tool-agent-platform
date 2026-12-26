package com.unionbigdata.teaching.enums;

/**
 * 公开/私密：0 私密（仅自己可见），1 公开（所有用户可见）。
 */
public enum Visibility {

    PRIVATE(0),
    PUBLIC(1);

    private final int code;

    Visibility(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static boolean isValid(Integer code) {
        return code != null && (code == PRIVATE.code || code == PUBLIC.code);
    }

    public static boolean isPublic(Integer code) {
        return code != null && code == PUBLIC.code;
    }
}
