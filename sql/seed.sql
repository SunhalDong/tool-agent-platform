-- 演示用初始化数据（在 init.sql 建表后执行）
--
-- 按 PRD V1.0：只做一类用户（平台用户）。当前项目尚未接入登录模块，
-- 后端用请求头 X-User-Id 标识当前用户，缺省 1；这里准备平台账号 id=1。
-- MCP 服务的可见范围用 is_public（公开/私密）表达，不做管理员/普通用户的角色隔离。
USE agent;

INSERT INTO sys_user (id, username, password, nickname, email, status)
VALUES (1, 'admin', 'demo_password_hash_placeholder', '管理员', 'admin@example.com', 1)
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname), status = VALUES(status);
