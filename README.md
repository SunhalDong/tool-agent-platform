# 智能体开发与工具集成平台（agent）

实训项目：智能体开发与工具集成平台是一套面向大模型工程化落地的智能体应用系统。平台采用清晰的前后端分离架构，学生在基础框架上逐步实现 Agent 配置与发布、MCP 工具接入、Skill 技能管理、对话调试等模块。

当前仓库为基础框架：后端骨架与用户示例模块已就绪，前端为两套起步模板，业务功能按课程逐步实现。

## 技术栈

| 端 | 技术 |
| --- | --- |
| 后端 | JDK 17、Spring Boot 3.5.12、Spring AI 1.1.4（依赖已预置）、MyBatis-Plus 3.5.19、MySQL 8、Knife4j 5.0.0 |
| 前端 | web-management-vue3：Vue 3.5 + Vite + TypeScript + Pinia + Vue Router + Element Plus |
| 前端 | web-management-react：React 18 + React Router 6 + Ant Design 5 + Axios |
| 原型 | Axure RP 11 |

## 目录结构

```
agent/
├── sql/init.sql                  # 建表脚本
├── backend/                      # Spring Boot 后端
│   ├── README.md                 #   后端说明：快速开始、分层约定、新增模块步骤
│   ├── requests.http             #   接口调试脚本
│   └── src/
├── frontend/                     # React / Vue3 前端
│   ├── web-management-react
│   └── web-management-vue3
└── document/
    └── 原型/
        ├── 智能体开发与工具集成平台.rp      # Axure 原型源文件
        └── 智能体开发与工具集成平台/        # Axure 导出的 HTML，双击 index.html 预览
```

## 快速开始

| 步骤 | 操作 | 说明 |
| --- | --- | --- |
| 1 | 准备 MySQL 8 | 默认 `127.0.0.1:3306`，账号 `root / 123456`，库 `agent` 首次启动自动创建；不同环境用环境变量覆盖，见 `backend/README.md` |
| 2 | 启动后端 | `cd backend` → `mvn spring-boot:run`，接口文档 <http://localhost:8080/doc.html> |
| 3 | 启动前端（二选一） | `cd frontend/web-management-vue3` → `npm install` → `npm run dev`；或 `cd frontend/web-management-react` → `npm install` → `npm start` |
| 4 | 查看原型 | 见 `document/原型/README.md` |

**前后端对接约定**：所有接口返回 `{ code, msg, content }`，`code` 为 `"200"` 表示成功。React 模板的 `src/service/index.js` 已按此约定封装 axios，开发时由 `src/setupProxy.js` 把 `/apiaem` 前缀的请求代理到 `http://localhost:8080`（去掉前缀后转发）。

## 前端说明

| 工程 | 说明 | Node 版本 |
| --- | --- | --- |
| frontend/web-management-vue3 | create-vue 起步模板 + Element Plus，目录：`src/router`、`src/stores`、`src/views`、`src/components` | `^20.19.0 \|\| >=22.12.0`（已在 22.22 验证） |
| frontend/web-management-react | React 起步模板，目录：`src/router`（路由）、`src/service`（接口请求）、`src/utils`、`src/views`（页面） | 已在 22.22 验证（该模板自带 README 里写的 v14 已过时） |

## 原型

`document/原型/` 存放 Axure 原型，约定：`.rp` 源文件与导出的 HTML 文件夹同名、并列放置。

| 内容 | 路径 |
| --- | --- |
| 原型源文件 | `document/原型/智能体开发与工具集成平台.rp` |
| 导出的 HTML | `document/原型/智能体开发与工具集成平台/`（由 Axure 导出生成） |

导出步骤见 `document/原型/README.md`。

## MCP 服务管理模块（任务 3.1 / 3.2 / 3.3）

由李奕乐负责。代码位于：

| 端 | 位置 |
| --- | --- |
| 后端接口 | `backend/src/main/java/com/unionbigdata/teaching/controller/McpServerController.java`（`/api/v4/mcp-server/**`，按《接口规范》） |
| 后端业务 | `service/IMcpServerService.java`、`service/impl/McpServerServiceImpl.java` |
| MCP 客户端 | `mcp/McpClientService.java`（基于 `spring-ai-mcp` / MCP Java SDK 0.17.0，支持 STDIO、STREAMABLE_HTTP、SSE） |
| 实体 / Mapper | `entity/McpServerEntity.java`、`ToolEntity.java`、`TagEntity.java`、`EntityTagEntity.java` 等 |
| 前端页面 | `frontend/web-management-vue3/src/views/mcp/McpListView.vue`、`McpEditView.vue` |
| 前端 API | `frontend/web-management-vue3/src/api/mcp.ts`、`http.ts` |
| 演示 MCP 服务 | `tools/mcp-demo/server.js`（零依赖 Node 脚本，提供 3 个工具） |

### 已实现功能

- **3.1 列表查询**：分页、关键字（名称/简介）、标签名、状态筛选；每行展示标签、工具数、连接状态、启用状态、发布版本、「平台内置 / 我的」标记
- **3.2 新建 / 编辑 / 删除 / 启停**：基础信息 + 传输方式对应连接配置（STDIO：命令/参数/环境变量；HTTP/SSE：地址）；标签最多 5 个；名称（同一用户下唯一）、URL、命令等校验。按 v3.1 约定，**删除 = 归档**：`status=2`、改名释放唯一键、解除 Agent 挂载与工具授权、停用工具，不物理删除服务行
- **3.3 工具清单**：测试连接（`POST /api/v4/mcp-server/{id}/test`）、调用 MCP 服务 `tools/list` 同步到 `tool` 表（**规范接口：`GET /api/v4/mcp-server/{id}/tool/sync`**）、列表/编辑页展示工具名/描述/参数 Schema。编辑页可「获取工具清单」并核对
- **发布版本（扩展）**：编辑页「发布版本」（`POST /api/v4/mcp-server/{id}/publish`，规范表未列、原型有），要求已同步至少 1 个启用工具；版本号从 1.0.0 起每次补丁位 +1，写入 `published_version` / `published_at`，列表名称旁显示 `v1.0.0`
- **5.4 配合**：`GET /api/v4/mcp-server/option` 返回当前用户可用的启用服务（平台内置 + 我的）及其启用中的工具，供 Agent 编排页选择挂载
- **用户上传自己的 MCP（轻量）**：新建页「从 MCP JSON 导入」——粘贴或选择 `.json` 文件，兼容 `mcpServers` 格式（`command/args/env` → STDIO；`url/type` → STREAMABLE_HTTP / SSE），可批量创建；示例见 `tools/mcp-demo/mcp-servers.example.json`

### 基础 MCP 与用户 MCP（归属隔离）

不新增数据库字段，用 v3.1 已有的 `mcp_server.user_id` 区分两类服务：

| | 基础 MCP（平台内置） | 用户 MCP |
| --- | --- | --- |
| 归属 | `user_id = 1`（平台管理员账号，`sql/seed.sql` 的 admin） | `user_id` = 当前普通用户（如 id=2 小王） |
| 谁可见 | 所有用户 | 仅本人；其他用户的私有 MCP 在列表里**不会出现**，直接访问返回 `403` |
| 谁可管理 | 平台账号（普通用户只读，可看工具、可被 Agent 挂载） | 本人（编辑 / 启停 / 测试 / 同步 / 发布 / 删除归档） |
| 来源 | 平台预置/演示数据（会话查询服务、知识库检索服务等） | 用户通过表单或「MCP JSON 导入」接入 |

接口行为：

- `GET /page` 增加可选 `scope`：`all`（默认，平台内置 + 我的）、`mine`（我的）、`builtin`（平台内置）；**任何 scope 都不会返回别人的私有 MCP**
- `McpServerVO` 增加计算字段 `builtin`（是否平台内置）、`editable`（当前用户是否可管理）
- 详情/工具列表：不可见 → `403`；编辑/启停/删除/测试/同步/发布：非本人 → `403`（内置服务普通用户提示只读）
- `GET /option`：只返回平台内置 + 当前用户自己的启用服务
- 当前未接登录：请求头 `X-User-Id` 标识当前用户（缺省 1=管理员）；前端右上角「演示身份」可在 `管理员(1)` / `小王(2)` 间切换，带 `X-User-Id` 请求头；接入登录后只需替换前端身份来源与后端取当前用户的位置

### 接口规范对齐（《接口规范.docx》）

规范里的 MCP 接口与实现对照：

| 功能 | 方法 + 路径 | 状态 |
| --- | --- | --- |
| 分页查询 | `GET /api/v4/mcp-server/page` | 一致（支持 keyword / tag / status） |
| 详情 | `GET /api/v4/mcp-server/{id}` | 一致 |
| 新建 | `POST /api/v4/mcp-server` | 一致 |
| 编辑 | `PUT /api/v4/mcp-server/{id}` | 一致 |
| 删除 | `DELETE /api/v4/mcp-server/{id}` | 一致（v3.1 语义 = 归档） |
| 测试连接 | `POST /api/v4/mcp-server/{id}/test` | 一致；失败返回业务码 1006 |
| 同步工具 | `GET /api/v4/mcp-server/{id}/tool/sync` | 一致（注意是 GET） |
| 选择 MCP 服务 | `GET /api/v4/mcp-server/option` | 一致 |

扩展接口（规范表未列，前端展示/原型需要）：`GET /{id}/tool`（已入库工具列表）、`GET /tag`（标签候选）、`PUT /{id}/status`（启停）、`POST /{id}/publish`（发布版本）。

业务错误码按规范：`400` 参数错误（含 `@Valid` 校验失败、JSON/路径/查询参数错误）→ `404` 服务不存在或已归档 → `409` 名称冲突 / 未同步工具就发布 → `1006` MCP Server 连接失败 → `500` 系统内部错误；演示用户不存在返回 `401`。错误码常量统一使用队友在 `common/Result.java` 中补充的 `*_CODE` 常量（如 `PARAM_ERROR_CODE`、`FORBIDDEN_CODE`、`MCP_CONNECT_FAIL_CODE`），全局异常处理 `GlobalExceptionHandler` 已同步。

### 本地验证步骤

1. 建库建表 + 演示用户（MySQL 客户端依次执行，或用 `source`）：
   - `sql/init.sql`（最新 **v3.1** 版，13 张表）
   - `sql/seed.sql`（插入 `sys_user.id=1` 管理员 与 `id=2` 演示用户小王；MCP 服务的 `user_id` 外键需要）
2. 启动后端：`cd backend` → `mvn spring-boot:run`（`/health` 的 db 为 UP）
3. 启动前端：`cd frontend/web-management-vue3` → `npm run dev` → 打开 <http://localhost:5173>（自动进入 MCP 服务页）
4. 启动演示 MCP 服务（两种方式任选）：
   - STDIO：无需常驻，平台填启动命令 `node`，参数填 `tools/mcp-demo/server.js` 的**绝对路径**
   - Streamable HTTP：`node tools/mcp-demo/server.js --http --port 9000`，平台填 `http://127.0.0.1:9000/mcp`
5. 在页面右上角切换「演示身份」体验权限：管理员(1) 的 MCP 是平台内置、对小王只读；小王(2) 新建/导入的 MCP 只有他自己能看到和管理
6. 新建页可用「从 MCP JSON 导入」粘贴/选择 `tools/mcp-demo/mcp-servers.example.json`；新建后 → 测试连接 → 获取工具清单 → 发布版本；接口调试见 `backend/requests.http` 第 13~28 条及权限示例

> 说明：
> - 数据库已对齐 **v3.1**（`agent_init_v3.1.sql`）：`mcp_server` 的 `(user_id, name)` 唯一；`status` 取 0 禁用 / 1 启用 / 2 已归档；`agent_mcp` 已移除 `enabled`；MCP 工具必须 `mcp_server_id` 非空，服务归档不删工具行。
> - 项目尚未接入登录模块，请求头 `X-User-Id` 缺省为 `1`（平台管理员）；`id=2` 为演示用户小王；`user_id=1` 的服务视为平台内置；
> - 原型里的「已公开」筛选按 v3.1 语义由「启用/禁用」状态筛选替代（v3.1 明确 status 只表达启用/禁用/归档，不表达草稿/发布流）；发布结果用 `published_version` 展示。
> - 前端 `src/api/http.ts` 的 baseURL 为同源空串，`src/api/mcp.ts` 直接写规范路径 `/api/v4/mcp-server/**`；开发环境由 `vite.config.ts` 把 `/api` 原样代理到 `http://localhost:8080`。
