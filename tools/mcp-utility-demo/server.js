#!/usr/bin/env node
/**
 * MCP 实用工具演示服务（零第三方依赖，仅使用 Node 内置模块）
 *
 * 提供 3 个适合对话联调测试的工具：
 *   1) get_current_time : 获取当前日期时间与星期
 *   2) calculate        : 安全计算四则运算与括号数学表达式
 *   3) get_weather      : 查询指定城市的模拟天气信息
 *
 * 启动方式：
 *   1) STDIO 模式（推荐，平台直接拉起）：
 *        node tools/mcp-utility-demo/server.js
 *   2) STREAMABLE_HTTP 模式：
 *        node tools/mcp-utility-demo/server.js --http --port 9001
 */

'use strict';

const readline = require('readline');
const http = require('http');

const SERVER_INFO = { name: 'mcp-utility-demo', version: '1.0.0' };
const SUPPORTED_PROTOCOLS = ['2025-06-18', '2025-03-26', '2024-11-05'];

// ---------------------------------------------------------------------------
// 工具实现
// ---------------------------------------------------------------------------
function safeCalculate(expression) {
  const expr = String(expression || '').trim();
  if (!expr) {
    throw new Error('expression 不能为空');
  }
  if (!/^[0-9+\-*/().%\s]+$/.test(expr)) {
    throw new Error('表达式仅允许数字、空格与 + - * / % ( ) 运算符');
  }
  const result = Function(`"use strict"; return (${expr});`)();
  if (typeof result !== 'number' || !Number.isFinite(result)) {
    throw new Error('计算结果无效（可能存在除以 0）');
  }
  return { expression: expr, result };
}

const WEATHER_DB = {
  成都: { weather: '多云转阴', tempC: 12, humidity: '74%', wind: '北风 2 级', tip: '早晚偏凉，建议穿外套' },
  北京: { weather: '晴', tempC: 3, humidity: '35%', wind: '西北风 3 级', tip: '干燥寒冷，注意防风保暖' },
  上海: { weather: '小雨', tempC: 10, humidity: '82%', wind: '东风 3 级', tip: '出门记得带伞' },
  深圳: { weather: '晴间多云', tempC: 21, humidity: '62%', wind: '东南风 2 级', tip: '体感舒适，适合户外活动' },
  杭州: { weather: '阴', tempC: 9, humidity: '78%', wind: '东北风 2 级', tip: '湿度较高，注意添衣' },
};

const TOOLS = [
  {
    name: 'get_current_time',
    title: '获取当前时间',
    description: '获取服务器当前的日期、时间、星期和时区。当用户询问现在几点、今天几号或星期几时调用。',
    inputSchema: {
      type: 'object',
      properties: {
        timezone: {
          type: 'string',
          description: 'IANA 时区名称，例如 Asia/Shanghai、UTC，默认 Asia/Shanghai',
        },
      },
    },
    handler(args) {
      const timeZone = String((args && args.timezone) || 'Asia/Shanghai').trim() || 'Asia/Shanghai';
      const now = new Date();
      let formatted;
      let weekday;
      try {
        formatted = new Intl.DateTimeFormat('zh-CN', {
          timeZone,
          year: 'numeric',
          month: '2-digit',
          day: '2-digit',
          hour: '2-digit',
          minute: '2-digit',
          second: '2-digit',
          hour12: false,
        }).format(now);
        weekday = new Intl.DateTimeFormat('zh-CN', { timeZone, weekday: 'long' }).format(now);
      } catch (e) {
        throw new Error(`不支持的时区：${timeZone}`);
      }
      return {
        timezone: timeZone,
        datetime: formatted,
        weekday,
        iso: now.toISOString(),
      };
    },
  },
  {
    name: 'calculate',
    title: '数学计算器',
    description: '精确计算四则运算、取模与括号数学表达式，例如 (128 + 372) * 1.15 / 2。',
    inputSchema: {
      type: 'object',
      properties: {
        expression: {
          type: 'string',
          description: '数学表达式，仅支持数字与 + - * / % ( )',
        },
      },
      required: ['expression'],
    },
    handler(args) {
      return safeCalculate(args && args.expression);
    },
  },
  {
    name: 'get_weather',
    title: '查询城市天气',
    description: '查询指定城市的天气情况（演示数据），返回天气、温度、湿度、风力和出行建议。',
    inputSchema: {
      type: 'object',
      properties: {
        city: {
          type: 'string',
          description: '城市名称，例如 成都、北京、上海、深圳、杭州',
        },
      },
      required: ['city'],
    },
    handler(args) {
      const rawCity = String((args && args.city) || '').trim();
      if (!rawCity) {
        throw new Error('city 不能为空');
      }
      const normalized = rawCity.replace(/市$/, '');
      const hit = WEATHER_DB[normalized];
      if (hit) {
        return { city: normalized, ...hit, source: 'mcp-utility-demo(模拟数据)' };
      }
      return {
        city: normalized,
        weather: '多云',
        tempC: 15,
        humidity: '60%',
        wind: '微风 2 级',
        tip: '天气平稳，适合正常出行',
        source: 'mcp-utility-demo(默认模拟数据)',
      };
    },
  },
];

const TOOL_MAP = new Map(TOOLS.map((t) => [t.name, t]));

// ---------------------------------------------------------------------------
// MCP JSON-RPC 2.0 路由
// ---------------------------------------------------------------------------
function handleRequest(message) {
  const { id, method, params } = message || {};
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
        try {
          const data = tool.handler(args);
          return {
            jsonrpc: '2.0',
            id,
            result: {
              content: [{ type: 'text', text: JSON.stringify(data, null, 2) }],
              isError: false,
            },
          };
        } catch (toolErr) {
          return {
            jsonrpc: '2.0',
            id,
            result: {
              content: [{ type: 'text', text: toolErr && toolErr.message ? toolErr.message : String(toolErr) }],
              isError: true,
            },
          };
        }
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
    if (!text) return;
    let message;
    try {
      message = JSON.parse(text);
    } catch {
      process.stderr.write(`[mcp-utility-demo] 忽略无法解析的输入: ${text}\n`);
      return;
    }
    const response = handleRequest(message);
    if (response) {
      process.stdout.write(JSON.stringify(response) + '\n');
    }
  });
  rl.on('close', () => process.exit(0));
  process.stderr.write('[mcp-utility-demo] STDIO 服务已启动\n');
}

// ---------------------------------------------------------------------------
// STREAMABLE_HTTP 模式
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
      res.end(JSON.stringify({ error: 'SSE stream not supported by mcp-utility-demo' }));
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
      if (body.length > 2 * 1024 * 1024) req.destroy();
    });
    req.on('end', () => {
      let message;
      try {
        message = JSON.parse(body || '{}');
      } catch {
        res.writeHead(400, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ jsonrpc: '2.0', id: null, error: { code: -32700, message: 'Parse error' } }));
        return;
      }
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
        res.writeHead(202);
        res.end();
        return;
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(response));
    });
  });
  server.listen(port, '127.0.0.1', () => {
    process.stderr.write(`[mcp-utility-demo] STREAMABLE_HTTP 服务已启动: http://127.0.0.1:${port}/mcp\n`);
  });
}

const args = process.argv.slice(2);
if (args.includes('--http')) {
  const portIndex = args.indexOf('--port');
  const port = portIndex >= 0 ? Number(args[portIndex + 1]) : Number(process.env.PORT || 9001);
  startHttp(port);
} else {
  startStdio();
}
