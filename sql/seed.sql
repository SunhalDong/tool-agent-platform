-- 演示用初始化数据（在 init.sql 建表后执行）
--
-- 演示身份约定（当前项目尚未接入登录模块，用请求头 X-User-Id 标识当前用户，缺省 1）：
--   id=1 admin   管理员（平台账号）：以它创建的 MCP 服务视为「平台内置 / 基础 MCP」——
--                所有用户可见、只读、可被任意 Agent 挂载使用
--   id=2 xiaowang 演示用户“小王”：可登记并管理自己的「用户 MCP」（仅本人可见、可改）
--
-- 前端右上角有「演示身份」下拉，可在 管理员(1) / 小王(2) 之间切换；接入登录模块后应改为真实登录态。
USE agent;

INSERT INTO sys_user (id, username, password, nickname, email, status)
VALUES (1, 'admin', 'demo_password_hash_placeholder', '管理员', 'admin@example.com', 1)
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname), status = VALUES(status);

INSERT INTO sys_user (id, username, password, nickname, email, status)
VALUES (2, 'xiaowang', 'demo_password_hash_placeholder', '小王（演示用户）', 'xiaowang@example.com', 1)
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname), status = VALUES(status);
