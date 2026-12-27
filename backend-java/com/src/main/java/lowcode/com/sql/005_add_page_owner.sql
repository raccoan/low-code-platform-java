USE lowcode_java;

ALTER TABLE lc_pages
    ADD COLUMN owner_id BIGINT NULL,
    ADD CONSTRAINT fk_pages_owner
        FOREIGN KEY(owner_id)
        REFERENCES lc_users(id);