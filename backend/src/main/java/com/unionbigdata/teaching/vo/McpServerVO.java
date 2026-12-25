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
    private Map<String, String> env;
    private Integer timeoutSeconds;
    private Integer status;
    private String healthStatus;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime toolsSyncedAt;
    private String publishedVersion;
    private LocalDateTime publishedAt;
    private List<String> tags;
    private Long toolCount;
    @Schema(description = "是否平台内置（user_id=1 的平台预置服务），所有人可见、只读、可被 Agent 挂载")
    private Boolean builtin;
    @Schema(description = "当前用户是否可编辑/删除/测试/同步：本人创建的服务为 true；平台内置仅平台账号为 true")
    private Boolean editable;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
