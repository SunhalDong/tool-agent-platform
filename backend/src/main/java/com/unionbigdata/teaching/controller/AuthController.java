package com.unionbigdata.teaching.controller;

import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IAuthService;
import com.unionbigdata.teaching.vo.AuthUserVO;
import com.unionbigdata.teaching.vo.LoginRequestVO;
import com.unionbigdata.teaching.vo.LoginVO;
import com.unionbigdata.teaching.vo.RegisterRequestVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户认证接口：注册、登录、退出、获取当前登录用户。
 */
@Tag(name = "用户认证")
@RestController
@RequestMapping("/api/v1/user")
public class AuthController {

    private final IAuthService authService;

    public AuthController(IAuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "用户注册", description = "注册成功后直接返回 token 与用户基本信息")
    @PostMapping("/register")
    public Result<LoginVO> register(@Valid @RequestBody RegisterRequestVO request) {
        return Result.ok(authService.register(request));
    }

    @Operation(summary = "用户登录", description = "校验用户名密码，content 返回 token 与用户基本信息")
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequestVO request) {
        return Result.ok(authService.login(request));
    }

    @Operation(summary = "获取当前用户信息")
    @GetMapping("/me")
    public Result<AuthUserVO> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return Result.ok(authService.me(extractToken(authorization)));
    }

    @Operation(summary = "用户退出", description = "使当前 token 失效")
    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(extractToken(authorization));
        return Result.ok();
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
