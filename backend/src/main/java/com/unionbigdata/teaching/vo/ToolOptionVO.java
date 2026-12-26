package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "可选工具")
public class ToolOptionVO {
    private Long id;
    private String toolCode;
    private String name;
    private String description;
    private String toolType;
    private Long mcpServerId;
    private String inputSchema;
    private Integer status;
}
