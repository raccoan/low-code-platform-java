-- 确保后续创建的页面必须具有用户归属
USE lowcode_java;

ALTER TABLE lc_pages
    MODIFY COLUMN owner_id BIGINT NOT NULL;