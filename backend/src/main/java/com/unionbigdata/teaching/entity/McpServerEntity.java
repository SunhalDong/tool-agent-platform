package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mcp_server")
public class McpServerEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String name;
    private String description;
    private String transportType;
    private String url;
    private String command;
    private String args;
    /** STDIO 工作目录（PRD V1.0 安装方式 JSON 配置的 cwd 字段） */
    private String cwd;
    private String env;
    private Integer timeoutSeconds;
    private Integer status;
    /** 公开/私密：0 私密（仅自己可见），1 公开（所有用户可见）；PRD V1.0 增补 */
    private Integer isPublic;
    private String healthStatus;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime toolsSyncedAt;
    private String publishedVersion;
    private LocalDateTime publishedAt;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
