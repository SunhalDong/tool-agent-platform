package com.unionbigdata.teaching.mcp;

import com.unionbigdata.teaching.entity.McpServerEntity;

import java.util.List;
import java.util.Map;

/**
 * MCP 客户端接口：按 mcp_server 的连接配置连接外部 MCP 服务，获取工具清单并调用工具。
 * 业务层依赖该接口而不是实现类，便于替换/测试。
 */
public interface IMcpClientService {

    /**
     * 连接指定 MCP 服务并调用 tools/list，返回工具描述列表。
     *
     * @throws com.unionbigdata.teaching.common.BusinessException 配置不合法（400）或连接/调用失败（1006）
     */
    List<McpToolDescriptor> listTools(McpServerEntity server);

    /**
     * 连接指定 MCP 服务并调用 tools/call 执行工具，返回文本/JSON 结果。
     *
     * @param server    MCP 服务配置
     * @param toolName  MCP 协议中的原始工具名
     * @param arguments 工具入参 Map
     * @return 工具执行结果文本
     * @throws com.unionbigdata.teaching.common.BusinessException 配置不合法（400）、连接失败（1006）或工具执行失败（1007）
     */
    String callTool(McpServerEntity server, String toolName, Map<String, Object> arguments);
}
