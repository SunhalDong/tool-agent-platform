# MCP 演示服务（mcp-demo）

给「MCP 服务管理」模块做测试用的最小 MCP 服务，零第三方依赖，只用 Node 内置模块。

## 提供的工具

| 工具名 | 说明 | 必填参数 |
| --- | --- | --- |
| `get_session_history` | 查询指定会话的历史消息 | `sessionId` |
| `list_recent_sessions` | 列出最近的会话 | 无 |
| `search_knowledge` | 按关键词检索平台手册 | `keyword` |

## 方式一：STDIO（推荐先测这个）

1. 直接启动验证（可选，手敲后会把 stdio 占住，Ctrl+C 退出）：

   ```powershell
   node tools\mcp-demo\server.js
   ```

2. 在平台「新建 MCP 服务」里填：

   | 字段 | 值 |
   | --- | --- |
   | 名称 | 会话查询服务 |
   | 简介 | 获取当前会话的历史消息 |
   | 传输方式 | `STDIO` |
   | 启动命令 | `node` |
   | 启动参数 | `["E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo/server.js"]`（改成你自己的**绝对路径**） |
   | 环境变量 | 留空 |
   | 超时秒数 | `30` |

   保存后点「测试连接」，应提示连接成功发现 3 个工具；再点「同步工具」入库。

   > 注意：后端进程启动时 PATH 里要有 `node`。如果找不到，启动命令改成本机 node.exe 的绝对路径
   > （`C:\Program Files\nodejs\node.exe`）。

## 方式二：STREAMABLE_HTTP（测 HTTP 传输）

```powershell
node tools\mcp-demo\server.js --http --port 9000
```

保持窗口开着，在平台里新建服务：

| 字段 | 值 |
| --- | --- |
| 传输方式 | `STREAMABLE_HTTP` |
| 服务地址 | `http://127.0.0.1:9000/mcp` |

点「测试连接」「同步工具」即可。
