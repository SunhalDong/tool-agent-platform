package com.unionbigdata.teaching.mcp;

/**
 * 从 MCP 服务 tools/list 拿到的一个工具的描述。
 *
 * @param name        工具名（MCP 服务内唯一）
 * @param title       展示标题，可能为空
 * @param description 工具说明，可能为空
 * @param inputSchema 输入参数 JSON Schema（JSON 字符串），可能为空
 */
public record McpToolDescriptor(String name, String title, String description, String inputSchema) {
}
