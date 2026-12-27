-- 初始化数据库和页面主表，保存每张页面的当前画布及版本号。
CREATE DATABASE IF NOT EXISTS lowcode_java CHARACTER SET utf8mb4;
USE lowcode_java;

CREATE TABLE IF NOT EXISTS lc_pages(
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    name_key VARCHAR(191) NOT NULL UNIQUE, -- 规范化名称，当前在全表范围唯一
    description VARCHAR(2000) NOT NULL DEFAULT '',
    `schema` JSON NOT NULL,
    revision INT NOT NULL DEFAULT 1, -- 当前版本号，用于并发更新检查
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);
