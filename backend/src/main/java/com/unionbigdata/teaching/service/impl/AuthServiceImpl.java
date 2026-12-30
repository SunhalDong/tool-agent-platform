package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.service.IAuthService;
import com.unionbigdata.teaching.vo.AuthUserVO;
import com.unionbigdata.teaching.vo.LoginRequestVO;
import com.unionbigdata.teaching.vo.LoginVO;
import com.unionbigdata.teaching.vo.RegisterRequestVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简单登录实现：
 * <ul>
 *   <li>用户名密码校验 sys_user 表，密码按 SHA-256 哈希比对；</li>
 *   <li>令牌保存在当前进程内存中，重启后失效，仅用于教学演示，生产应换成 JWT/Redis 等方案。</li>
 * </ul>
 */
@Service
public class AuthServiceImpl implements IAuthService {

    private static final int STATUS_ENABLED = 1;

    private final SysUserMapper sysUserMapper;

    /** token -> userId；当前进程内有效 */
    private final Map<String, Long> tokenStore = new ConcurrentHashMap<>();

    public AuthServiceImpl(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoginVO register(RegisterRequestVO request) {
        String username = request.getUsername().trim();
        SysUserEntity exists = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, username));
        if (exists != null) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在：" + username);
        }

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPassword(hashPassword(request.getPassword()));
        String nickname = request.getNickname() == null ? null : request.getNickname().trim();
        user.setNickname(nickname != null && !nickname.isBlank() ? nickname : username);
        user.setStatus(STATUS_ENABLED);
        sysUserMapper.insert(user);

        return issueToken(user);
    }

    @Override
    public LoginVO login(LoginRequestVO request) {
        String username = request.getUsername().trim();
        SysUserEntity user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, username));
        if (user == null || !hashPassword(request.getPassword()).equals(user.getPassword())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
        return issueToken(user);
    }

    /** 签发 token 并组装登录返回 */
    private LoginVO issueToken(SysUserEntity user) {
        String token = UUID.randomUUID().toString().replace("-", "");
        tokenStore.put(token, user.getId());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        return vo;
    }

    @Override
    public AuthUserVO me(String token) {
        Long userId = resolveUserId(token);
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            tokenStore.remove(token);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录状态已失效，请重新登录");
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
        AuthUserVO vo = new AuthUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        return vo;
    }

    @Override
    public void logout(String token) {
        if (token != null && !token.isBlank()) {
            tokenStore.remove(token);
        }
    }

    @Override
    public Long resolveUserId(String token) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录或身份认证失败");
        }
        Long userId = tokenStore.get(token);
        if (userId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录或登录已过期");
        }
        SysUserEntity user = sysUserMapper.selectById(userId);
        if (user == null) {
            tokenStore.remove(token);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录状态已失效，请重新登录");
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用");
        }
        return userId;
    }

    /** 与数据库种子账号保持一致：SHA-256 十六进制 */
    private String hashPassword(String rawPassword) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawPassword.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
