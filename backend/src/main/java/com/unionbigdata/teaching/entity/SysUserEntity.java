package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * sys_user 用户表。
 */
@Data
@TableName("sys_user")
public class SysUserEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String username;

    /** 密码哈希（SHA-256 十六进制），登录校验使用 */
    private String password;

    private String nickname;
    private String email;
    private String avatar;

    /** 状态：0禁用，1正常 */
    private Integer status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** 展示名称：昵称优先，没有昵称用用户名 */
    public String displayName() {
        return nickname != null && !nickname.isBlank() ? nickname : username;
    }
}
