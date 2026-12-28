package com.unionbigdata.teaching.mcp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.entity.McpServerEntity;
import com.unionbigdata.teaching.enums.TransportType;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 客户端封装：按 mcp_server 表里的连接配置建立连接，调用 MCP 协议的 tools/list 获取工具清单。
 * <p>
 * 支持三种传输方式：
 * <ul>
 *   <li>STDIO：启动本地子进程，通过标准输入输出收发 JSON-RPC</li>
 *   <li>STREAMABLE_HTTP：MCP 新版 HTTP 传输（默认路径 /mcp）</li>
 *   <li>SSE：MCP 旧版 HTTP+SSE 传输（默认路径 /sse）</li>
 * </ul>
 * 底层使用 Spring AI 预置的 MCP Java SDK（io.modelcontextprotocol.sdk:mcp）。
 */
@Slf4j
@Component
public class McpClientServiceImpl implements IMcpClientService {

    private final ObjectMapper objectMapper;

    public McpClientServiceImpl(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 连接指定的 MCP 服务并获取工具清单（支持 nextCursor 分页，最多翻 50 页防止死循环）。
     *
     * @param server mcp_server 表的记录
     * @return 工具描述列表
     * @throws BusinessException 配置不合法或连接/调用失败时抛出
     */
    @Override
    public List<McpToolDescriptor> listTools(McpServerEntity server) {
        if (server == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "MCP 服务不存在");
        }
        int timeoutSeconds = server.getTimeoutSeconds() == null || server.getTimeoutSeconds() <= 0
                ? 30 : server.getTimeoutSeconds();
        McpSyncClient client = null;
        try {
            McpClientTransport transport = buildTransport(server, timeoutSeconds);
            client = McpClient.sync(transport)
                    .clientInfo(new McpSchema.Implementation("agent-platform", "1.0.0"))
                    .requestTimeout(Duration.ofSeconds(timeoutSeconds))
                    .initializationTimeout(Duration.ofSeconds(timeoutSeconds))
                    .build();
            // 握手：发送 initialize，客户端库会自动发送 notifications/initialized
            client.initialize();

            List<McpToolDescriptor> descriptors = new ArrayList<>();
            String cursor = null;
            int pages = 0;
            do {
                McpSchema.ListToolsResult result = cursor == null
                        ? client.listTools() : client.listTools(cursor);
                if (result != null && result.tools() != null) {
                    for (McpSchema.Tool tool : result.tools()) {
                        descriptors.add(new McpToolDescriptor(
                                tool.name(),
                                tool.title(),
                                tool.description(),
                                toSchemaJson(tool.inputSchema())));
                    }
                }
                cursor = result == null ? null : result.nextCursor();
                pages++;
            } while (cursor != null && !cursor.isBlank() && pages < 50);
            return descriptors;
        } catch (BusinessException e) {
            throw e;
        } catch (Throwable e) {
            log.warn("连接 MCP 服务失败，serverId={} name={}", server.getId(), server.getName(), e);
            throw new BusinessException(ErrorCode.MCP_SERVER_CONNECT_FAILED, "连接 MCP 服务失败：" + describeError(e));
            } finally {
            if (client != null) {
                try {
                    client.close();
                } catch (Exception e) {
                    log.debug("关闭 MCP 客户端失败", e);
                }
            }
        }
    }

    @Override
    public String callTool(McpServerEntity server, String toolName, Map<String, Object> arguments) {
        if (server == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "MCP 服务不存在");
        }
        if (isBlank(toolName)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "MCP 工具名称不能为空");
        }
        int timeoutSeconds = server.getTimeoutSeconds() == null || server.getTimeoutSeconds() <= 0
                ? 30 : server.getTimeoutSeconds();
        McpSyncClient client = null;
        try {
            McpClientTransport transport = buildTransport(server, timeoutSeconds);
            client = McpClient.sync(transport)
                    .clientInfo(new McpSchema.Implementation("agent-platform", "1.0.0"))
                    .requestTimeout(Duration.ofSeconds(timeoutSeconds))
                    .initializationTimeout(Duration.ofSeconds(timeoutSeconds))
                    .build();
            client.initialize();

            Map<String, Object> safeArgs = arguments == null ? Map.of() : arguments;
            McpSchema.CallToolResult result = client.callTool(
                    new McpSchema.CallToolRequest(toolName.trim(), safeArgs));
            String output = extractCallToolOutput(result);
            if (result != null && Boolean.TRUE.equals(result.isError())) {
                throw new BusinessException(ErrorCode.TOOL_EXECUTION_FAILED,
                        output.isBlank() ? "MCP 工具返回执行错误" : output);
            }
            return output;
        } catch (BusinessException e) {
            throw e;
        } catch (Throwable e) {
            log.warn("调用 MCP 工具失败，serverId={} name={} tool={}", server.getId(), server.getName(), toolName, e);
            throw new BusinessException(ErrorCode.TOOL_EXECUTION_FAILED, "调用 MCP 工具失败：" + describeError(e));
        } finally {
            if (client != null) {
                try {
                    client.close();
                } catch (Exception e) {
                    log.debug("关闭 MCP 客户端失败", e);
                }
            }
        }
    }

    private String extractCallToolOutput(McpSchema.CallToolResult result) {
        if (result == null) {
            return "";
        }
        if (result.content() != null && !result.content().isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (McpSchema.Content item : result.content()) {
                if (item instanceof McpSchema.TextContent tc && tc.text() != null) {
                    parts.add(tc.text());
                } else if (item != null) {
                    try {
                        parts.add(objectMapper.writeValueAsString(item));
                    } catch (Exception e) {
                        parts.add(item.toString());
                    }
                }
            }
            if (!parts.isEmpty()) {
                return String.join("\n", parts);
            }
        }
        if (result.structuredContent() != null) {
            try {
                return objectMapper.writeValueAsString(result.structuredContent());
            } catch (Exception e) {
                return result.structuredContent().toString();
            }
        }
        return "";
    }

    /** 按传输方式构建 MCP 客户端传输层。 */
    private McpClientTransport buildTransport(McpServerEntity server, int timeoutSeconds) {
        TransportType type = TransportType.fromCode(server.getTransportType());
        if (type == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的传输方式：" + server.getTransportType());
        }
        switch (type) {
            case STDIO -> {
                if (isBlank(server.getCommand())) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "STDIO 传输方式需要填写启动命令 command");
                }
                ServerParameters.Builder builder = ServerParameters.builder(server.getCommand().trim())
                        .args(parseArgs(server.getArgs()));
                Map<String, String> env = parseEnv(server.getEnv());
                if (!env.isEmpty()) {
                    builder.env(env);
                }
                ServerParameters parameters = builder.build();
                String cwd = server.getCwd();
                if (cwd != null && !cwd.isBlank()) {
                    return new CwdStdioClientTransport(parameters, McpJsonMapper.getDefault(), cwd.trim());
                }
                return new StdioClientTransport(parameters, McpJsonMapper.getDefault());
            }
            case SSE -> {
                URI uri = parseUrl(server.getUrl());
                return HttpClientSseClientTransport.builder(baseUri(uri))
                        .sseEndpoint(pathOrDefault(uri, "/sse"))
                        .connectTimeout(Duration.ofSeconds(Math.min(timeoutSeconds, 15)))
                        .build();
            }
            case STREAMABLE_HTTP -> {
                URI uri = parseUrl(server.getUrl());
                return HttpClientStreamableHttpTransport.builder(baseUri(uri))
                        .endpoint(pathOrDefault(uri, "/mcp"))
                        .connectTimeout(Duration.ofSeconds(Math.min(timeoutSeconds, 15)))
                        .build();
            }
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "不支持的传输方式：" + server.getTransportType());
        }
    }

    private URI parseUrl(String url) {
        if (isBlank(url)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "HTTP / SSE 传输方式需要填写服务地址 url");
        }
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                throw new IllegalArgumentException("缺少协议或主机名");
            }
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                throw new IllegalArgumentException("仅支持 http/https 协议");
            }
            return uri;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "服务地址不合法：" + url + "（" + e.getMessage() + "）");
        }
    }

    private String baseUri(URI uri) {
        String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        return uri.getScheme() + "://" + uri.getHost() + port;
    }

    /** url 路径为空或 / 时使用传输方式的默认端点；否则用用户填写的路径。 */
    private String pathOrDefault(URI uri, String defaultPath) {
        String path = uri.getRawPath();
        String query = uri.getRawQuery();
        String result;
        if (path == null || path.isBlank() || "/".equals(path)) {
            result = defaultPath;
        } else {
            result = path.startsWith("/") ? path : "/" + path;
        }
        return query == null || query.isBlank() ? result : result + "?" + query;
    }

    private List<String> parseArgs(String argsJson) {
        if (isBlank(argsJson)) {
            return List.of();
        }
        try {
            List<String> args = objectMapper.readValue(argsJson, new TypeReference<List<String>>() {
            });
            return args == null ? List.of() : args;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "启动参数 args 需为字符串数组，例如 [\"server.js\"]");
        }
    }

    private Map<String, String> parseEnv(String envJson) {
        if (isBlank(envJson)) {
            return Map.of();
        }
        try {
            Map<String, String> env = objectMapper.readValue(envJson, new TypeReference<Map<String, String>>() {
            });
            return env == null ? Map.of() : env;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "环境变量 env 需为键值对象，例如 {\"KEY\":\"VALUE\"}");
        }
    }

    /** 把 MCP JsonSchema 转成精简的 JSON 字符串存库（去掉空字段，便于前端展示）。 */
    private String toSchemaJson(McpSchema.JsonSchema schema) {
        if (schema == null) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        if (schema.type() != null) {
            map.put("type", schema.type());
        }
        if (schema.properties() != null && !schema.properties().isEmpty()) {
            map.put("properties", schema.properties());
        }
        if (schema.required() != null && !schema.required().isEmpty()) {
            map.put("required", schema.required());
        }
        if (schema.additionalProperties() != null) {
            map.put("additionalProperties", schema.additionalProperties());
        }
        if (schema.defs() != null && !schema.defs().isEmpty()) {
            map.put("$defs", schema.defs());
        }
        if (schema.definitions() != null && !schema.definitions().isEmpty()) {
            map.put("definitions", schema.definitions());
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String describeError(Throwable e) {
        String message = null;
        Throwable current = e;
        int depth = 0;
        while (current != null && depth < 10) {
            if (current.getMessage() != null && !current.getMessage().isBlank()) {
                message = current.getMessage();
            }
            current = current.getCause();
            depth++;
        }
        if (message == null || message.isBlank()) {
            message = e.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        return message.length() > 280 ? message.substring(0, 280) + "..." : message;
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * 支持 cwd（工作目录）的 STDIO 传输：SDK 的 ServerParameters 没有 cwd 字段，
     * 这里继承 StdioClientTransport 并覆写 getProcessBuilder，在启动子进程前设置工作目录。
     * 对应 PRD V1.0「安装方式 JSON 配置」里的 cwd 字段。
     */
    private static class CwdStdioClientTransport extends StdioClientTransport {

        private final File workingDirectory;

        CwdStdioClientTransport(ServerParameters parameters, McpJsonMapper jsonMapper, String cwd) {
            super(parameters, jsonMapper);
            this.workingDirectory = new File(cwd);
        }

        @Override
        protected ProcessBuilder getProcessBuilder() {
            ProcessBuilder processBuilder = super.getProcessBuilder();
            if (workingDirectory != null) {
                processBuilder.directory(workingDirectory);
            }
            return processBuilder;
        }
    }

}
