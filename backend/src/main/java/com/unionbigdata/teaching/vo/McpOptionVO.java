package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "可选 MCP 服务（含其工具）")
public class McpOptionVO {
    private Long id;
    private String name;
    private String description;
    private String transportType;
    private Integer status;
    private List<ToolOptionVO> tools = new ArrayList<>();
}
