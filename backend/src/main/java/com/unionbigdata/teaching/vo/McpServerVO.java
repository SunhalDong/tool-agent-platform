package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** MCP 服务出参：列表行与详情共用。 */
@Data
@Schema(description = "MCP 服务信息")
public class McpServerVO {

    private Long id;
    private Long userId;
    private String name;
    private String description;
    private String transportType;
    private String url;
    private String command;
    private List<String> args;
    @Schema(description = "STDIO 工作目录（JSON 配置的 cwd 字段）")
    private String cwd;
    private Map<String, String> env;
    private Integer timeoutSeconds;
    private Integer status;
    @Schema(description = "公开/私密：0 私密（仅自己可见），1 公开（所有用户可见）")
    private Integer isPublic;
    private String healthStatus;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime toolsSyncedAt;
    private String publishedVersion;
    private LocalDateTime publishedAt;
    private List<String> tags;
    private Long toolCount;
    @Schema(description = "拥有者名称（sys_user.nickname/username）")
    private String ownerName;
    @Schema(description = "外部应用关联数：挂载了该 MCP 服务的 Agent 数量（agent_mcp）")
    private Long agentCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
