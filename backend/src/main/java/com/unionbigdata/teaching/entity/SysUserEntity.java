package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * sys_user 表（只映射 MCP 模块需要的字段：校验用户是否存在、展示拥有者名称）。
 * 完整的用户/登录模块由其他成员负责，这里避免用 JdbcTemplate 手写 SQL。
 */
@Data
@TableName("sys_user")
public class SysUserEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String username;

    private String nickname;

    /** 展示名称：昵称优先，没有昵称用用户名 */
    public String displayName() {
        return nickname != null && !nickname.isBlank() ? nickname : username;
    }
}
