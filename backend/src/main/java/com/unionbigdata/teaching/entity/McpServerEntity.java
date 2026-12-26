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
    private String env;
    private Integer timeoutSeconds;
    private Integer status;
    private String healthStatus;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime toolsSyncedAt;
    private String publishedVersion;
    private LocalDateTime publishedAt;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
