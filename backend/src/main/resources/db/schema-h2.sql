CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    last_login_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS email_verification_code (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_email VARCHAR(120) NOT NULL,
    qq VARCHAR(30),
    code VARCHAR(10) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tech_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    parent_id BIGINT,
    level_required INT NOT NULL DEFAULT 1,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS course (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL,
    category_name VARCHAR(100) NOT NULL,
    title VARCHAR(255) NOT NULL,
    description CLOB,
    difficulty INT NOT NULL DEFAULT 1,
    progress INT NOT NULL DEFAULT 0,
    total_experience INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE course ADD COLUMN IF NOT EXISTS course_code VARCHAR(100);

CREATE TABLE IF NOT EXISTS course_chapter (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description CLOB,
    progress INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE course_chapter ADD COLUMN IF NOT EXISTS chapter_code VARCHAR(100);

CREATE TABLE IF NOT EXISTS learning_resource (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    chapter_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    title VARCHAR(255) NOT NULL,
    file_name VARCHAR(255),
    file_resource_id BIGINT,
    difficulty INT NOT NULL DEFAULT 1,
    experience INT NOT NULL DEFAULT 0,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    rewarded BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE learning_resource ADD COLUMN IF NOT EXISTS file_resource_id BIGINT;

CREATE TABLE IF NOT EXISTS level_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    level INT NOT NULL UNIQUE,
    level_name VARCHAR(100) NOT NULL,
    min_experience INT NOT NULL DEFAULT 0,
    badge_color VARCHAR(30) DEFAULT 'blue',
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS experience_reward_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    resource_type VARCHAR(30) NOT NULL UNIQUE,
    default_experience INT NOT NULL DEFAULT 0,
    reward_once BOOLEAN NOT NULL DEFAULT TRUE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS system_setting (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    setting_group VARCHAR(50) NOT NULL,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_label VARCHAR(100) NOT NULL,
    setting_value CLOB,
    value_type VARCHAR(30) NOT NULL DEFAULT 'TEXT',
    editable BOOLEAN NOT NULL DEFAULT TRUE,
    description VARCHAR(500),
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_detail (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    resource_id BIGINT NOT NULL UNIQUE,
    question_stem CLOB NOT NULL,
    option_a VARCHAR(500) NOT NULL,
    option_b VARCHAR(500) NOT NULL,
    option_c VARCHAR(500) NOT NULL,
    option_d VARCHAR(500) NOT NULL,
    correct_answer VARCHAR(10) NOT NULL,
    explanation CLOB,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_attempt (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    submitted_answer VARCHAR(1000) NOT NULL,
    correct_answer VARCHAR(1000) NOT NULL,
    correct BOOLEAN NOT NULL DEFAULT FALSE,
    score INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE question_attempt ADD COLUMN IF NOT EXISTS question_id BIGINT;
ALTER TABLE question_attempt ADD COLUMN IF NOT EXISTS question_set_id BIGINT;
ALTER TABLE question_attempt ALTER COLUMN submitted_answer VARCHAR(1000);
ALTER TABLE question_attempt ALTER COLUMN correct_answer VARCHAR(1000);

CREATE TABLE IF NOT EXISTS question_bank (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_code VARCHAR(100) NOT NULL UNIQUE,
    course_id BIGINT,
    chapter_id BIGINT,
    question_type VARCHAR(30) NOT NULL,
    stem CLOB NOT NULL,
    options_json CLOB,
    correct_answer VARCHAR(1000) NOT NULL,
    explanation CLOB,
    difficulty INT NOT NULL DEFAULT 1,
    experience INT NOT NULL DEFAULT 0,
    knowledge_points VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_set (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS question_set_question (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    question_set_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(question_set_id, question_id)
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
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    passed BOOLEAN NOT NULL DEFAULT FALSE,
    started_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS question_session_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    question_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    submitted_answer VARCHAR(1000),
    correct BOOLEAN,
    answered_at TIMESTAMP,
    UNIQUE(session_id, question_id)
);

CREATE TABLE IF NOT EXISTS question_import_batch (
    id VARCHAR(64) PRIMARY KEY,
    original_name VARCHAR(255) NOT NULL,
    payload_json CLOB NOT NULL,
    report_json CLOB NOT NULL,
    asset_base_path VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'PREVIEWED',
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    committed_at TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS jupyter_lab_session (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    workspace VARCHAR(255) NOT NULL,
    workspace_path VARCHAR(500) NOT NULL,
    launch_url VARCHAR(1000) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'RUNNING',
    launched_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, resource_id)
);

CREATE TABLE IF NOT EXISTS jupyter_sso_ticket (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket VARCHAR(100) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    target_url VARCHAR(1000) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    used_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS game_attempt (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    score INT NOT NULL DEFAULT 0,
    duration_seconds INT NOT NULL DEFAULT 0,
    completed BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE game_attempt ADD COLUMN IF NOT EXISTS game_session_id VARCHAR(64);
ALTER TABLE game_attempt ADD COLUMN IF NOT EXISTS game_version_id BIGINT;

CREATE TABLE IF NOT EXISTS game_definition (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    resource_id BIGINT NOT NULL UNIQUE,
    game_code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    active_version_id BIGINT,
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS game_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    responsive BOOLEAN NOT NULL DEFAULT TRUE,
    permissions_json CLOB,
    manifest_json CLOB NOT NULL,
    package_hash VARCHAR(128),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(game_definition_id, version)
);

CREATE TABLE IF NOT EXISTS game_session (
    id VARCHAR(64) PRIMARY KEY,
    nonce VARCHAR(64) NOT NULL,
    user_id BIGINT,
    resource_id BIGINT NOT NULL,
    game_version_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'STARTED',
    started_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS user_resource_progress (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    progress_percent INT NOT NULL DEFAULT 0,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    rewarded BOOLEAN NOT NULL DEFAULT FALSE,
    last_score INT,
    current_seconds INT NOT NULL DEFAULT 0,
    duration_seconds INT NOT NULL DEFAULT 0,
    completed_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, resource_id)
);

ALTER TABLE user_resource_progress ADD COLUMN IF NOT EXISTS current_seconds INT NOT NULL DEFAULT 0;
ALTER TABLE user_resource_progress ADD COLUMN IF NOT EXISTS duration_seconds INT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS user_daily_learning (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    learning_date DATE NOT NULL,
    study_seconds INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, learning_date)
);

CREATE TABLE IF NOT EXISTS experience_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_id BIGINT NOT NULL,
    amount INT NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_conversation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL DEFAULT 1,
    user_id BIGINT,
    role VARCHAR(20) NOT NULL,
    content CLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE ai_message ADD COLUMN IF NOT EXISTS user_id BIGINT;

CREATE TABLE IF NOT EXISTS ai_call_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS file_resource (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_name VARCHAR(255) NOT NULL,
    stored_name VARCHAR(255) NOT NULL,
    relative_path VARCHAR(500) NOT NULL,
    file_type VARCHAR(50) NOT NULL,
    extension VARCHAR(20),
    size_bytes BIGINT NOT NULL,
    mime_type VARCHAR(100),
    created_by BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS content_migration_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    migration_key VARCHAR(200) NOT NULL UNIQUE,
    content_type VARCHAR(30) NOT NULL,
    target_id BIGINT,
    source_path VARCHAR(500),
    source_hash VARCHAR(128),
    details_json CLOB,
    applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS discussion_topic (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    content CLOB NOT NULL,
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    reply_count INT NOT NULL DEFAULT 0,
    last_reply_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS discussion_reply (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    topic_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    content CLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
