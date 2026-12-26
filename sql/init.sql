-- =====================================================
-- 智能体开发与工具集成平台 - 数据库初始化脚本
-- MySQL 8.0.16+（CHECK 约束需 8.0.16 及以上才真正生效）
-- 核心实体：sys_user、agent、skill、mcp_server、tool、conversation、message、tag
-- 关联实体：agent_mcp、agent_tool、agent_skill、entity_tag、user_agent_recent
-- 手动初始化：mysql -u root -p < sql/init.sql
-- 说明：backend 启动时也会自动执行 backend/src/main/resources/schema.sql（仅建表部分），改表时两处需保持同步。
-- =====================================================

CREATE DATABASE IF NOT EXISTS agent
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

<<<<<<< HEAD
USE agent;

-- 1. 用户表
=======
-- =====================================================
-- 智能体开发与工具集成平台 - 数据库初始化脚本
-- MySQL 8.0.16+（CHECK 约束需 8.0.16 及以上才真正生效）
-- 核心实体：sys_user、agent、skill、mcp_server、tool、conversation、message、tag
-- 关联实体：agent_mcp、agent_tool、agent_skill、entity_tag、user_agent_recent
-- 说明：MCP 是协议；mcp_server 是按协议提供工具包的服务，一个服务包含多个 tool；
--       Agent 挂载 mcp_server 获得其工具池，再通过 agent_tool 白名单逐个授权。
--       连接配置只存 mcp_server 一份。
--
-- 修订 v3.1（相对 v3，采用方案 A：软删服务 + NULL + 外键，取消全部哨兵值）：
--   1. tool.mcp_server_id 改回 BIGINT NULL，并恢复物理外键
--      fk_tool_mcp_server ... ON DELETE RESTRICT；以 chk_tool_server_relation 保证
--      (MCP => 非空) 且 (BUILTIN/CUSTOM => 为空)。
--   2. mcp_server.status 的 CHECK 扩为 (0,1,2)：2=已归档（等同删除）。
--      删除服务一律走归档 UPDATE，禁止物理删除；归档后工具行仍指向有效服务 ID，
--      message.tool_id 历史引用不会断，无需 -3 之类的归档标记。
--   3. 归档流程与运行时口径同步更新；tool_code 冲突由“取消归档复用”或
--      tool_code 带服务标识解决。
--
-- 沿用 v3 的决定：
--   1. 工具启停粒度统一到工具体：agent_mcp 移除 enabled 字段，只保留挂载关系；
--      mcp_server.status 保留且参与运行时校验（status=1 才有效）。
--   2. agent_tool 统一为白名单：任何工具（MCP / BUILTIN / CUSTOM）必须在 agent_tool
--      中存在 enabled=1 的记录，才允许被该 Agent 使用；删除记录或 enabled=0 即取消授权。
--   3. BUILTIN 与 CUSTOM 共用平台进程内执行器，按 tool_code 路由到已注册处理器。
--   4. 约束补齐：mcp_server 的 (user_id, name) 唯一、health_status / transport 一致性 CHECK；
--      agent_skill 的 enabled / sort_order CHECK；message 增加
--      UNIQUE(conversation_id, message_type, tool_call_id)（TOOL_CALL 与 TOOL_RESULT 靠
--      message_type 区分，不会冲突）；token_usage 改为生成列；
--      conversation → agent 改为 RESTRICT，配合 Agent 软删除保护历史会话。
--   5. 其它：skill 唯一键改名为 uk_skill_user_name_version；tool 增加可空 user_id 记录
--      CUSTOM 工具归属；agent_mcp / agent_tool / conversation / message 注释同步新语义。
--
-- 运行时工具口径（业务层须遵守）：
--   (1) 挂载关系看 agent_mcp；服务必须 mcp_server.status=1 才有效（0禁用、2已归档均不可用）。
--   (2) 授权看 agent_tool 白名单：enabled=1 才可用；服务新增工具默认不自动授权。
--   (3) 全局禁用看 tool.status=0。
--   (4) MCP 工具须 tool_type='MCP' 且 mcp_server_id IS NOT NULL，并 join 到
--       status=1 的 mcp_server；BUILTIN / CUSTOM 工具 mcp_server_id IS NULL，直接授权。
--   (5) 执行：MCP 工具按所属 mcp_server 的连接配置调用；BUILTIN / CUSTOM 走进程内处理器。
--
-- MCP 服务归档流程（替代物理删除，必须在同一事务内由业务层完成）：
--   a. DELETE FROM agent_mcp WHERE mcp_server_id = ?;
--   b. DELETE FROM agent_tool WHERE tool_id IN (SELECT id FROM tool WHERE mcp_server_id = ?);
--   c. UPDATE tool SET status = 0 WHERE mcp_server_id = ?;
--   d. UPDATE mcp_server SET status = 2, name = CONCAT(name, '_deleted_', id) WHERE id = ?;
--   注：d 中改名是为了释放 uk_mcp_server_user_name (user_id, name)，允许日后同名新建；
--       服务行保留，fk_tool_mcp_server 的 ON DELETE RESTRICT 保证工具不会失去所属服务。
--   取消归档（重新启用）：把 status 改回 1、name 改回原名，按需恢复 tool.status，
--       再重新写入 agent_mcp 挂载与 agent_tool 授权。
--   重连 / 重建同名服务时，旧工具的 tool_code 仍占用 uk_tool_code；优先取消归档复用旧行，
--       否则同步逻辑须让 tool_code 带服务标识（如 mcp_<serverId>_<name>）避免唯一键冲突。
-- =====================================================

CREATE DATABASE IF NOT EXISTS agent
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE agent;

-- =====================================================
-- 1. 用户表
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username VARCHAR(50) NOT NULL COMMENT '用户名',
    password VARCHAR(255) NOT NULL COMMENT '密码哈希，不存储明文密码',
    nickname VARCHAR(100) DEFAULT NULL COMMENT '用户昵称',
    email VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    avatar VARCHAR(500) DEFAULT NULL COMMENT '头像地址',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1正常',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username),
    UNIQUE KEY uk_sys_user_email (email),
    CONSTRAINT chk_sys_user_status CHECK (status IN (0, 1))
<<<<<<< HEAD
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 2. Agent 智能体表
=======
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='用户表';


-- =====================================================
-- 2. Agent 智能体表
-- user_id 表达用户与 Agent 的一对多关系
-- 建议采用软删除（status）而非物理删除：物理删除会受会话 RESTRICT 保护
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS agent (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Agent ID',
    user_id BIGINT NOT NULL COMMENT '所属用户ID',
    name VARCHAR(100) NOT NULL COMMENT '智能体名称',
    description VARCHAR(500) DEFAULT NULL COMMENT '智能体描述',
    avatar VARCHAR(500) DEFAULT NULL COMMENT '智能体头像',
    system_prompt TEXT COMMENT '系统提示词',
    model_provider VARCHAR(100) NOT NULL DEFAULT 'openai-compatible' COMMENT '模型供应商',
    model_name VARCHAR(100) DEFAULT NULL COMMENT '模型名称，空则用环境变量 MODEL_ID',
    temperature DECIMAL(3,2) NOT NULL DEFAULT 0.70 COMMENT '模型温度参数',
    top_p DECIMAL(3,2) NOT NULL DEFAULT 1.00 COMMENT 'Top p 参数 0~1',
    max_tokens INT NOT NULL DEFAULT 2048 COMMENT '最大输出Token数',
    history_rounds INT NOT NULL DEFAULT 10 COMMENT '带入上下文的历史轮数',
    output_format VARCHAR(16) NOT NULL DEFAULT 'markdown' COMMENT '输出格式：text/markdown/json',
    opening_message VARCHAR(512) DEFAULT NULL COMMENT '开场白',
    suggested_questions JSON DEFAULT NULL COMMENT '引导问题数组，如 ["问题1","问题2"]',
    deep_thinking TINYINT NOT NULL DEFAULT 0 COMMENT '深度思考：0关闭，1开启',
    agent_type VARCHAR(30) NOT NULL DEFAULT 'CHAT' COMMENT 'Agent类型：CHAT对话Agent',
    edit_mode VARCHAR(20) NOT NULL DEFAULT 'SINGLE' COMMENT '编辑模式：SINGLE单人编辑',
    published_version VARCHAR(30) DEFAULT NULL COMMENT '已发布版本号',
    published_at DATETIME DEFAULT NULL COMMENT '最近发布时间',
    updated_by BIGINT DEFAULT NULL COMMENT '最后更新人ID',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0草稿，1已发布，2已下线',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_agent_user_id (user_id),
    KEY idx_agent_status (status),
    UNIQUE KEY uk_agent_user_name (user_id, name),
<<<<<<< HEAD
    CONSTRAINT fk_agent_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_agent_temperature CHECK (temperature >= 0.00 AND temperature <= 2.00),
    CONSTRAINT chk_agent_max_tokens CHECK (max_tokens > 0),
    CONSTRAINT chk_agent_top_p CHECK (top_p >= 0.00 AND top_p <= 1.00),
    CONSTRAINT chk_agent_history_rounds CHECK (history_rounds >= 0),
    CONSTRAINT chk_agent_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_agent_output_format CHECK (output_format IN ('text', 'markdown', 'json')),
    CONSTRAINT chk_agent_deep_thinking CHECK (deep_thinking IN (0, 1)),
    CONSTRAINT fk_agent_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user (id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Agent智能体表';

-- 3. Skill 技能表
=======
    CONSTRAINT fk_agent_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_agent_temperature
        CHECK (temperature >= 0.00 AND temperature <= 2.00),
    CONSTRAINT chk_agent_max_tokens
        CHECK (max_tokens > 0),
    CONSTRAINT chk_agent_top_p
        CHECK (top_p >= 0.00 AND top_p <= 1.00),
    CONSTRAINT chk_agent_history_rounds
        CHECK (history_rounds >= 0),
    CONSTRAINT chk_agent_status
        CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_agent_output_format
        CHECK (output_format IN ('text', 'markdown', 'json')),
    CONSTRAINT chk_agent_deep_thinking CHECK (deep_thinking IN (0, 1)),
    CONSTRAINT fk_agent_updated_by
        FOREIGN KEY (updated_by) REFERENCES sys_user (id)
        ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent智能体表';


-- =====================================================
-- 3. Skill 技能表
-- Skill 作为独立资源保存，可被多个 Agent 复用；同一用户下 name + version 唯一
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS skill (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Skill ID',
    user_id BIGINT NOT NULL COMMENT '拥有人ID',
    name VARCHAR(100) NOT NULL COMMENT '技能名称',
    description VARCHAR(500) DEFAULT NULL COMMENT '技能描述',
    content LONGTEXT COMMENT '技能内容，可保存Markdown指令或说明（内部创建）',
    source_type VARCHAR(20) NOT NULL DEFAULT 'INTERNAL' COMMENT '来源：INTERNAL内部创建，EXTERNAL外部导入',
    package_path VARCHAR(512) DEFAULT NULL COMMENT '外部导入包存储路径（文件树在该目录下）',
    version VARCHAR(30) NOT NULL DEFAULT '1.0.0' COMMENT '技能版本',
    published_version VARCHAR(30) DEFAULT NULL COMMENT '已发布版本号',
    published_at DATETIME DEFAULT NULL COMMENT '最近发布时间',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',
    updated_by BIGINT DEFAULT NULL COMMENT '最后更新人ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_skill_user_name_version (user_id, name, version),
    KEY idx_skill_status (status),
    KEY idx_skill_user_id (user_id),
<<<<<<< HEAD
    CONSTRAINT fk_skill_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_skill_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user (id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_skill_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_skill_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Skill技能表';

-- 4. MCP Server 服务表
=======
    CONSTRAINT fk_skill_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_skill_updated_by
        FOREIGN KEY (updated_by) REFERENCES sys_user (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_skill_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_skill_source_type CHECK (source_type IN ('INTERNAL', 'EXTERNAL'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Skill技能表';


-- =====================================================
-- 4. MCP Server 服务表
-- MCP 是协议；本表登记按协议提供工具包的服务，一个服务包含多个 Tool。
-- 连接配置只在这里存一份，tool 通过 mcp_server_id 归属到服务。
-- status 是服务级总开关与归档标记，运行时生效：0=禁用、1=启用、2=已归档（等同删除）。
-- 0 与 2 下其全部工具都不进入候选集；服务一律归档，禁止物理删除，保证 tool 的外键不断。
-- 注意：status 仅表达启用/禁用/归档，不表达草稿/发布流（虽有 published_* 字段）。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS mcp_server (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'MCP服务ID',
    user_id BIGINT NOT NULL COMMENT '拥有人ID',
    name VARCHAR(100) NOT NULL COMMENT '服务名称，同一用户下唯一',
    description VARCHAR(500) DEFAULT NULL COMMENT '服务描述',
    transport_type VARCHAR(30) NOT NULL COMMENT '传输方式：STDIO、STREAMABLE_HTTP、SSE',
    url VARCHAR(512) DEFAULT NULL COMMENT '远程服务地址（STREAMABLE_HTTP / SSE 必填）',
    command VARCHAR(255) DEFAULT NULL COMMENT '本地启动命令（STDIO 必填）',
    args JSON DEFAULT NULL COMMENT '启动参数数组（STDIO 时填）',
    env JSON DEFAULT NULL COMMENT '环境变量；敏感凭证应加密存储或使用密钥引用，不要明文落库',
    timeout_seconds INT NOT NULL DEFAULT 30 COMMENT '调用超时秒数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '服务级状态（运行时生效）：0禁用，1启用，2已归档（等同删除，不物理删行）',
    health_status VARCHAR(16) DEFAULT NULL COMMENT '最近一次测试连接结果：ok/fail，空为未测试',
    last_checked_at DATETIME DEFAULT NULL COMMENT '最近一次测试连接时间',
    tools_synced_at DATETIME DEFAULT NULL COMMENT '最近一次同步工具清单时间',
    published_version VARCHAR(30) DEFAULT NULL COMMENT '已发布版本号',
    published_at DATETIME DEFAULT NULL COMMENT '最近发布时间',
    updated_by BIGINT DEFAULT NULL COMMENT '最后更新人ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_mcp_server_user_name (user_id, name),
    KEY idx_mcp_server_status (status),
<<<<<<< HEAD
    CONSTRAINT fk_mcp_server_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_mcp_server_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user (id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_mcp_server_transport CHECK (transport_type IN ('STDIO', 'STREAMABLE_HTTP', 'SSE')),
    CONSTRAINT chk_mcp_server_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_mcp_server_timeout CHECK (timeout_seconds > 0),
    CONSTRAINT chk_mcp_server_health CHECK (health_status IS NULL OR health_status IN ('ok', 'fail')),
    CONSTRAINT chk_mcp_server_endpoint CHECK (
        (transport_type = 'STDIO' AND command IS NOT NULL AND CHAR_LENGTH(command) > 0)
        OR (transport_type IN ('STREAMABLE_HTTP', 'SSE') AND url IS NOT NULL AND CHAR_LENGTH(url) > 0)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='MCP服务登记表';

-- 5. Tool 工具表
=======
    CONSTRAINT fk_mcp_server_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_mcp_server_updated_by
        FOREIGN KEY (updated_by) REFERENCES sys_user (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_mcp_server_transport
        CHECK (transport_type IN ('STDIO', 'STREAMABLE_HTTP', 'SSE')),
    CONSTRAINT chk_mcp_server_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_mcp_server_timeout CHECK (timeout_seconds > 0),
    CONSTRAINT chk_mcp_server_health
        CHECK (health_status IS NULL OR health_status IN ('ok', 'fail')),
    CONSTRAINT chk_mcp_server_endpoint CHECK (
        (transport_type = 'STDIO'
            AND command IS NOT NULL AND CHAR_LENGTH(command) > 0)
        OR (transport_type IN ('STREAMABLE_HTTP', 'SSE')
            AND url IS NOT NULL AND CHAR_LENGTH(url) > 0)
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='MCP服务登记表';


-- =====================================================
-- 5. Tool 工具表
-- 每个 Tool 是单个具体功能，分为三类：
--   MCP     ：归属某个 mcp_server（mcp_server_id 非空），由服务同步写入；
--   BUILTIN ：平台内置工具，mcp_server_id 为空，与 CUSTOM 共用进程内执行器；
--   CUSTOM  ：平台自定义工具，mcp_server_id 为空，与 BUILTIN 共用进程内执行器。
-- 执行路由：BUILTIN / CUSTOM 均按 tool_code 查进程内已注册处理器；因此 CUSTOM 不是
-- 用户上传脚本即可运行，而是必须先有代码注册对应处理器。
-- 所属关系：mcp_server_id 可空且有物理外键，MCP 工具必填、平台工具必为空，
-- 由 chk_tool_server_relation 保证；服务归档（status=2）不删除工具行。
-- 注意：MySQL 禁止 CHECK 引用带 ON UPDATE CASCADE / ON DELETE SET NULL 等引用动作的外键列，
-- 故 fk_tool_mcp_server 只写 ON DELETE RESTRICT（不写 ON UPDATE CASCADE）；mcp_server.id 自增不变。
-- tool_code 平台内全局唯一，且是执行器路由键；建议使用 builtin_ / custom_ / mcp_<id>_ 前缀。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS tool (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Tool ID',
    tool_code VARCHAR(100) NOT NULL COMMENT '工具唯一编码（全局唯一，执行器路由键）',
    name VARCHAR(100) NOT NULL COMMENT '工具名称',
    description VARCHAR(500) DEFAULT NULL COMMENT '工具描述',
    tool_type VARCHAR(30) NOT NULL COMMENT '工具类型：MCP、BUILTIN、CUSTOM',
    mcp_server_id BIGINT DEFAULT NULL COMMENT '所属MCP服务ID，MCP工具必填；BUILTIN/CUSTOM工具为空',
    user_id BIGINT DEFAULT NULL COMMENT '归属用户ID：CUSTOM工具的所有者；BUILTIN/MCP工具为空',
    input_schema JSON DEFAULT NULL COMMENT '工具输入参数JSON Schema',
    usage_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计调用次数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tool_code (tool_code),
    KEY idx_tool_mcp_server_status (mcp_server_id, status),
    KEY idx_tool_type_status (tool_type, status),
    KEY idx_tool_user_id (user_id),
    KEY idx_tool_name (name),
<<<<<<< HEAD
    CONSTRAINT fk_tool_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tool_mcp_server FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id) ON DELETE RESTRICT,
    CONSTRAINT chk_tool_usage_count CHECK (usage_count >= 0),
    CONSTRAINT chk_tool_type CHECK (tool_type IN ('MCP', 'BUILTIN', 'CUSTOM')),
    CONSTRAINT chk_tool_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_tool_server_relation CHECK (
        (tool_type = 'MCP' AND mcp_server_id IS NOT NULL)
        OR (tool_type IN ('BUILTIN', 'CUSTOM') AND mcp_server_id IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='独立工具管理表';

-- 6. Agent-MCP 挂载关系表
=======
    CONSTRAINT fk_tool_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tool_mcp_server
        FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_tool_usage_count
        CHECK (usage_count >= 0),
    CONSTRAINT chk_tool_type
        CHECK (tool_type IN ('MCP', 'BUILTIN', 'CUSTOM')),
    CONSTRAINT chk_tool_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_tool_server_relation CHECK (
        (tool_type = 'MCP' AND mcp_server_id IS NOT NULL)
     OR (tool_type IN ('BUILTIN', 'CUSTOM') AND mcp_server_id IS NULL)
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='独立工具管理表';


-- =====================================================
-- 6. Agent-MCP 挂载关系表
-- Agent 与 MCP 服务：多对多。一行 = 该 Agent 挂载了某服务。
-- 不再带 enabled 字段：挂载只决定工具池来源；能否使用某个工具统一看 agent_tool 白名单，
-- 且服务本身必须 mcp_server.status = 1。
-- mcp_server 外键保持 RESTRICT：服务只能归档（status=2），禁止物理删除；
-- 归档前业务层需先删除挂载记录（见头部归档流程）。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS agent_mcp (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    mcp_server_id BIGINT NOT NULL COMMENT 'MCP服务ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '挂载时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_mcp (agent_id, mcp_server_id),
    KEY idx_agent_mcp_server_id (mcp_server_id),
<<<<<<< HEAD
    CONSTRAINT fk_agent_mcp_agent FOREIGN KEY (agent_id) REFERENCES agent (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_mcp_server FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Agent挂载MCP服务关联表（仅挂载关系，不含启停）';

-- 6.1 Agent-Tool 授权表（统一白名单）
=======
    CONSTRAINT fk_agent_mcp_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_mcp_server
        FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent挂载MCP服务关联表（仅挂载关系，不含启停）';


-- =====================================================
-- 6.1 Agent-Tool 授权表（统一白名单）
-- 语义（v3）：一行 = 该 Agent 对某工具的一项授权设置；
-- 任何工具（MCP / BUILTIN / CUSTOM）都必须在存在 enabled=1 记录时才允许使用。
-- 删除记录或 enabled=0 即取消授权；tool.status=0 为全局禁用，优先于本表。
-- MCP：Agent 挂载服务仅获得工具池，需业务层把要开放的工具写入 enabled=1；
--      服务新增同步工具默认不自动授权；与 agent_mcp 的挂载关系任一缺失都不可用。
-- 服务归档（status=2）前，业务层应删除其工具对应的 agent_tool 授权记录（见头部归档流程）。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS agent_tool (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    tool_id BIGINT NOT NULL COMMENT 'Tool ID',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否授权：0禁用，1启用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '设置时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_tool (agent_id, tool_id),
    KEY idx_agent_tool_tool_id (tool_id),
<<<<<<< HEAD
    CONSTRAINT fk_agent_tool_agent FOREIGN KEY (agent_id) REFERENCES agent (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_tool_tool FOREIGN KEY (tool_id) REFERENCES tool (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_agent_tool_enabled CHECK (enabled IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Agent工具授权白名单表';

-- 7. Agent-Skill 关联表
=======
    CONSTRAINT fk_agent_tool_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_tool_tool
        FOREIGN KEY (tool_id) REFERENCES tool (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_agent_tool_enabled CHECK (enabled IN (0, 1))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent工具授权白名单表';


-- =====================================================
-- 7. Agent-Skill 关联表
-- Agent 与 Skill：多对多
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS agent_skill (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    skill_id BIGINT NOT NULL COMMENT 'Skill ID',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0否，1是',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '技能加载顺序',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_skill (agent_id, skill_id),
    KEY idx_agent_skill_skill_id (skill_id),
<<<<<<< HEAD
    CONSTRAINT fk_agent_skill_agent FOREIGN KEY (agent_id) REFERENCES agent (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_skill_skill FOREIGN KEY (skill_id) REFERENCES skill (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_agent_skill_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT chk_agent_skill_sort_order CHECK (sort_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Agent与Skill多对多关联表';

-- 8. Conversation 对话会话表
=======
    CONSTRAINT fk_agent_skill_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_skill_skill
        FOREIGN KEY (skill_id) REFERENCES skill (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_agent_skill_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT chk_agent_skill_sort_order CHECK (sort_order >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent与Skill多对多关联表';


-- =====================================================
-- 8. Conversation 对话会话表
-- agent_id 表达 Agent 与 Conversation 的一对多关系。
-- 归属校验：业务层需校验 conversation.user_id 对 agent 可见（是否等于 agent.user_id
-- 或符合共享规则），数据库外键无法跨表校验该关系。
-- Agent 外键使用 RESTRICT：Agent 采用软删除；存在会话的 Agent 禁止物理删除，
-- 避免级联清空用户的全部历史消息。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS conversation (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '会话ID',
    agent_id BIGINT NOT NULL COMMENT '所属Agent ID',
    user_id BIGINT NOT NULL COMMENT '发起会话的用户ID',
    title VARCHAR(200) DEFAULT NULL COMMENT '会话标题',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0结束，1进行中',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_conversation_agent_id (agent_id),
    KEY idx_conversation_user_id (user_id),
    KEY idx_conversation_updated_at (updated_at),
<<<<<<< HEAD
    CONSTRAINT fk_conversation_agent FOREIGN KEY (agent_id) REFERENCES agent (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_conversation_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_conversation_status CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话会话表';

-- 9. Message 消息表
=======
    CONSTRAINT fk_conversation_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_conversation_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT chk_conversation_status CHECK (status IN (0, 1))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='对话会话表';


-- =====================================================
-- 9. Message 消息表
-- 普通消息、工具调用、工具返回统一保存在本表。
-- role：system、user、assistant、tool。
-- message_type：TEXT、TOOL_CALL、TOOL_RESULT。
-- 同一次工具调用的 TOOL_CALL（role=assistant）与 TOOL_RESULT（role=tool）
-- 共用同一个 tool_call_id，靠 message_type 区分，因此唯一键为
-- (conversation_id, message_type, tool_call_id)，而非仅 (conversation_id, tool_call_id)。
-- TEXT 消息 tool_call_id 为 NULL，MySQL 唯一索引允许多个 NULL。
-- tool_name 为快照；tool 删除后 tool_id 可置空但历史仍可读（服务归档不删除工具行）。
-- token_usage 由 prompt_tokens + completion_tokens 生成，写入时不要显式赋值。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS message (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    conversation_id BIGINT NOT NULL COMMENT '所属会话ID',
    sequence INT NOT NULL COMMENT '会话内消息顺序',
    role VARCHAR(20) NOT NULL COMMENT '消息角色：system、user、assistant、tool',
    message_type VARCHAR(30) NOT NULL DEFAULT 'TEXT' COMMENT '消息类型：TEXT、TOOL_CALL、TOOL_RESULT',
    content LONGTEXT COMMENT '文本消息内容或工具返回内容',
    tool_call_id VARCHAR(100) DEFAULT NULL COMMENT '模型返回的工具调用ID，用于关联调用与结果',
    tool_id BIGINT DEFAULT NULL COMMENT '关联Tool ID，工具删除后允许置空',
    tool_name VARCHAR(100) DEFAULT NULL COMMENT '工具名称快照，保留历史可读性',
    tool_arguments JSON DEFAULT NULL COMMENT '工具调用参数',
    tool_status TINYINT DEFAULT NULL COMMENT '工具调用状态：0执行中，1成功，2失败',
    error_message TEXT COMMENT '工具执行错误信息',
    duration_ms BIGINT DEFAULT NULL COMMENT '工具执行耗时，毫秒',
    prompt_tokens INT NOT NULL DEFAULT 0 COMMENT '输入Token（assistant消息）',
    completion_tokens INT NOT NULL DEFAULT 0 COMMENT '输出Token（assistant消息）',
    token_usage INT GENERATED ALWAYS AS (prompt_tokens + completion_tokens) STORED COMMENT '本条消息Token总消耗量（生成列）',
    feedback TINYINT DEFAULT NULL COMMENT '用户反馈：1点赞，-1点踩，空为无',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_conversation_sequence (conversation_id, sequence),
    UNIQUE KEY uk_message_tool_call (conversation_id, message_type, tool_call_id),
    KEY idx_message_tool_id (tool_id),
    KEY idx_message_tool_call_id (tool_call_id),
<<<<<<< HEAD
    CONSTRAINT fk_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversation (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_message_tool FOREIGN KEY (tool_id) REFERENCES tool (id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_message_role CHECK (role IN ('system', 'user', 'assistant', 'tool')),
    CONSTRAINT chk_message_type CHECK (message_type IN ('TEXT', 'TOOL_CALL', 'TOOL_RESULT')),
    CONSTRAINT chk_message_tool_status CHECK (tool_status IS NULL OR tool_status IN (0, 1, 2)),
    CONSTRAINT chk_message_token_non_negative CHECK (prompt_tokens >= 0 AND completion_tokens >= 0),
    CONSTRAINT chk_message_feedback CHECK (feedback IS NULL OR feedback IN (1, -1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话消息及工具调用记录表';

-- 10. 标签表与通用标签关联表
=======
    CONSTRAINT fk_message_conversation
        FOREIGN KEY (conversation_id) REFERENCES conversation (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_message_tool
        FOREIGN KEY (tool_id) REFERENCES tool (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_message_role
        CHECK (role IN ('system', 'user', 'assistant', 'tool')),
    CONSTRAINT chk_message_type
        CHECK (message_type IN ('TEXT', 'TOOL_CALL', 'TOOL_RESULT')),
    CONSTRAINT chk_message_tool_status
        CHECK (tool_status IS NULL OR tool_status IN (0, 1, 2)),
    CONSTRAINT chk_message_token_non_negative
        CHECK (prompt_tokens >= 0 AND completion_tokens >= 0),
    CONSTRAINT chk_message_feedback
        CHECK (feedback IS NULL OR feedback IN (1, -1))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='对话消息及工具调用记录表';


-- =====================================================
-- 10. 标签表与通用标签关联表
-- Agent / MCP 服务 / Skill 共用一套标签，每项最多 5 个（业务层校验）。
-- entity_type 区分实体类型，entity_id 为对应实体主键（无物理外键，删除实体时业务层清理）。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS tag (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '标签ID',
    name VARCHAR(50) NOT NULL COMMENT '标签名称',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_name (name)
<<<<<<< HEAD
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标签表';
=======
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='标签表';
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2

CREATE TABLE IF NOT EXISTS entity_tag (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    entity_type VARCHAR(20) NOT NULL COMMENT '实体类型：AGENT、MCP_SERVER、SKILL',
    entity_id BIGINT NOT NULL COMMENT '实体ID',
    tag_id BIGINT NOT NULL COMMENT '标签ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '打标时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_entity_tag (entity_type, entity_id, tag_id),
    KEY idx_entity_tag_tag_id (tag_id),
<<<<<<< HEAD
    CONSTRAINT fk_entity_tag_tag FOREIGN KEY (tag_id) REFERENCES tag (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_entity_tag_type CHECK (entity_type IN ('AGENT', 'MCP_SERVER', 'SKILL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='实体标签关联表';

-- 11. 用户最近使用 Agent 表
=======
    CONSTRAINT fk_entity_tag_tag
        FOREIGN KEY (tag_id) REFERENCES tag (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_entity_tag_type
        CHECK (entity_type IN ('AGENT', 'MCP_SERVER', 'SKILL'))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='实体标签关联表';

-- =====================================================
-- 11. 用户最近使用 Agent 表
-- 对话页「最近使用 / 置顶」：一行 = 某用户最近用过某 Agent。
-- 归属校验：业务层写入前校验该 Agent 对当前用户可见。
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
CREATE TABLE IF NOT EXISTS user_agent_recent (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    pinned TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0否，1是',
    last_used_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近使用时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_agent_recent (user_id, agent_id),
    KEY idx_recent_user_pinned_used (user_id, pinned, last_used_at),
<<<<<<< HEAD
    CONSTRAINT fk_recent_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_recent_agent FOREIGN KEY (agent_id) REFERENCES agent (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_recent_pinned CHECK (pinned IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户最近使用Agent表';

-- 12. 教学骨架示例表（保留以兼容 UserController）
CREATE TABLE IF NOT EXISTS user
(
    id     BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    name   VARCHAR(64) NOT NULL COMMENT '姓名',
    age    INT         NULL COMMENT '年龄',
    gender TINYINT     NULL COMMENT '性别：0-女 1-男',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '用户（示例表）';
=======
    CONSTRAINT fk_recent_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_recent_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_recent_pinned CHECK (pinned IN (0, 1))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='用户最近使用Agent表';

-- =====================================================
-- 初始化完成
-- =====================================================
>>>>>>> 3d56b4aba485e2c4b5aee65a23b4a762eaa8c2d2
