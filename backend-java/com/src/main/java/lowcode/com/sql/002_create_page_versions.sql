USE lowcode_java;

CREATE TABLE IF NOT EXISTS lc_page_versions (
                                                id VARCHAR(32) PRIMARY KEY,
    page_id VARCHAR(32) NOT NULL,
    version INT NOT NULL,
    `schema` JSON NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uq_lc_page_version UNIQUE (page_id, version),
    CONSTRAINT fk_lc_page_versions_page
    FOREIGN KEY (page_id) REFERENCES lc_pages (id)
    ON DELETE CASCADE
    ) ENGINE=InnoDB;