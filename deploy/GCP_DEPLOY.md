# Google Cloud Compute Engine 一键部署指南（Docker Compose）

本指南用于在 **Google Cloud Compute Engine（单台 Ubuntu Linux 虚拟机）** 上一键部署整套系统：
- **Nginx 前端**（Vue 3 磨砂玻璃工作台，自动代理 `/api` 并关闭缓冲以支持 SSE 实时流式对话）
- **Spring Boot 后端**（JDK 17 + 内置 Node.js 22 与 `/app/tools` 演示 MCP 服务，支持云端直接拉起 STDIO MCP）
- **MySQL 8.4**（数据卷持久化，首次启动自动建表并初始化默认管理员账号 `admin / 123456`）

---

## 第一步：在 Google Cloud Console 创建虚拟机

1. 打开 [Google Cloud Console → Compute Engine → VM 实例](https://console.cloud.google.com/compute/instances)，点击 **「创建实例」**。
2. 推荐配置：
   - **名称**：`agent-platform`
   - **区域**：选择离你较近的区域（如 `asia-east1` 台湾、`asia-southeast1` 新加坡或 `us-west1`）
   - **机器类型**：推荐 **`e2-medium`（2 vCPU / 4 GB 内存）**（Maven 构建 + MySQL 8 + Spring Boot 运行最稳；若预算紧张可至少 2 GB 内存并加 2 GB Swap）
   - **启动磁盘**：点击更改 → 操作系统选 **Ubuntu**，版本选 **Ubuntu 24.04 LTS (x86/64)**，磁盘大小建议 **30 GB**
   - **防火墙**：勾选 **「允许 HTTP 流量」**（如后续配域名 HTTPS 再勾选「允许 HTTPS 流量」）
3. 点击 **「创建」**，等待约 30 秒拿到实例的 **外部 IP**（例如 `34.x.x.x`）。

---

## 第二步：登录虚拟机并安装 Docker

在 VM 实例列表右侧点击 **「SSH」**（浏览器直接打开终端），依次执行：

```bash
# 1. 安装 Docker 与 Docker Compose 插件
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER
newgrp docker

# 2. 验证安装成功
docker --version
docker compose version
```

---

## 第三步：拉取 GitHub 代码并配置环境变量

```bash
# 1. 克隆你的 GitHub 仓库（默认 main 分支）
git clone https://github.com/SunhalDong/tool-agent-platform.git
cd tool-agent-platform

# 2. 复制环境变量模板并填写密钥
cp .env.example .env
nano .env
```

在 `.env` 中至少修改以下两项（其余保持默认即可）：
- `MYSQL_PASSWORD`：改为你自己的强密码
- `DEEPSEEK_API_KEY`：填入你的 DeepSeek API Key

保存退出 `nano`：`Ctrl + O` → `Enter` → `Ctrl + X`。

---

## 第四步：一键构建并启动

```bash
docker compose up -d --build
```

首次构建需拉取镜像并编译前后端（约 3~5 分钟）。查看启动状态与日志：

```bash
# 查看 3 个容器是否均为 Up (healthy)
docker compose ps

# 查看后端启动日志（看到 Started AgentApplication 即就绪）
docker compose logs -f backend
```

---

## 第五步：打开浏览器访问与云端 MCP 配置

1. 访问：`http://<你的VM外部IP>`（接口文档：`http://<你的VM外部IP>/doc.html`）
2. 默认登录账号：**`admin` / `123456`**（公网部署后建议尽快修改或新建个人账号）。
3. **在云端启用内置实用 MCP 样例（时间 / 计算器 / 天气）**：
   进入 **MCP 服务管理 → 新建 MCP 服务**，名称填 `utility_demo`，服务配置 JSON 填：
   ```json
   {
     "command": "node",
     "args": ["server.js"],
     "cwd": "/app/tools/mcp-utility-demo"
   }
   ```
   保存 → 测试连接 → 获取 MCP 工具列表 → 发布版本，再挂载到 Agent 即可在云端对话调用！

---

## 常用运维命令

```bash
# 后续代码更新并重新发布（数据与上传文件不会丢失）
cd ~/tool-agent-platform
git pull origin main
docker compose up -d --build

# 仅重启后端（修改 .env 后）
docker compose up -d backend

# 停止服务（保留数据库数据）
docker compose down
```
