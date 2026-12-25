#!/usr/bin/env node
/**
 * MCP 演示服务（无第三方依赖，只用 Node 内置模块）
 *
 * 用途：给「MCP 服务管理」的测试连接 / 获取工具清单 / Agent 工具调用提供测试目标。
 *
 * 启动方式：
 *   1) STDIO（默认，平台里运输方式选 STDIO，命令 node，参数填本文件绝对路径）
 *        node tools/mcp-demo/server.js
 *   2) STREAMABLE_HTTP（平台里运输方式选 STREAMABLE_HTTP，url 填 http://127.0.0.1:9000/mcp）
 *        node tools/mcp-demo/server.js --http --port 9000
 *
 * 实现的 MCP 方法：initialize、notifications/initialized、ping、tools/list、tools/call
 */

'use strict';

const readline = require('readline');
const http = require('http');

const SERVER_INFO = { name: 'mcp-demo-server', version: '1.0.0' };
const SUPPORTED_PROTOCOLS = ['2025-06-18', '2025-03-26', '2024-11-05'];

// ---------------------------------------------------------------------------
// 演示工具定义：名称、描述、入参 JSON Schema、执行函数
// ---------------------------------------------------------------------------
const TOOLS = [
  {
    name: 'get_session_history',
    title: '查询会话历史',
    description: '获取指定会话的历史消息，按提问顺序返回。用于整理对话前核实已确认的内容。',
    inputSchema: {
      type: 'object',
      properties: {
        sessionId: { type: 'string', description: '会话编号' },
        limit: { type: 'integer', description: '最多返回多少条消息，默认 20' },
      },
      required: ['sessionId'],
    },
    handler(args) {
      const sessionId = String(args.sessionId || 'demo-session');
      const limit = Number.isFinite(Number(args.limit)) ? Math.max(1, Number(args.limit)) : 20;
      const messages = [
        { seq: 1, role: 'user', content: '帮我看看最近一周的会话都聊了什么' },
        { seq: 2, role: 'assistant', content: '最近一周共有 3 个会话：会话 A 讨论报表导出，会话 B 讨论接口联调，会话 C 讨论模型配置。' },
        { seq: 3, role: 'user', content: '第二个问题的结论是什么？' },
        { seq: 4, role: 'assistant', content: '第二个问题的结论：接口联调已完成，剩余字段映射待确认。' },
      ].slice(0, limit);
      return {
        sessionId,
        total: messages.length,
        messages,
      };
    },
  },
  {
    name: 'list_recent_sessions',
    title: '查询最近会话',
    description: '列出最近的对话会话及最后更新时间。',
    inputSchema: {
      type: 'object',
      properties: {
        limit: { type: 'integer', description: '最多返回多少个会话，默认 5' },
      },
    },
    handler(args) {
      const limit = Number.isFinite(Number(args.limit)) ? Math.max(1, Number(args.limit)) : 5;
      return {
        sessions: [
          { id: 'S-1001', title: '周报整理', updatedAt: '2026-12-24 18:20' },
          { id: 'S-1002', title: '接口联调问题排查', updatedAt: '2026-12-24 16:05' },
          { id: 'S-1003', title: '模型参数配置咨询', updatedAt: '2026-12-23 11:30' },
        ].slice(0, limit),
      };
    },
  },
  {
    name: 'search_knowledge',
    title: '检索知识库',
    description: '按关键词检索平台使用手册与常见问题，返回匹配的条目。',
    inputSchema: {
      type: 'object',
      properties: {
        keyword: { type: 'string', description: '检索关键词' },
      },
      required: ['keyword'],
    },
    handler(args) {
      const keyword = String(args.keyword || '').trim();
      const docs = [
        { title: '如何发布 Agent', content: '在 Agent 编排页完成模型、提示词、工具与技能配置后，点击「发布版本」生成快照。' },
        { title: '如何接入 MCP 服务', content: '在 MCP 服务管理新建服务，填写连接配置后测试连接并获取工具清单。' },
        { title: '什么是 Skill', content: 'Skill 是可复用的任务规则，模型先根据名称和描述判断是否适用，再读取正文。' },
      ];
      const hit = docs.filter((d) => !keyword || d.title.includes(keyword) || d.content.includes(keyword));
      return { keyword, count: hit.length, items: hit };
    },
  },
];

const TOOL_MAP = new Map(TOOLS.map((t) => [t.name, t]));

// ---------------------------------------------------------------------------
// JSON-RPC 处理
// ---------------------------------------------------------------------------
function handleRequest(message) {
  const { id, method, params } = message || {};
  // 通知类消息没有 id，不需要回复
  if (id === undefined || id === null) {
    return null;
  }
  try {
    switch (method) {
      case 'initialize': {
        const requested = params && params.protocolVersion;
        const protocolVersion = SUPPORTED_PROTOCOLS.includes(requested) ? requested : SUPPORTED_PROTOCOLS[1];
        return {
          jsonrpc: '2.0',
          id,
          result: {
            protocolVersion,
            capabilities: { tools: { listChanged: false } },
            serverInfo: SERVER_INFO,
          },
        };
      }
      case 'ping':
        return { jsonrpc: '2.0', id, result: {} };
      case 'tools/list':
        return {
          jsonrpc: '2.0',
          id,
          result: {
            tools: TOOLS.map(({ name, title, description, inputSchema }) => ({
              name,
              title,
              description,
              inputSchema,
            })),
          },
        };
      case 'tools/call': {
        const name = params && params.name;
        const args = (params && params.arguments) || {};
        const tool = TOOL_MAP.get(name);
        if (!tool) {
          return {
            jsonrpc: '2.0',
            id,
            result: {
              content: [{ type: 'text', text: `未知工具：${name}` }],
              isError: true,
            },
          };
        }
        const data = tool.handler(args);
        return {
          jsonrpc: '2.0',
          id,
          result: {
            content: [{ type: 'text', text: JSON.stringify(data, null, 2) }],
            isError: false,
          },
        };
      }
      default:
        return {
          jsonrpc: '2.0',
          id,
          error: { code: -32601, message: `Method not found: ${method}` },
        };
    }
  } catch (err) {
    return {
      jsonrpc: '2.0',
      id,
      error: { code: -32603, message: err && err.message ? err.message : String(err) },
    };
  }
}

// ---------------------------------------------------------------------------
// STDIO 模式
// ---------------------------------------------------------------------------
function startStdio() {
  const rl = readline.createInterface({ input: process.stdin, crlfDelay: Infinity });
  rl.on('line', (line) => {
    const text = line.trim();
    if (!text) {
      return;
    }
    let message;
    try {
      message = JSON.parse(text);
    } catch (err) {
      process.stderr.write(`[mcp-demo] 忽略无法解析的行: ${text}\n`);
      return;
    }
    const response = handleRequest(message);
    if (response) {
      process.stdout.write(JSON.stringify(response) + '\n');
    }
  });
  rl.on('close', () => process.exit(0));
  process.stderr.write('[mcp-demo] STDIO MCP 服务已启动\n');
}

// ---------------------------------------------------------------------------
// STREAMABLE_HTTP 模式（POST /mcp，请求/响应都是 JSON；GET 返回 405 允许客户端降级）
// ---------------------------------------------------------------------------
function startHttp(port) {
  const server = http.createServer((req, res) => {
    const urlPath = (req.url || '').split('?')[0];
    if (urlPath !== '/mcp') {
      res.writeHead(404, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ error: 'not found' }));
      return;
    }
    if (req.method === 'GET') {
      res.writeHead(405, { 'Content-Type': 'application/json', Allow: 'POST, DELETE' });
      res.end(JSON.stringify({ error: 'SSE stream not supported by mcp-demo' }));
      return;
    }
    if (req.method === 'DELETE') {
      res.writeHead(200);
      res.end();
      return;
    }
    if (req.method !== 'POST') {
      res.writeHead(405, { 'Content-Type': 'application/json', Allow: 'POST, DELETE' });
      res.end(JSON.stringify({ error: 'method not allowed' }));
      return;
    }
    let body = '';
    req.setEncoding('utf8');
    req.on('data', (chunk) => {
      body += chunk;
      if (body.length > 2 * 1024 * 1024) {
        req.destroy();
      }
    });
    req.on('end', () => {
      let message;
      try {
        message = JSON.parse(body || '{}');
      } catch (err) {
        res.writeHead(400, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ jsonrpc: '2.0', id: null, error: { code: -32700, message: 'Parse error' } }));
        return;
      }
      // 批量消息（JSON 数组）也兼容一下
      if (Array.isArray(message)) {
        const responses = message.map(handleRequest).filter(Boolean);
        if (responses.length === 0) {
          res.writeHead(202);
          res.end();
        } else {
          res.writeHead(200, { 'Content-Type': 'application/json' });
          res.end(JSON.stringify(responses));
        }
        return;
      }
      const response = handleRequest(message);
      if (!response) {
        // 通知消息：202 无内容
        res.writeHead(202);
        res.end();
        return;
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(response));
    });
  });
  server.listen(port, '127.0.0.1', () => {
    process.stderr.write(`[mcp-demo] STREAMABLE_HTTP MCP 服务已启动: http://127.0.0.1:${port}/mcp\n`);
  });
}

// ---------------------------------------------------------------------------
// 入口
// ---------------------------------------------------------------------------
const args = process.argv.slice(2);
if (args.includes('--http')) {
  const portIndex = args.indexOf('--port');
  const port = portIndex >= 0 ? Number(args[portIndex + 1]) : Number(process.env.PORT || 9000);
  startHttp(port);
} else {
  startStdio();
}
