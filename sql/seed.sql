-- 演示用初始化数据（在 init.sql 建表后执行）
--
-- 登录账号：admin / 123456（password 存 SHA-256 十六进制哈希，与 AuthServiceImpl 的校验方式一致）
-- 当前用户：前端登录后由 http.ts 统一带 Authorization: Bearer <token> 与 X-User-Id；
--          后端 MCP/Agent 等模块通过 CurrentUserSupport 读取 X-User-Id（缺省 1，即 admin）。
-- 按 PRD V1.0：只做一类用户（平台用户）；MCP 服务的可见范围用 is_public（公开/私密）表达。
USE agent;

-- 防止在默认 GBK 等非 UTF-8 客户端（如 Windows 下的 mysql 命令行）导入时把中文写成乱码
SET NAMES utf8mb4;

INSERT INTO sys_user (id, username, password, nickname, email, status)
VALUES (1, 'admin', '8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92', '管理员', 'admin@example.com', 1)
ON DUPLICATE KEY UPDATE
    password = VALUES(password),
    nickname = VALUES(nickname),
    email = VALUES(email),
    status = VALUES(status);
