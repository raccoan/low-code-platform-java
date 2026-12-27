-- 页面归属迁移：新增用户外键；旧页面允许暂时没有归属，便于后续处理。
USE lowcode_java;

ALTER TABLE lc_pages
    ADD COLUMN owner_id BIGINT NULL,
    ADD CONSTRAINT fk_pages_owner
        FOREIGN KEY(owner_id)
        REFERENCES lc_users(id);
