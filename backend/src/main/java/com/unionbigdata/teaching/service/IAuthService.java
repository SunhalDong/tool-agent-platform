package com.unionbigdata.teaching.service;

import com.unionbigdata.teaching.vo.AuthUserVO;
import com.unionbigdata.teaching.vo.LoginRequestVO;
import com.unionbigdata.teaching.vo.LoginVO;
import com.unionbigdata.teaching.vo.RegisterRequestVO;

/**
 * 用户认证服务：注册、登录、令牌校验与退出登录。
 */
public interface IAuthService {

    /** 注册新用户并直接签发登录令牌 */
    LoginVO register(RegisterRequestVO request);

    /** 校验用户名密码并签发登录令牌 */
    LoginVO login(LoginRequestVO request);

    /** 根据令牌查询当前登录用户 */
    AuthUserVO me(String token);

    /** 根据令牌解析当前登录用户 ID；缺失或失效时抛 401 */
    Long resolveUserId(String token);

    /** 注销令牌；token 为空或不存在时静默忽略 */
    void logout(String token);
}
