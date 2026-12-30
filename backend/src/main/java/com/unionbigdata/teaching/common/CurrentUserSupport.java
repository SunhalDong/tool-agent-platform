package com.unionbigdata.teaching.common;

import com.unionbigdata.teaching.service.IAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * 当前登录用户解析器。
 *
 * <p>登录接口位于 {@code /api/v1/user/**}，登录成功后返回 token；业务接口通过
 * {@code Authorization: Bearer <token>} 携带该令牌。本类统一校验令牌并返回用户 ID，
 * 缺失或失效时抛 401，不再支持可伪造的 {@code X-User-Id}，也不再默认任何开发账号。</p>
 */
@Component
public class CurrentUserSupport {

    private final IAuthService authService;

    public CurrentUserSupport(IAuthService authService) {
        this.authService = authService;
    }

    /** 从 Authorization 头解析并校验当前登录用户 ID；未登录抛 401 */
    public Long requireUserId(HttpServletRequest request) {
        String authorization = request == null ? null : request.getHeader("Authorization");
        return authService.resolveUserId(extractToken(authorization));
    }

    /** 从 Authorization: Bearer xxx 中提取 token */
    private String extractToken(String authorization) {
        if (authorization == null) {
            return null;
        }
        String value = authorization.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            value = value.substring(7).trim();
        }
        return value.isBlank() ? null : value;
    }
}
