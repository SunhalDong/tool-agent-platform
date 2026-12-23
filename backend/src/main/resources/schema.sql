-- 建表脚本。spring.sql.init.mode=always 时每次启动幂等执行；新增表请沿用 CREATE TABLE IF NOT EXISTS。
-- 仓库根目录 sql/init.sql 是手动建库脚本，建表部分与此文件一致，改表时两处需保持同步。

-- 示例表：用户
CREATE TABLE IF NOT EXISTS user
(
    id     BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    name   VARCHAR(64) NOT NULL COMMENT '姓名',
    age    INT         NULL COMMENT '年龄',
    gender TINYINT     NULL COMMENT '性别：0-女 1-男',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '用户（示例表）';
