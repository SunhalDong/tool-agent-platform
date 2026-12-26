package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * MCP 服务新建 / 编辑入参。
 * <p>
 * 传输方式不同，需要填写的连接字段不同：
 * <ul>
 *   <li>STDIO：command（必填）、args、cwd、env</li>
 *   <li>STREAMABLE_HTTP / SSE：url（必填）</li>
 * </ul>
 * 字段约束按 PRD V1.0：名称必填（英文/数字/下划线，≤15）；简介必填（≤60）；标签最多 5 个。
 * 这些跨字段规则在 service 中校验。
 */
@Data
@Schema(description = "MCP 服务保存入参")
public class McpServerSaveRequest {

    @NotBlank(message = "服务名称不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{1,15}$", message = "服务名称只能包含英文字母、数字、下划线，且不超过 15 个字符")
    @Schema(description = "服务名称：必填，英文/数字/下划线，≤15，同一用户下唯一", example = "session_query")
    private String name;

    @NotBlank(message = "简介不能为空")
    @Size(max = 60, message = "简介不能超过 60 个字符")
    @Schema(description = "服务简介：必填，≤60", example = "获取当前会话的历史消息")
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

    @Size(max = 512, message = "工作目录不能超过 512 个字符")
    @Schema(description = "STDIO 工作目录（PRD 的 JSON 配置字段 cwd）", example = "E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo")
    private String cwd;

    @Schema(description = "环境变量（STDIO 用）", example = "{\"MCP_MODE\":\"demo\"}")
    private Map<String, String> env;

    @Min(value = 1, message = "超时时间不能小于 1 秒")
    @Max(value = 600, message = "超时时间不能超过 600 秒")
    @Schema(description = "调用超时秒数，默认 30", example = "30")
    private Integer timeoutSeconds;

    @Schema(description = "状态：0 禁用，1 启用，默认 1", example = "1")
    private Integer status;

    @Min(value = 0, message = "isPublic 只能为 0（私密）或 1（公开）")
    @Max(value = 1, message = "isPublic 只能为 0（私密）或 1（公开）")
    @Schema(description = "公开/私密：0 私密（仅自己可见），1 公开（所有用户可见），默认 1", example = "1")
    private Integer isPublic;

    @Schema(description = "标签名称列表，最多 5 个", example = "[\"查询\",\"会话\"]")
    private List<String> tags;

}
