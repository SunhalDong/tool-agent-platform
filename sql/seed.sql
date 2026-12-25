-- 演示用初始化数据（在 init.sql 建表后执行）
-- 说明：当前项目尚未接入登录模块，MCP 服务等资源的 user_id 外键指向 sys_user.id。
--       这里先准备一个演示用户（id=1），新建 MCP 服务时请求头 X-User-Id 缺省为 1。
USE agent;

INSERT INTO sys_user (id, username, password, nickname, email, status)
VALUES (1, 'admin', 'demo_password_hash_placeholder', '管理员', 'admin@example.com', 1)
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname), status = VALUES(status);
