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

由李奕乐负责。已按 **《需求文档（PRD）V1.0》** 与 **《接口规范》** 对齐，代码位于：

| 端 | 位置 |
| --- | --- |
| 后端接口 | `backend/src/main/java/com/unionbigdata/teaching/controller/McpServerController.java`（`/api/v4/mcp-server/**`） |
| 后端业务 | `service/IMcpServerService.java`、`service/impl/McpServerServiceImpl.java` |
| MCP 客户端 | `mcp/IMcpClientService.java` + `mcp/McpClientServiceImpl.java`（基于 `spring-ai-mcp` / MCP Java SDK 0.17.0，支持 STDIO、STREAMABLE_HTTP、SSE、cwd） |
| 实体 / Mapper | `entity/McpServerEntity.java`、`ToolEntity.java`、`TagEntity.java`、`EntityTagEntity.java` 等 |
| 前端页面 | `frontend/web-management-vue3/src/views/mcp/McpListView.vue`、`McpEditView.vue` |
| 前端 API | `frontend/web-management-vue3/src/api/mcp.ts`、`http.ts` |
| 演示 MCP 服务 | `tools/mcp-demo/server.js`（零依赖 Node 脚本，提供 3 个工具） |

### 已实现功能（按 PRD V1.0）

- **5.2.1 MCP 服务列表（卡片视图）**
  - 筛选：关键词搜索（名称/简介）、标签筛选、状态筛选（可用 / 异常 / 待检测）；分页
  - 卡片字段：名称、状态（**处理中** = 正在测试/同步；**可用**；**异常**；待检测）、**公开/私密开关**、**拥有者**、**更新时间**、简介、标签、**外部应用关联数**（`agent_mcp` 中挂载该服务的 Agent 数）、工具数（点击看工具清单）、**服务使用**按钮、**更多操作**（测试连接 / 获取工具列表 / 查看工具清单 / 启用禁用 / 删除归档）
  - 图例：`公开/私密` 通过 `is_public` 存储；`服务使用` 弹窗给出接入说明 + 可复制的 `mcpServers` 接入脚本
- **5.2.2 MCP 服务创建 / 编辑**
  - 左侧基础信息：**名称**（必填，英文字母/数字/下划线，≤15）、**简介**（必填，≤60）、**标签**（最多 5 个，可选已有/新建）、公开/私密
  - 右侧：服务类型 = 外部服务；安装方式 = **JSON 配置**（`description / command / args / cwd / env`；HTTP/SSE 用 `url / type`；可选 `timeoutSeconds`）
  - 顶部：取消、测试连接、**保存**、**发布版本**；新建页还有「从 MCP JSON 导入」
  - 校验：名称规则、简介必填≤60、JSON 语法、command/url 必填、url 协议、`timeoutSeconds` 1~600、标签≤5；不合法返回 `400`
  - 获取工具：`获取 MCP 工具列表` 按钮 / 抽屉里的 `刷新工具列表`
- **5.2.3 MCP 工具列表**
  - 展示工具名、描述、参数 Schema；支持刷新重新拉取（`GET /api/v4/mcp-server/{id}/tool/sync` 写入 `tool` 表）
  - 工具与 MCP 服务关联正确入库（`tool.mcp_server_id`、`tool_code = MCP:{serverId}:{toolName}`、`tool_type = MCP`）
  - Agent 编排可选：`GET /api/v4/mcp-server/option` 返回启用中的公开服务或自己的服务 + 其启用中的工具
- **发布版本**：`POST /api/v4/mcp-server/{id}/publish`，要求已同步至少 1 个启用工具；版本号 1.0.0 起补丁位 +1，写入 `published_version / published_at`，卡片显示 `v1.0.0`
- **删除 = 归档（v3.1）**：`status=2`、改名释放唯一键、解除 Agent 挂载与工具授权、停用工具，不物理删除服务行
- **用户上传自己的 MCP**：新建页 JSON 配置支持粘贴 `mcpServers` 或选择 `.json` 文件批量导入（`command/args/cwd/env` → STDIO，`url/type` → STREAMABLE_HTTP / SSE）；示例见 `tools/mcp-demo/mcp-servers.example.json`

### 对 PRD 的对齐说明（相对 v3.1 的增补）

PRD V1.0 的 MCP 部分比 v3.1 多了三处要求，已做如下增补（**改了 SQL，需要团队同步**）：

| PRD 要求 | 实现方式 |
| --- | --- |
| **公开 / 私密**（5.2.1 验收：公开私密切换生效） | `mcp_server` 新增 `is_public TINYINT NOT NULL DEFAULT 1`（0 私密 / 1 公开）；接口 `PUT /api/v4/mcp-server/{id}/public?isPublic=1`；列表卡片开关；`/option` 返回“公开的或自己的”服务 |
| **安装方式 JSON 配置的 `cwd`** | `mcp_server` 新增 `cwd VARCHAR(512)`；`dto/McpServerSaveRequest`、`vo/McpServerVO`、JSON 导入/编辑器支持；`McpClientServiceImpl` 继承 `StdioClientTransport` 覆写 `getProcessBuilder()` 设置子进程工作目录（已用 `args:["server.js"] + cwd:.../mcp-demo` 实测通过） |
| **只做一类用户**（PRD 4 用户角色） | 去掉之前的“管理员 vs 普通用户”双身份/权限隔离；所有 MCP 归属平台用户（`X-User-Id` 缺省 1）；可见范围用公开/私密表达，不再有“平台内置 / 我的 MCP”Tab 与演示身份切换 |
| **名称/简介约束** | 名称：必填，`^[A-Za-z0-9_]{1,15}$`；简介：必填，≤60（后端 `@Pattern/@NotBlank/@Size` + 前端表单校验）；注意这与 PPT 示例里的中文名“会话查询服务”冲突，**按 PRD 执行**，演示数据名称改为 `session_query`、`knowledge_base`、`report_stats` |
| **外部应用关联数 / 拥有者 / 更新时间** | `McpServerVO` 增加 `ownerName`（`sys_user.nickname/username`）、`agentCount`（`agent_mcp` 计数）；卡片展示 |
| **状态（处理中/可用/异常）** | 列表状态按 `health_status` 映射：`ok`→可用、`fail`→异常、空→待检测；正在测试/同步时前端显示「处理中」；状态筛选参数 `health=ok|fail|none`；原启用开关移到「更多操作」（`status` 仍用于运行时启用/禁用与归档） |

> 已有 v3.1 数据库升级：执行 `sql/migration_prd_mcp_columns.sql`（或直接用新的 `sql/init.sql` 重建）。
> 本次 PRD 未要求修改 `agent_mcp` / `agent_tool`；授权白名单与对话调用仍按 v3.1 + 接口规范执行。

### 接口规范对齐（《接口规范.docx》）

| 功能 | 方法 + 路径 | 状态 |
| --- | --- | --- |
| 分页查询 | `GET /api/v4/mcp-server/page` | 一致（支持 keyword / tag / health / status） |
| 详情 | `GET /api/v4/mcp-server/{id}` | 一致 |
| 新建 | `POST /api/v4/mcp-server` | 一致 |
| 编辑 | `PUT /api/v4/mcp-server/{id}` | 一致 |
| 删除 | `DELETE /api/v4/mcp-server/{id}` | 一致（v3.1 语义 = 归档） |
| 测试连接 | `POST /api/v4/mcp-server/{id}/test` | 一致；失败返回业务码 1006 |
| 同步工具 | `GET /api/v4/mcp-server/{id}/tool/sync` | 一致（注意是 GET） |
| 选择 MCP 服务 | `GET /api/v4/mcp-server/option` | 一致 |

扩展接口（规范表未列、PRD/前端需要）：`GET /{id}/tool`（已入库工具列表）、`GET /tag`（标签候选）、`PUT /{id}/status`（启停）、`PUT /{id}/public`（公开/私密切换）、`POST /{id}/publish`（发布版本）。

业务错误码按规范：`400` 参数错误（含 `@Valid` 校验失败、JSON/路径/查询参数错误）→ `404` 服务不存在或已归档 → `409` 名称冲突 / 未同步工具就发布 → `1006` MCP Server 连接失败 → `500` 系统内部错误；用户不存在返回 `401`。错误码统一使用 `common/ErrorCode` 枚举（如 `BAD_REQUEST`、`UNAUTHORIZED`、`CONFLICT`、`NOT_FOUND`、`MCP_SERVER_CONNECT_FAILED`），由 `GlobalExceptionHandler` 统一转换成 `Result`。

### 本地验证步骤

1. 建库建表 + 平台用户（MySQL 客户端依次执行，或用 `source`）：
   - `sql/init.sql`（v3.1 + PRD 增补 `mcp_server.is_public` / `cwd` + 远端 `agent.is_public`，13 张表）
   - 已有库升级：`sql/migration_prd_mcp_columns.sql`（MCP 两列）+ `sql/migration_agent_is_public.sql`（agent 新列）
   - `sql/seed.sql`（插入平台用户 `admin / 123456`，password 为 SHA-256 哈希）
2. 启动后端：`cd backend` → `mvn spring-boot:run`（`/health` 的 db 为 UP）
3. 启动前端：`cd frontend/web-management-vue3` → `npm run dev` → 打开 <http://localhost:5173> → 用 **admin / 123456** 登录 → 顶部导航「MCP 服务管理」进入
4. 启动演示 MCP 服务（两种方式任选）：
   - STDIO：无需常驻，JSON 配置 `{"command":"node","args":["server.js"],"cwd":"E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo"}`
   - Streamable HTTP：`node tools/mcp-demo/server.js --http --port 9000`，JSON 配置 `{"url":"http://127.0.0.1:9000/mcp","type":"streamableHttp"}`
5. 新建 MCP 服务（名称 `session_query`，简介 ≤60）→ 保存 → 测试连接 → 获取 MCP 工具列表 → 发布版本；列表可切换公开/私密、查看「服务使用」接入脚本
6. 新建页「从 MCP JSON 导入」可选 `tools/mcp-demo/mcp-servers.example.json`；接口调试见 `backend/requests.http`：先 `0.1 登录` 拿 token，MCP 部分为第 22~38 条

> 说明：
> - 数据库基于 **v3.1**，并按 PRD 增补 `mcp_server.is_public` 与 `mcp_server.cwd`；远端 0b8952c 新增 `agent.is_public` 已同步进 `schema.sql` / `init.sql`。
> - 已接入登录：前端登录后 `http.ts` 统一带 `Authorization: Bearer <token>` 与 `X-User-Id`；后端 `CurrentUserSupport` 解析 `X-User-Id`（缺省 1 = admin），MCP / Agent 共用；PRD 只有一类用户，不做管理员/普通用户角色隔离。
> - 前端 `src/api/http.ts` 的 baseURL 为 `/api`，`src/api/mcp.ts` 使用 `/v4/mcp-server/**`；开发环境由 `vite.config.ts` 把 `/api` 代理到 `http://localhost:8080`；MCP 页面挂在登录后新布局的 `/mcp`、`/mcp/new`、`/mcp/:id/edit` 路由。

### 12/25 代码检查自查（MCP 模块）

对照《12-25 代码检查》逐条自查并整改了 MCP 模块：

| 检查项 | 自查结果与整改 |
| --- | --- |
| 状态值定义成枚举或常量 | 新增 `enums/`：`McpServerStatus`（0 禁用/1 启用/2 归档）、`EnableStatus`（工具启停）、`HealthStatus`（ok/fail）、`Visibility`（0 私密/1 公开）、`TransportType`（STDIO/STREAMABLE_HTTP/SSE）、`ToolType`、`EntityType`；Service 不再散落裸字符串/数字。前端新增 `src/utils/mcp.ts` 的 `VISIBILITY`、`SERVER_STATUS`、`ENABLE_STATUS`、`HEALTH`、`HEALTH_FILTER`、`TRANSPORT`、`CONFIG_TYPE` 常量 |
| 查询条件统一用 LambdaQueryWrapper | 去掉标签筛选里的 `wrapper.apply("EXISTS ...")` 手写 SQL，改为 `tagMapper` + `entityTagMapper` 的 Lambda 查询后再 `in(ids)`；去掉 `.last("LIMIT 1")`；全部条件均走 LambdaQueryWrapper |
| 别混用 MyBatis-Plus 和手写 JdbcTemplate | 移除 `McpServerServiceImpl` 里的 `JdbcTemplate`（用户存在性校验、拥有者名称查询）；新增 `SysUserEntity` / `SysUserMapper`，用 MyBatis-Plus Lambda 查询替代手写 SQL |
| 重复代码抽公共方法 | 前端 `errMsg`、`formatTime`、`nowLocalString`、`transportLabel`、`healthMeta` 抽到 `src/utils/mcp.ts`，列表页/编辑页共用；后端 owner 展示名封装为 `SysUserEntity.displayName()` |
| 公共路径前缀提到 Controller 类上 | `McpServerController` 已在类上声明 `@RequestMapping("/api/v4/mcp-server")`，方法只写相对路径（保持不变） |
| 请求对象和返回对象分开放 | 入参从 `vo/McpServerSaveVO` 移到 `dto/McpServerSaveRequest`；`vo/` 只保留返回对象（`McpServerVO`、`ToolVO`、`TagVO` 等） |
| 服务之间别直接依赖实现类 | 新增 `mcp/IMcpClientService` 接口，`McpClientServiceImpl` 实现；`McpServerServiceImpl` 依赖接口 `IMcpClientService`（Controller 依赖 `IMcpServerService` 不变） |
| 日志别只打异常类名 | 连接/测试/同步失败日志改为把异常对象作为最后一个参数传入（`log.warn("...", id, e)`），保留完整堆栈；不再用 `e.getMessage()` 或 `e.toString()` 代替 |
| 提交信息写清楚 | 后续提交统一用 `type[模块] 描述` 格式，如 `refactor[MCP服务管理] ...`；之前本地未推送的提交消息保留原样（含 `feat(mcp): ...`，内容已写清楚） |

> 说明：`HealthController` 的 `JdbcTemplate` 仅用于 `/health` 的 `select 1` 连通性探测，属于项目初始骨架、不在 MCP 模块内，未改动。

### 12/26 合并远端 dev_3（登录 / Agent / ErrorCode）与 MCP 适配

- 合并远端 `origin/dev_3` 最新提交（`0b8952c`，12 个新提交：用户登录认证、Agent 前后端、对话、`ErrorCode` 枚举重构、`agent.is_public` 等）。
- 后端适配：
  - MCP 代码错误码全部改为 `ErrorCode` 枚举（`BAD_REQUEST` / `UNAUTHORIZED` / `CONFLICT` / `NOT_FOUND` / `MCP_SERVER_CONNECT_FAILED`），`GlobalExceptionHandler` 使用远端新版；
  - 公共实体/Mapper 采用远端版本，`McpServerEntity` 保留我们新增的 `cwd`、`isPublic` 字段；`SysUserEntity` 保留 `displayName()`；
  - `McpServerController` 改用 `CurrentUserSupport.requireUserId(request)` 解析当前用户（与 AgentController 一致，缺省 1）；
  - 保留 `dto/McpServerSaveRequest`、`IMcpClientService` / `McpClientServiceImpl`、枚举常量与 Lambda 查询等 12/25 整改成果。
- 前端适配：
  - 采用远端新布局（顶部导航、登录页、路由守卫）；`App.vue` 把「MCP 服务管理」从占位改为 `/mcp` 链接；
  - `router/index.ts` 新增 `/mcp`、`/mcp/new`、`/mcp/:id/edit` 三条受保护路由，指向原 MCP 列表/编辑页；
  - `api/mcp.ts` 改用远端 `get/post/put/del` 与 `/v4/mcp-server/**` 路径（baseURL `/api`）；测试连接、获取工具单独放宽超时；
  - `assets/main.css` 保留 MCP 页面依赖的 `.page-header/.page-title/.panel/.filter-bar/.mono` 等公共样式；
  - `vite.config.ts` 保留 Windows 轮询监听（`watch.usePolling`）。
- 数据库：
  - `agent` 表新增 `is_public`（来自远端 `0b8952c`），本地旧库已 `ALTER` 并新增 `sql/migration_agent_is_public.sql`；
  - `sql/seed.sql` 的 admin 密码改为 `123456` 的 SHA-256 哈希，登录可用。
- 回归结果：`mvn clean package` 通过；登录后 MCP 接口回归 **34/34 通过**；浏览器端到端（`admin/123456` 登录 → MCP 列表 → 工具抽屉 → 编辑页测试连接 → 新建 → 获取工具 → 发布 → 归档）无控制台报错。

### 12/28 MCP 权限修复（公开/私密可见性）

**问题**：管理员把 MCP 服务设为「私密」后，普通用户（如 xiaoming）仍能在 MCP 列表看到（而 Skill 模块不公开后普通用户看不到）。

**原因**：`pageMcpServers` 没有按当前用户过滤可见范围；详情 / 工具 / 标签及管理接口也没有校验公开性或拥有者，所有登录用户都能看到/操作所有未归档 MCP（PRD 单用户阶段留下的逻辑，接入登录与多账号后暴露）。

**修复（与 Skill 模块权限口径一致）**：

- 列表：只返回 `is_public = 1` 或 `user_id = 当前用户` 的未归档 MCP 服务；标签候选也只返回当前用户可见服务关联的标签；
- 查看：详情、工具清单按「公开的或自己的」校验，私密服务他人访问返回 `403 无权查看该 MCP 服务`；
- 管理：编辑 / 启停 / 公开私密 / 删除 / 测试连接 / 同步工具 / 发布版本 仅拥有者可操作，他人调用返回 `403 无权操作该 MCP 服务：仅拥有者可修改`；
- 前端：非拥有者的公开服务卡片只显示「服务使用」+ 工具清单，隐藏编辑、更多、公开开关，标记「他人创建 · 只读」；直接访问他人服务编辑页会被拦回 `/mcp`（私密服务由后端 403 拦截，公开服务由前端提示「仅拥有者可编辑该 MCP 服务」）；
- Agent 编排：`getOptions` 的 MCP 查询改为「启用中 + 公开或自己的」，与 MCP 可见范围一致，普通用户可在 Agent 中挂载管理员公开的 MCP（私密服务不会出现）；Skill 的选项逻辑未改；
- 新增回归脚本 `_shots/api-permission-test.mjs`（31 项）与 `_shots/ui-permission-test.mjs`，用 `admin` + `xiaoming` 两个账号验证。

> 本地测试库已注册 `xiaoming / 123456`（id=2）用于验证权限；如果不需要可在 `sys_user` 中删除该测试账号。
