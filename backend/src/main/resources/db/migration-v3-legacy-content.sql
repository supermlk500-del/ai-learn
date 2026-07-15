-- Existing MySQL installations: run this once before invoking the legacy-content migration API.
USE python_ai_platform_new;

CREATE TABLE IF NOT EXISTS content_migration_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    migration_key VARCHAR(200) NOT NULL UNIQUE,
    content_type VARCHAR(30) NOT NULL,
    target_id BIGINT,
    source_path VARCHAR(500),
    source_hash VARCHAR(128),
    details_json LONGTEXT,
    applied_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
