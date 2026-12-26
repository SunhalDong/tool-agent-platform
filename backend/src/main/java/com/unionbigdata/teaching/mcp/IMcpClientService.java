package com.unionbigdata.teaching.mcp;

import com.unionbigdata.teaching.entity.McpServerEntity;

import java.util.List;

/**
 * MCP 客户端接口：按 mcp_server 的连接配置连接外部 MCP 服务并获取工具清单。
 * 业务层依赖该接口而不是实现类，便于替换/测试。
 */
public interface IMcpClientService {

    /**
     * 连接指定 MCP 服务并调用 tools/list，返回工具描述列表。
     *
     * @throws com.unionbigdata.teaching.common.BusinessException 配置不合法（400）或连接/调用失败（1006）
     */
    List<McpToolDescriptor> listTools(McpServerEntity server);
}
