-- 建表脚本（手动初始化数据库时使用）：mysql -u root -p < sql/init.sql
-- backend 启动时也会自动执行 backend/src/main/resources/schema.sql（仅建表部分），改表时两处需保持一致。

CREATE DATABASE IF NOT EXISTS agent DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE agent;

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
