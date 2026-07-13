-- One-time upgrade for a MySQL database created before the question-set/game-package redesign.
-- Back up the database first. Run this file exactly once, then run content-seed-mysql.sql.
USE python_ai_platform_new;

ALTER TABLE course ADD COLUMN course_code VARCHAR(100) NULL AFTER id;
ALTER TABLE course ADD UNIQUE KEY uk_course_code(course_code);
ALTER TABLE course_chapter ADD COLUMN chapter_code VARCHAR(100) NULL AFTER id;
ALTER TABLE course_chapter ADD UNIQUE KEY uk_chapter_code(chapter_code);

UPDATE course SET course_code = 'ML-LR' WHERE id = 1;
UPDATE course SET course_code = 'DL-CNN' WHERE id = 2;
UPDATE course SET course_code = 'NN-BASIC' WHERE id = 3;
UPDATE course SET course_code = 'PY-DATA' WHERE id = 4;
UPDATE course_chapter SET chapter_code = 'ML-LR-01' WHERE id = 101;
UPDATE course_chapter SET chapter_code = 'ML-LR-02' WHERE id = 102;
UPDATE course_chapter SET chapter_code = 'DL-CNN-01' WHERE id = 201;
UPDATE course_chapter SET chapter_code = 'NN-BASIC-01' WHERE id = 301;
UPDATE course_chapter SET chapter_code = 'PY-DATA-01' WHERE id = 401;

ALTER TABLE question_attempt MODIFY submitted_answer VARCHAR(1000) NOT NULL;
ALTER TABLE question_attempt MODIFY correct_answer VARCHAR(1000) NOT NULL;
ALTER TABLE question_attempt ADD COLUMN question_id BIGINT NULL AFTER resource_id;
ALTER TABLE question_attempt ADD COLUMN question_set_id BIGINT NULL AFTER question_id;

CREATE TABLE question_bank (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    question_code VARCHAR(100) NOT NULL UNIQUE,
    course_id BIGINT,
    chapter_id BIGINT,
    question_type VARCHAR(30) NOT NULL,
    stem TEXT NOT NULL,
    options_json JSON,
    correct_answer VARCHAR(1000) NOT NULL,
    explanation TEXT,
    difficulty INT NOT NULL DEFAULT 1,
    experience INT NOT NULL DEFAULT 0,
    knowledge_points VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_question_filter(course_id, chapter_id, question_type, difficulty, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_set (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    set_code VARCHAR(100) NOT NULL UNIQUE,
    resource_id BIGINT UNIQUE,
    course_id BIGINT NOT NULL,
    chapter_id BIGINT,
    title VARCHAR(255) NOT NULL,
    mode VARCHAR(20) NOT NULL DEFAULT 'ORDERED',
    draw_count INT NOT NULL DEFAULT 0,
    pass_score INT NOT NULL DEFAULT 60,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    sort_order INT NOT NULL DEFAULT 0,
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_set_question (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    question_set_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_question_set_item(question_set_id, question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_session (
    id VARCHAR(64) PRIMARY KEY,
    user_id BIGINT,
    question_set_id BIGINT,
    resource_id BIGINT,
    source_type VARCHAR(20) NOT NULL,
    total_count INT NOT NULL DEFAULT 0,
    answered_count INT NOT NULL DEFAULT 0,
    correct_count INT NOT NULL DEFAULT 0,
    pass_score INT NOT NULL DEFAULT 60,
    completed TINYINT(1) NOT NULL DEFAULT 0,
    passed TINYINT(1) NOT NULL DEFAULT 0,
    started_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME,
    expires_at DATETIME NOT NULL,
    INDEX idx_question_session_user(user_id, started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_session_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id VARCHAR(64) NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    submitted_answer VARCHAR(1000),
    correct TINYINT(1),
    answered_at DATETIME,
    UNIQUE KEY uk_question_session_item(session_id, question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE question_import_batch (
    id VARCHAR(64) PRIMARY KEY,
    original_name VARCHAR(255) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    report_json LONGTEXT NOT NULL,
    asset_base_path VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'PREVIEWED',
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    committed_at DATETIME,
    expires_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE game_attempt ADD COLUMN game_session_id VARCHAR(64) NULL AFTER resource_id;
ALTER TABLE game_attempt ADD COLUMN game_version_id BIGINT NULL AFTER game_session_id;

CREATE TABLE game_definition (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    resource_id BIGINT NOT NULL UNIQUE,
    game_code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    active_version_id BIGINT,
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE game_version (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    game_definition_id BIGINT NOT NULL,
    version VARCHAR(50) NOT NULL,
    runtime VARCHAR(20) NOT NULL DEFAULT 'STATIC',
    package_path VARCHAR(500) NOT NULL,
    entry_path VARCHAR(500) NOT NULL,
    service_url VARCHAR(1000),
    completion_mode VARCHAR(30) NOT NULL DEFAULT 'OBJECTIVE',
    pass_score INT NOT NULL DEFAULT 60,
    viewport_width INT NOT NULL DEFAULT 1280,
    viewport_height INT NOT NULL DEFAULT 720,
    responsive TINYINT(1) NOT NULL DEFAULT 1,
    permissions_json JSON,
    manifest_json JSON NOT NULL,
    package_hash VARCHAR(128),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_game_version(game_definition_id, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE game_session (
    id VARCHAR(64) PRIMARY KEY,
    nonce VARCHAR(64) NOT NULL,
    user_id BIGINT,
    resource_id BIGINT NOT NULL,
    game_version_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'STARTED',
    started_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME,
    expires_at DATETIME NOT NULL,
    INDEX idx_game_session_user(user_id, started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
