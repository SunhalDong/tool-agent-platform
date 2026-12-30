# backend · 智能体平台后端（教学骨架）

基于 Spring Boot 的后端基础框架，位于仓库的 `backend/` 目录：只包含工程骨架和一个**用户示例模块**，用于演示"Controller → Service → Mapper → MySQL"的完整调用链。后续的智能体、知识库、模型管理等模块都按示例模块的结构新增。

## 技术栈

| 类别 | 技术 | 版本 |
| --- | --- | --- |
| 语言 | JDK | 17 |
| 框架 | Spring Boot | 3.5.12 |
| AI | Spring AI（对话模块已装配；依赖由 BOM 管理） | 1.1.4 |
| 持久层 | MyBatis-Plus（分页插件需单独引入 `mybatis-plus-jsqlparser`，已配置） | 3.5.19 |
| 数据库 | MySQL | 8 |
| 接口文档 | Knife4j（OpenAPI 3） | 5.0.0 |
| 工具 | Lombok、Maven 3.6.3+ | |

## 目录结构

```
backend
├── pom.xml
├── README.md                              # 本文件
├── requests.http                          # 接口调试脚本，逐条执行
└── src/main
    ├── java/com/unionbigdata/teaching
    │   ├── AgentApplication.java          # 启动类（@MapperScan）
    │   ├── common                         # 通用件：所有模块共用
    │   │   ├── Result.java                #   统一响应体 {code, msg, content}
    │   │   ├── BusinessException.java     #   业务异常
    │   │   └── GlobalExceptionHandler.java #   全局异常处理，统一转成 Result
    │   ├── config
    │   │   ├── SwaggerConfig.java         #   OpenAPI 文档信息
    │   │   └── MybatisPlusConfig.java     #   分页插件
    │   ├── controller                     # 接口层：接收参数、调用 service、包装 Result
    │   │   ├── HealthController.java      #   GET /health
    │   │   └── UserController.java        #   /user 增删改查、列表、分页
    │   ├── entity                         # 数据库实体，与表一一对应
    │   │   └── UserEntity.java
    │   ├── mapper                         # 数据访问层
    │   │   ├── UserMapper.java            #   继承 BaseMapper 拥有单表 CRUD
    │   │   └── xml/UserMapper.xml         #   手写 SQL（动态 SQL 示例）
    │   ├── service                        # 业务层
    │   │   ├── IUserService.java          #   接口
    │   │   └── impl/UserServiceImpl.java  #   实现：业务规则、VO/Entity 互转
    │   └── vo                             # 接口入参 / 出参
    │       └── UserVO.java
    └── resources
        ├── application.yml                # 配置（数据库、MyBatis-Plus、Knife4j）
        └── schema.sql                     # 建表脚本，启动时幂等执行
```

## 快速开始

1. **前置条件**：JDK 17、Maven 3.6.3+、MySQL 8。
2. **数据库**：默认连接 `127.0.0.1:3306`，账号 `root / 123456`，库名 `agent`。账号有建库权限时首次启动会自动建库、建表（`schema.sql`）。环境不同用环境变量覆盖，见下表。
3. **启动**（任选其一；命令行方式先进入 `backend` 目录）：
   - IDEA 中直接运行 `AgentApplication`
   - `mvn spring-boot:run`
   - `mvn clean package` 后 `java -jar target/agent-0.0.1-SNAPSHOT.jar`
4. **验证**：
   - 日志出现 `Application 'agent' is running!`
   - 打开 <http://localhost:8080/doc.html>（Knife4j 调试界面）
   - `GET http://localhost:8080/health` 返回 `"db":"UP"`
   - 在 `requests.http` 中从上到下逐条执行用户接口

## 配置项

| 环境变量 | 用途 | 缺省 |
| --- | --- | --- |
| MYSQL_HOST / MYSQL_PORT | MySQL 地址、端口 | 127.0.0.1 / 3306 |
| MYSQL_DB | 库名 | agent |
| MYSQL_USER / MYSQL_PASSWORD | MySQL 账号（需有建库建表权限） | root / 123456 |
| MODEL_BASE_URL | 模型根地址（兼容 OpenAI Chat Completions 协议） | 空 |
| MODEL_API_KEY | 模型密钥，不要写进代码或提交到仓库 | 空 |
| MODEL_ID | 模型标识 | 空 |

PowerShell 示例：

```powershell
cd backend
$env:MYSQL_PASSWORD = "你的密码"
mvn spring-boot:run
```

## 代码约定

| 层 | 职责 | 注意 |
| --- | --- | --- |
| controller | 接收 HTTP 请求，参数校验（`@Valid`），调用 service，返回 `Result` | 不写业务规则，不直接调用 mapper |
| service / impl | 业务规则、事务（`@Transactional`）、Entity 与 VO 互转 | 规则不满足时抛 `BusinessException` |
| mapper / xml | 数据库访问 | 单表 CRUD 直接用 `BaseMapper`；复杂 SQL 写在 XML |
| entity | 与表一一对应 | 不直接返回给前端 |
| vo | 接口入参与出参 | 用校验注解声明入参约束 |
| common | `Result`、`BusinessException`、`GlobalExceptionHandler` | 所有接口统一返回 `Result`，HTTP 状态码固定 200，成败看 `code`（`200` 成功 / `404` 接口不存在 / `500` 失败） |
| config | `SwaggerConfig`、`MybatisPlusConfig` | |

**一次请求的流程**：`HTTP 请求 → Controller（校验参数）→ Service（业务规则）→ Mapper（SQL）→ MySQL → 原路返回 → 包装成 Result`。

## 新增一个模块的步骤

以"知识库 document"为例，照着用户模块复制：

1. `schema.sql`：追加 `CREATE TABLE IF NOT EXISTS document (...)`，并同步到仓库根目录的 `sql/init.sql`（手动建库脚本）。
2. `entity/DocumentEntity.java`：`@TableName("document")` + 字段。
3. `mapper/DocumentMapper.java`：`extends BaseMapper<DocumentEntity>`；需要手写 SQL 时在同目录 `xml/DocumentMapper.xml` 中实现。
4. `service/IDocumentService.java` 与 `service/impl/DocumentServiceImpl.java`。
5. `controller/DocumentController.java`：`@Tag`、`@Operation` 写清文档说明，返回 `Result<T>`。
6. `requests.http`：补充调试请求。

mapper 接口放在 `mapper` 包下即可被 `@MapperScan` 扫描到；Mapper XML 放在 `mapper/xml` 下才会被打包（见 `pom.xml` 的 `<resources>`）。

## Spring AI 说明

- 依赖已预置：`spring-ai-bom`（版本管理）、`spring-ai-openai`、`spring-ai-client-chat`，与 agent-demo 使用的坐标一致。
- `spring-ai-openai` / `spring-ai-client-chat` 是**库而不是 starter**，`application.yml` 里写 `spring.ai.openai.*` 不会自动装配。需要手动用 `OpenAiApi` → `OpenAiChatModel` → `ChatClient` 构建，可参考 agent-demo 的 `SpringAiEngine`。
- 模型地址、密钥只从环境变量 `MODEL_BASE_URL` / `MODEL_API_KEY` / `MODEL_ID` 读取，禁止写进代码或提交到仓库。
