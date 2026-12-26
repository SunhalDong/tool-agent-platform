package com.unionbigdata.teaching.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * 开发期的当前用户解析器。
 *
 * <p>目前还没有登录模块，统一从请求头 X-User-Id 获取当前用户；缺省为 1（dev_seed.sql 的
 * 开发账号）。后续接入登录/鉴权后，只需替换本类的实现，业务层不需要修改。</p>
 */
@Component
public class CurrentUserSupport {

    public static final String USER_ID_HEADER = "X-User-Id";
    private static final long DEFAULT_USER_ID = 1L;

    public Long requireUserId(HttpServletRequest request) {
        if (request == null) {
            return DEFAULT_USER_ID;
        }
        String raw = request.getHeader(USER_ID_HEADER);
        if (raw == null || raw.isBlank()) {
            return DEFAULT_USER_ID;
        }
        try {
            long id = Long.parseLong(raw.trim());
            if (id <= 0) {
                throw new BusinessException(ErrorCodes.BAD_REQUEST, "X-User-Id 必须是正整数");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCodes.BAD_REQUEST, "X-User-Id 格式不正确");
        }
    }
}
