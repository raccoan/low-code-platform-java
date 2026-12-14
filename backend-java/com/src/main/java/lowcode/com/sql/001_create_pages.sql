CREATE DATABASE IF NOT EXISTS lowcode_java CHARACTER SET utf8mb4;
USE lowcode_java;

CREATE TABLE IF NOT EXISTS lc_pages(
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    name_key VARCHAR(191) NOT NULL UNIQUE,
    description VARCHAR(2000) NOT NULL DEFAULT '',
    `schema` JSON NOT NULL,
    revision INT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);