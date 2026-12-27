-- 切换到低代码平台数据库
USE lowcode_java;

-- 使用用户ID和规范化名称建立联合唯一索引
-- 同时移除旧的全表名称唯一索引
ALTER TABLE lc_pages
    ADD UNIQUE INDEX uq_lc_pages_owner_name (owner_id, name_key),
DROP INDEX name_key;