package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * MCP 服务新建 / 编辑入参。
 * <p>
 * 传输方式不同，需要填写的连接字段不同：
 * <ul>
 *   <li>STDIO：command（必填）、args、env</li>
 *   <li>STREAMABLE_HTTP / SSE：url（必填）</li>
 * </ul>
 * 这些跨字段规则在 service 中校验。
 */
@Data
@Schema(description = "MCP 服务保存入参")
public class McpServerSaveVO {

    @NotBlank(message = "服务名称不能为空")
    @Size(max = 100, message = "服务名称不能超过 100 个字符")
    @Schema(description = "服务名称（唯一）", example = "会话查询服务")
    private String name;

    @Size(max = 500, message = "简介不能超过 500 个字符")
    @Schema(description = "服务简介", example = "获取当前会话的历史消息")
    private String description;

    @NotBlank(message = "传输方式不能为空")
    @Schema(description = "传输方式：STDIO、STREAMABLE_HTTP、SSE", example = "STDIO")
    private String transportType;

    @Size(max = 512, message = "服务地址不能超过 512 个字符")
    @Schema(description = "远程服务地址（STREAMABLE_HTTP / SSE 必填）", example = "http://localhost:9000/mcp")
    private String url;

    @Size(max = 255, message = "启动命令不能超过 255 个字符")
    @Schema(description = "本地启动命令（STDIO 必填）", example = "node")
    private String command;

    @Schema(description = "启动参数数组（STDIO 用）", example = "[\"E:/mcp-demo/server.js\"]")
    private List<String> args;

    @Schema(description = "环境变量（STDIO 用）", example = "{\"MCP_MODE\":\"demo\"}")
    private Map<String, String> env;

    @Min(value = 1, message = "超时时间不能小于 1 秒")
    @Max(value = 600, message = "超时时间不能超过 600 秒")
    @Schema(description = "调用超时秒数，默认 30", example = "30")
    private Integer timeoutSeconds;

    @Schema(description = "状态：0 禁用，1 启用，默认 1", example = "1")
    private Integer status;

    @Schema(description = "标签名称列表，最多 5 个", example = "[\"查询\",\"会话\"]")
    private List<String> tags;

}
