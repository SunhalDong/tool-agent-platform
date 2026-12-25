-- =====================================================
-- 智能体开发与工具集成平台 - 数据库初始化脚本
-- MySQL 8.0+
-- 核心实体：sys_user、agent、skill、mcp_server、tool、conversation、message、tag
-- 关联实体：agent_mcp、agent_tool、agent_skill、entity_tag、user_agent_recent
-- 说明：MCP 是协议；mcp_server 是按协议提供工具包的服务，一个服务包含多个 tool；
--       Agent 挂载 mcp_server 获得其全部工具。连接配置只存 mcp_server 一份。
-- 修订（v2）：补 mcp_server 表与 agent_mcp 挂载表，保留 agent_tool 做单工具启停；补 agent 原型参数字段；
--       conversation 补 user_id；skill 加 (name, version) 唯一键；message 补反馈与 token 拆分。
-- =====================================================

CREATE DATABASE IF NOT EXISTS agent
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE agent;

-- =====================================================
-- 1. 用户表
-- =====================================================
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
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='用户表';


-- =====================================================
-- 2. Agent 智能体表
-- user_id 表达用户与 Agent 的一对多关系
-- =====================================================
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
-- Skill 作为独立资源保存，可被多个 Agent 复用
-- =====================================================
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
    UNIQUE KEY uk_skill_name_version (name, version),
    KEY idx_skill_status (status),
    KEY idx_skill_user_id (user_id),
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
-- =====================================================
CREATE TABLE IF NOT EXISTS mcp_server (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'MCP服务ID',
    user_id BIGINT NOT NULL COMMENT '拥有人ID',
    name VARCHAR(100) NOT NULL COMMENT '服务名称',
    description VARCHAR(500) DEFAULT NULL COMMENT '服务描述',
    transport_type VARCHAR(30) NOT NULL COMMENT '传输方式：STDIO、STREAMABLE_HTTP、SSE',
    url VARCHAR(512) DEFAULT NULL COMMENT '远程服务地址（HTTP/SSE 时填）',
    command VARCHAR(255) DEFAULT NULL COMMENT '本地启动命令（STDIO 时填）',
    args JSON DEFAULT NULL COMMENT '启动参数数组（STDIO 时填）',
    env JSON DEFAULT NULL COMMENT '环境变量；敏感凭证应加密或使用密钥引用',
    timeout_seconds INT NOT NULL DEFAULT 30 COMMENT '调用超时秒数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',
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
    UNIQUE KEY uk_mcp_server_name (name),
    KEY idx_mcp_server_status (status),
    KEY idx_mcp_server_user_id (user_id),
    CONSTRAINT fk_mcp_server_user
        FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_mcp_server_updated_by
        FOREIGN KEY (updated_by) REFERENCES sys_user (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_mcp_server_transport
        CHECK (transport_type IN ('STDIO', 'STREAMABLE_HTTP', 'SSE')),
    CONSTRAINT chk_mcp_server_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_mcp_server_timeout CHECK (timeout_seconds > 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='MCP服务登记表';


-- =====================================================
-- 5. Tool 工具表
-- 每个 Tool 是单个具体功能；MCP 类型工具归属某个 mcp_server，
-- BUILTIN/CUSTOM 工具 mcp_server_id 为空。连接配置在 mcp_server 表，不在此重复存。
-- input_schema：工具输入参数的 JSON Schema。
-- tool_code：平台内唯一标识，避免不同来源工具同名冲突。
-- =====================================================
CREATE TABLE IF NOT EXISTS tool (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Tool ID',
    tool_code VARCHAR(100) NOT NULL COMMENT '工具唯一编码',
    name VARCHAR(100) NOT NULL COMMENT '工具名称',
    description VARCHAR(500) DEFAULT NULL COMMENT '工具描述',
    tool_type VARCHAR(30) NOT NULL DEFAULT 'MCP' COMMENT '工具类型：MCP、BUILTIN、CUSTOM',
    mcp_server_id BIGINT DEFAULT NULL COMMENT '所属MCP服务ID，非MCP工具为空',
    input_schema JSON DEFAULT NULL COMMENT '工具输入参数JSON Schema',
    usage_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计调用次数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用，1启用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tool_code (tool_code),
    KEY idx_tool_name (name),
    KEY idx_tool_type_status (tool_type, status),
    KEY idx_tool_mcp_server_id (mcp_server_id),
    CONSTRAINT fk_tool_mcp_server
        FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_tool_usage_count
        CHECK (usage_count >= 0),
    CONSTRAINT chk_tool_type
        CHECK (tool_type IN ('MCP', 'BUILTIN', 'CUSTOM')),
    CONSTRAINT chk_tool_status CHECK (status IN (0, 1))
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='独立工具管理表';


-- =====================================================
-- 6. Agent-MCP 关联表
-- Agent 与 MCP 服务：多对多（挂载服务即获得其全部工具）
-- =====================================================
CREATE TABLE IF NOT EXISTS agent_mcp (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    mcp_server_id BIGINT NOT NULL COMMENT 'MCP服务ID',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0否，1是',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_mcp (agent_id, mcp_server_id),
    KEY idx_agent_mcp_server_id (mcp_server_id),
    CONSTRAINT fk_agent_mcp_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_mcp_server
        FOREIGN KEY (mcp_server_id) REFERENCES mcp_server (id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent与MCP服务多对多关联表';


-- =====================================================
-- 6.1 Agent-Tool 启停表
-- 挂载粒度是 MCP 服务（agent_mcp），但允许单独禁用服务内的某个工具。
-- 语义：一行 = 该 Agent 对某工具的启停设置；没有记录默认启用
--       （前提是工具所属服务已被该 Agent 挂载，或工具为 BUILTIN/CUSTOM）。
-- 对话组装工具时：取已挂载服务的全部工具，减去本表 enabled=0 的。
-- =====================================================
CREATE TABLE IF NOT EXISTS agent_tool (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    tool_id BIGINT NOT NULL COMMENT 'Tool ID',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0禁用，1启用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '设置时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_tool (agent_id, tool_id),
    KEY idx_agent_tool_tool_id (tool_id),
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
  COMMENT='Agent单工具启停设置表';

-- =====================================================
-- 7. Agent-Skill 关联表
-- Agent 与 Skill：多对多
-- =====================================================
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
    CONSTRAINT fk_agent_skill_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_agent_skill_skill
        FOREIGN KEY (skill_id) REFERENCES skill (id)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='Agent与Skill多对多关联表';


-- =====================================================
-- 8. Conversation 对话会话表
-- agent_id 表达 Agent 与 Conversation 的一对多关系
-- =====================================================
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
    CONSTRAINT fk_conversation_agent
        FOREIGN KEY (agent_id) REFERENCES agent (id)
        ON DELETE CASCADE ON UPDATE CASCADE,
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
-- TOOL_CALL 与 TOOL_RESULT 可通过 tool_call_id 对应。
-- =====================================================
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
    token_usage INT NOT NULL DEFAULT 0 COMMENT '本条消息Token总消耗量',
    feedback TINYINT DEFAULT NULL COMMENT '用户反馈：1点赞，-1点踩，空为无',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_conversation_sequence (conversation_id, sequence),
    KEY idx_message_tool_id (tool_id),
    KEY idx_message_tool_call_id (tool_call_id),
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
    CONSTRAINT chk_message_token_usage
        CHECK (token_usage >= 0 AND prompt_tokens >= 0 AND completion_tokens >= 0),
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
CREATE TABLE IF NOT EXISTS tag (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '标签ID',
    name VARCHAR(50) NOT NULL COMMENT '标签名称',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_name (name)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci
  COMMENT='标签表';

CREATE TABLE IF NOT EXISTS entity_tag (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    entity_type VARCHAR(20) NOT NULL COMMENT '实体类型：AGENT、MCP_SERVER、SKILL',
    entity_id BIGINT NOT NULL COMMENT '实体ID',
    tag_id BIGINT NOT NULL COMMENT '标签ID',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '打标时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_entity_tag (entity_type, entity_id, tag_id),
    KEY idx_entity_tag_tag_id (tag_id),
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
-- =====================================================
CREATE TABLE IF NOT EXISTS user_agent_recent (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    agent_id BIGINT NOT NULL COMMENT 'Agent ID',
    pinned TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0否，1是',
    last_used_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近使用时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_agent_recent (user_id, agent_id),
    KEY idx_recent_user_pinned_used (user_id, pinned, last_used_at),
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
