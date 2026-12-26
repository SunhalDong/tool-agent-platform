-- 已有库升级脚本：agent 表增加 is_public（公开/私密）字段
-- 来源：远端 dev_3 提交 0b8952c「fix[数据库] 增加agent表is_public字段」；全新执行 sql/init.sql 的库已包含该列。
USE agent;

ALTER TABLE agent
    ADD COLUMN is_public TINYINT NOT NULL DEFAULT 0 COMMENT '是否公开：0私密，1公开' AFTER status,
    ADD CONSTRAINT chk_agent_is_public CHECK (is_public IN (0, 1));
