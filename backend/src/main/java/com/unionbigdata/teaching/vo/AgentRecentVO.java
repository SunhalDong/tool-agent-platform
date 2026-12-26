package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "最近使用的 Agent")
public class AgentRecentVO {
    @Schema(description = "最近使用记录ID（删除时用）")
    private Long id;
    @Schema(description = "Agent ID")
    private Long agentId;
    private String name;
    private String description;
    private String avatar;
    private Integer status;
    private Integer pinned;
    private LocalDateTime lastUsedAt;
}
