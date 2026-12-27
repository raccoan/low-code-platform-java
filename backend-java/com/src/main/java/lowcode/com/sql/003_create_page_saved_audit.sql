-- 保存事件审计表：用事件 ID 作为主键，防止重复消费产生重复记录。
USE lowcode_java;

CREATE TABLE IF NOT EXISTS lc_page_saved_audit (
                                                   event_id VARCHAR(36) NOT NULL PRIMARY KEY,
    page_id VARCHAR(32) NOT NULL,
    version INT NOT NULL,
    received_at DATETIME NOT NULL
    ) ENGINE=InnoDB;
