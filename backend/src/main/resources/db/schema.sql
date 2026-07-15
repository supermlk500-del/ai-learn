-- Run this schema in the database selected by MYSQL_DATABASE / DB_NAME.

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    nickname VARCHAR(100) NOT NULL,
    phone VARCHAR(30) UNIQUE NOT NULL,
    qq VARCHAR(30) UNIQUE,
    school VARCHAR(255),
    college VARCHAR(255),
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    level INT NOT NULL DEFAULT 1,
    experience INT NOT NULL DEFAULT 0,
    level_name VARCHAR(100),
    last_login_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS email_verification_code (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    target_email VARCHAR(120) NOT NULL,
    qq VARCHAR(30),
    code VARCHAR(10) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    used TINYINT(1) NOT NULL DEFAULT 0,
    expires_at DATETIME NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tech_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    parent_id BIGINT,
    level_required INT NOT NULL DEFAULT 1,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS course (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_code VARCHAR(100) UNIQUE,
    category_id BIGINT NOT NULL,
    category_name VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    difficulty INT NOT NULL DEFAULT 1,
    progress INT NOT NULL DEFAULT 0,
    total_experience INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS course_chapter (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    chapter_code VARCHAR(100) UNIQUE,
    course_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    progress INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS learning_resource (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    chapter_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    title VARCHAR(255) NOT NULL,
    file_name VARCHAR(255),
    file_resource_id BIGINT,
    difficulty INT NOT NULL DEFAULT 1,
    experience INT NOT NULL DEFAULT 0,
    completed TINYINT(1) NOT NULL DEFAULT 0,
    rewarded TINYINT(1) NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS level_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    level INT NOT NULL UNIQUE,
    level_name VARCHAR(100) NOT NULL,
    min_experience INT NOT NULL DEFAULT 0,
    badge_color VARCHAR(30) DEFAULT 'blue',
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS experience_reward_rule (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    resource_type VARCHAR(30) NOT NULL UNIQUE,
    default_experience INT NOT NULL DEFAULT 0,
    reward_once TINYINT(1) NOT NULL DEFAULT 1,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS system_setting (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    setting_group VARCHAR(50) NOT NULL,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_label VARCHAR(100) NOT NULL,
    setting_value TEXT,
    value_type VARCHAR(30) NOT NULL DEFAULT 'TEXT',
    editable TINYINT(1) NOT NULL DEFAULT 1,
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_detail (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    resource_id BIGINT NOT NULL UNIQUE,
    question_stem TEXT NOT NULL,
    option_a VARCHAR(500) NOT NULL,
    option_b VARCHAR(500) NOT NULL,
    option_c VARCHAR(500) NOT NULL,
    option_d VARCHAR(500) NOT NULL,
    correct_answer VARCHAR(10) NOT NULL,
    explanation TEXT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_attempt (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    question_id BIGINT,
    question_set_id BIGINT,
    submitted_answer VARCHAR(1000) NOT NULL,
    correct_answer VARCHAR(1000) NOT NULL,
    correct TINYINT(1) NOT NULL DEFAULT 0,
    score INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_bank (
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
);

CREATE TABLE IF NOT EXISTS question_set (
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
);

CREATE TABLE IF NOT EXISTS question_set_question (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    question_set_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_question_set_item(question_set_id, question_id)
);

CREATE TABLE IF NOT EXISTS question_session (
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
);

CREATE TABLE IF NOT EXISTS question_session_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id VARCHAR(64) NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    submitted_answer VARCHAR(1000),
    correct TINYINT(1),
    answered_at DATETIME,
    UNIQUE KEY uk_question_session_item(session_id, question_id)
);

CREATE TABLE IF NOT EXISTS question_import_batch (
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
);

CREATE TABLE IF NOT EXISTS jupyter_lab_session (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    workspace VARCHAR(255) NOT NULL,
    workspace_path VARCHAR(500) NOT NULL,
    launch_url VARCHAR(1000) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'RUNNING',
    launched_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_lab(user_id, resource_id)
);

CREATE TABLE IF NOT EXISTS jupyter_sso_ticket (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket VARCHAR(100) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    target_url VARCHAR(1000) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    used_at TIMESTAMP,
    INDEX idx_jupyter_ticket_lookup(ticket, used, expires_at),
    CONSTRAINT fk_jupyter_ticket_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS game_attempt (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    game_session_id VARCHAR(64),
    game_version_id BIGINT,
    score INT NOT NULL DEFAULT 0,
    duration_seconds INT NOT NULL DEFAULT 0,
    completed TINYINT(1) NOT NULL DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS game_definition (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    resource_id BIGINT NOT NULL UNIQUE,
    game_code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    active_version_id BIGINT,
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS game_version (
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
);

CREATE TABLE IF NOT EXISTS game_session (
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
);

CREATE TABLE IF NOT EXISTS user_resource_progress (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    progress_percent INT NOT NULL DEFAULT 0,
    completed TINYINT(1) NOT NULL DEFAULT 0,
    rewarded TINYINT(1) NOT NULL DEFAULT 0,
    last_score INT,
    current_seconds INT NOT NULL DEFAULT 0,
    duration_seconds INT NOT NULL DEFAULT 0,
    completed_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_resource(user_id, resource_id)
);

CREATE TABLE IF NOT EXISTS user_daily_learning (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    learning_date DATE NOT NULL,
    study_seconds INT NOT NULL DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_learning_date(user_id, learning_date)
);

CREATE TABLE IF NOT EXISTS experience_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_id BIGINT NOT NULL,
    amount INT NOT NULL,
    description VARCHAR(500),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_conversation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL DEFAULT 1,
    user_id BIGINT,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_call_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT,
    conversation_id BIGINT NOT NULL DEFAULT 1,
    feature VARCHAR(50) NOT NULL,
    provider VARCHAR(50) NOT NULL,
    model VARCHAR(100) NOT NULL,
    request_preview VARCHAR(500),
    response_preview VARCHAR(500),
    status VARCHAR(20) NOT NULL,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    error_message VARCHAR(500),
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS file_resource (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    original_name VARCHAR(255) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    relative_path VARCHAR(500) NOT NULL,
    file_type VARCHAR(50) NOT NULL,
    extension VARCHAR(20),
    size_bytes BIGINT NOT NULL,
    mime_type VARCHAR(100),
    created_by BIGINT,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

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

CREATE TABLE IF NOT EXISTS discussion_topic (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    pinned TINYINT(1) NOT NULL DEFAULT 0,
    reply_count INT NOT NULL DEFAULT 0,
    last_reply_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS discussion_reply (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    topic_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
);
