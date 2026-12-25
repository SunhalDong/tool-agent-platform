# MCP 演示服务（mcp-demo）

给「MCP 服务管理」模块做测试用的最小 MCP 服务，零第三方依赖，只用 Node 内置模块。

## 提供的工具

| 工具名 | 说明 | 必填参数 |
| --- | --- | --- |
| `get_session_history` | 查询指定会话的历史消息 | `sessionId` |
| `list_recent_sessions` | 列出最近的会话 | 无 |
| `search_knowledge` | 按关键词检索平台手册 | `keyword` |

> 按 PRD V1.0：MCP 服务名称必填（只允许英文字母、数字、下划线，≤15），简介必填（≤60）。
> 下面的示例都使用符合规则的英文名称。

## 方式一：STDIO（推荐先测这个）

在「新建 MCP 服务」页填：

| 字段 | 值 |
| --- | --- |
| 名称 | `session_query` |
| 简介 | `获取当前会话的历史消息` |
| 服务配置（JSON） | 见下方 |
| 标签 | `查询`、`会话` |

```json
{
  "command": "node",
  "args": ["server.js"],
  "cwd": "E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo",
  "env": { "DEMO_MODE": "1" }
}
```

- `cwd` 是 STDIO 子进程的工作目录（PRD JSON 配置的 cwd 字段），因此 `args` 可以写相对路径 `server.js`；
  也可以不填 `cwd`，把 `args` 写成 `server.js` 的**绝对路径**。
- 保存后点顶部「测试连接」，应提示连接成功发现 3 个工具；再点「获取 MCP 工具列表」入库，最后「发布版本」。

> 注意：后端进程启动时 PATH 里要有 `node`。如果找不到，`command` 改成本机 node.exe 绝对路径
> （`C:\Program Files\nodejs\node.exe`）。

## 方式二：STREAMABLE_HTTP（测 HTTP 传输）

先启动演示 HTTP 服务（保持窗口开着）：

```powershell
node tools\mcp-demo\server.js --http --port 9000
```

在平台新建服务：

| 字段 | 值 |
| --- | --- |
| 名称 | `knowledge_base` |
| 简介 | `按关键词检索平台使用手册` |
| 服务配置（JSON） | 见下方 |

```json
{
  "url": "http://127.0.0.1:9000/mcp",
  "type": "streamableHttp"
}
```

点「测试连接」「获取 MCP 工具列表」即可。

## 方式三：从 mcpServers JSON 导入

在「新建 MCP 服务」页点「**从 MCP JSON 导入**」，粘贴或选择
`tools/mcp-demo/mcp-servers.example.json` 这类配置可一次导入多个服务：

```json
{
  "mcpServers": {
    "query_demo": {
      "description": "我的个人 MCP 服务（STDIO 示例）",
      "command": "node",
      "args": ["server.js"],
      "cwd": "E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo",
      "env": { "DEMO_MODE": "1" }
    },
    "knowledge_demo": {
      "description": "我的个人 MCP 服务（HTTP 示例）",
      "url": "http://127.0.0.1:9000/mcp",
      "type": "streamableHttp"
    }
  }
}
```

- 有 `url` → `STREAMABLE_HTTP`（`type` 含 `sse` 时为 `SSE`）
- 只有 `command` → `STDIO`，可带 `args` / `cwd` / `env`
- 可选 `description`、`tags`；不填标签默认 `["导入"]`
- 名称需为英文/数字/下划线且 ≤15，简介 ≤60（超出会被拒绝）
