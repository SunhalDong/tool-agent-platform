package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 工具出参。inputSchema 是解析后的 JSON 对象，方便前端直接展示参数结构。 */
@Data
@Schema(description = "工具信息")
public class ToolVO {

    private Long id;
    private String toolCode;
    private String name;
    private String description;
    private String toolType;
    private Long mcpServerId;
    private Object inputSchema;
    private Long usageCount;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

}
