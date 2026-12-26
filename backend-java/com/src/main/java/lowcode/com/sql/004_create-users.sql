-- 用户身份认证表：保存用户标识、唯一用户名和 BCrypt 密码哈希。
USE lowcode_java;

CREATE TABLE IF NOT EXISTS lc_users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, -- 自动生成用户 ID，供页面归属使用
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL, -- 保存哈希，认证时由 PasswordEncoder 校验
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    );
