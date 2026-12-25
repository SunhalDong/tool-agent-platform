package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * mcp_server 表：一个按 MCP 协议提供工具包的服务。
 * <p>
 * 连接配置只存这一份；服务下的工具存在 tool 表（通过 mcp_server_id 归属）。
 */
@Data
@TableName("mcp_server")
public class McpServerEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 拥有人 ID（sys_user.id） */
    private Long userId;

    private String name;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /** 传输方式：STDIO、STREAMABLE_HTTP、SSE */
    private String transportType;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String url;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String command;

    /** JSON 数组字符串，如 ["server.js"] */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String args;

    /** JSON 对象字符串，如 {"KEY":"VALUE"} */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String env;

    /** STDIO 工作目录（PRD：安装方式 JSON 配置的 cwd 字段） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String cwd;

    private Integer timeoutSeconds;

    /** 服务级状态（运行时生效）：0 禁用，1 启用，2 已归档（等同删除，不物理删行） */
    private Integer status;

    /** 公开/私密：0 私密（仅自己可见），1 公开（所有用户可见） */
    private Integer isPublic;

    /** 最近一次测试连接结果：ok / fail，空为未测试 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String healthStatus;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime lastCheckedAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime toolsSyncedAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String publishedVersion;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime publishedAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long updatedBy;

    /** 创建/更新时间由数据库维护，更新时不要显式写回旧值 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;

}
