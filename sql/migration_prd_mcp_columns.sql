-- 已有 v3.1 库升级脚本（仅老库需要执行一次；全新执行 sql/init.sql 的库已包含这两列）
-- PRD V1.0 对齐：mcp_server 增加 is_public（公开/私密）与 cwd（STDIO 工作目录）
USE agent;

ALTER TABLE mcp_server
    ADD COLUMN cwd VARCHAR(512) DEFAULT NULL COMMENT 'STDIO 工作目录（PRD：安装方式 JSON 配置的 cwd 字段）' AFTER env,
    ADD COLUMN is_public TINYINT NOT NULL DEFAULT 1 COMMENT '公开/私密：0私密（仅自己可见），1公开（所有用户可见）' AFTER status,
    ADD CONSTRAINT chk_mcp_server_public CHECK (is_public IN (0, 1));
