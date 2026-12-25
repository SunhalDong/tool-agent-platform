package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 供 Agent 编排页选择挂载的 MCP 服务（5.4）。
 * 只返回启用中的服务及其启用中的工具。
 */
@Data
@Schema(description = "可挂载的 MCP 服务选项")
public class McpServerOptionVO {

    private Long id;
    private String name;
    private String description;
    private String transportType;
    private List<String> tags;
    private List<ToolVO> tools;

}
