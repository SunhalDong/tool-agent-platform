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
