-- 旧项目数据迁移模板
-- 使用方式：
-- 1. 先执行 schema.sql 创建新版库 python_ai_platform_new。
-- 2. 将旧项目数据库导入到同一个 MySQL 实例，例如库名 python_ai_platform_old。
-- 3. 按旧库真实表名和字段名修改本文件中 old_* 表名和字段。
-- 4. 确认映射后再执行，建议先在测试库执行。

USE python_ai_platform_new;

-- 用户：只保留学生和管理员；旧密码若不是 Spring Security 格式，建议迁移后统一重置。
INSERT INTO sys_user(id, nickname, phone, qq, school, college, password_hash, role, level, experience, level_name, last_login_at, created_at, updated_at)
SELECT
    u.id,
    COALESCE(u.nickname, u.username, CONCAT('用户', u.id)),
    COALESCE(u.phone, u.account),
    u.qq,
    u.school,
    u.college,
    CASE
        WHEN u.password_hash LIKE '{%' THEN u.password_hash
        ELSE CONCAT('{noop}', COALESCE(u.password, '123456'))
    END,
    CASE WHEN u.role IN ('ADMIN', 'admin', '管理员') THEN 'ADMIN' ELSE 'STUDENT' END,
    COALESCE(u.level, 1),
    COALESCE(u.experience, 0),
    COALESCE(u.level_name, '初学者'),
    u.last_login_at,
    COALESCE(u.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_user u
WHERE u.role IN ('STUDENT', 'ADMIN', 'student', 'admin', '学生', '管理员')
ON DUPLICATE KEY UPDATE
    nickname = VALUES(nickname),
    school = VALUES(school),
    college = VALUES(college),
    role = VALUES(role),
    level = VALUES(level),
    experience = VALUES(experience),
    level_name = VALUES(level_name);

-- 技术分类
INSERT INTO tech_category(id, name, parent_id, level_required, sort_order, created_at, updated_at)
SELECT
    c.id,
    c.name,
    c.parent_id,
    COALESCE(c.level_required, 1),
    COALESCE(c.sort_order, 0),
    COALESCE(c.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_category c
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    parent_id = VALUES(parent_id),
    level_required = VALUES(level_required),
    sort_order = VALUES(sort_order);

-- 课程
INSERT INTO course(id, category_id, category_name, title, description, difficulty, progress, total_experience, sort_order, created_at, updated_at)
SELECT
    c.id,
    c.category_id,
    tc.name,
    c.title,
    c.description,
    COALESCE(c.difficulty, 1),
    0,
    COALESCE(c.total_experience, 0),
    COALESCE(c.sort_order, 0),
    COALESCE(c.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_course c
JOIN tech_category tc ON tc.id = c.category_id
ON DUPLICATE KEY UPDATE
    category_id = VALUES(category_id),
    category_name = VALUES(category_name),
    title = VALUES(title),
    description = VALUES(description),
    difficulty = VALUES(difficulty),
    total_experience = VALUES(total_experience),
    sort_order = VALUES(sort_order);

-- 章节
INSERT INTO course_chapter(id, course_id, title, description, progress, sort_order, created_at, updated_at)
SELECT
    ch.id,
    ch.course_id,
    ch.title,
    ch.description,
    0,
    COALESCE(ch.sort_order, 0),
    COALESCE(ch.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_chapter ch
ON DUPLICATE KEY UPDATE
    course_id = VALUES(course_id),
    title = VALUES(title),
    description = VALUES(description),
    sort_order = VALUES(sort_order);

-- 资源：统一映射成 VIDEO / QUESTION / LAB / GAME / CODE。
INSERT INTO learning_resource(id, chapter_id, type, title, file_name, file_resource_id, difficulty, experience, completed, rewarded, sort_order, created_at, updated_at)
SELECT
    r.id,
    r.chapter_id,
    CASE
        WHEN UPPER(r.type) IN ('VIDEO', '视频') THEN 'VIDEO'
        WHEN UPPER(r.type) IN ('QUESTION', 'QUIZ', '题目', '题库') THEN 'QUESTION'
        WHEN UPPER(r.type) IN ('LAB', 'NOTEBOOK', '实验') THEN 'LAB'
        WHEN UPPER(r.type) IN ('GAME', '游戏') THEN 'GAME'
        ELSE 'CODE'
    END,
    r.title,
    COALESCE(r.file_name, r.url, ''),
    r.file_resource_id,
    COALESCE(r.difficulty, 1),
    COALESCE(r.experience, 0),
    0,
    0,
    COALESCE(r.sort_order, 0),
    COALESCE(r.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_resource r
ON DUPLICATE KEY UPDATE
    chapter_id = VALUES(chapter_id),
    type = VALUES(type),
    title = VALUES(title),
    file_name = VALUES(file_name),
    file_resource_id = VALUES(file_resource_id),
    difficulty = VALUES(difficulty),
    experience = VALUES(experience),
    sort_order = VALUES(sort_order);

-- 题库明细：如果旧项目题目表和资源表分离，将旧题目表映射到新版 question_detail。
INSERT INTO question_detail(resource_id, question_stem, option_a, option_b, option_c, option_d, correct_answer, explanation, created_at, updated_at)
SELECT
    q.resource_id,
    q.question_stem,
    q.option_a,
    q.option_b,
    q.option_c,
    q.option_d,
    UPPER(COALESCE(q.correct_answer, 'B')),
    q.explanation,
    COALESCE(q.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_question q
JOIN learning_resource r ON r.id = q.resource_id AND r.type = 'QUESTION'
ON DUPLICATE KEY UPDATE
    question_stem = VALUES(question_stem),
    option_a = VALUES(option_a),
    option_b = VALUES(option_b),
    option_c = VALUES(option_c),
    option_d = VALUES(option_d),
    correct_answer = VALUES(correct_answer),
    explanation = VALUES(explanation);

-- 答题记录：用于学生正确率、今日答题数和后台趋势统计。
INSERT INTO question_attempt(user_id, resource_id, submitted_answer, correct_answer, correct, score, created_at)
SELECT
    a.user_id,
    a.resource_id,
    UPPER(COALESCE(a.submitted_answer, '')),
    UPPER(COALESCE(a.correct_answer, q.correct_answer, 'B')),
    COALESCE(a.correct, UPPER(a.submitted_answer) = UPPER(COALESCE(a.correct_answer, q.correct_answer, 'B'))),
    CASE WHEN COALESCE(a.correct, UPPER(a.submitted_answer) = UPPER(COALESCE(a.correct_answer, q.correct_answer, 'B'))) THEN 100 ELSE 0 END,
    COALESCE(a.created_at, NOW())
FROM python_ai_platform_old.old_question_attempt a
LEFT JOIN python_ai_platform_old.old_question q ON q.resource_id = a.resource_id;

-- JupyterLab 实验会话：如果旧项目已有实验容器/工作区记录，可迁移到新版会话表。
INSERT INTO jupyter_lab_session(user_id, resource_id, workspace, workspace_path, launch_url, status, launched_at, completed_at, updated_at)
SELECT
    s.user_id,
    s.resource_id,
    COALESCE(s.workspace, CONCAT('jupyterhub-user-', s.user_id)),
    COALESCE(s.workspace_path, CONCAT('/home/jovyan/work/course/', r.file_name)),
    COALESCE(s.launch_url, CONCAT('/hub/user-redirect/lab/tree/course/', r.file_name)),
    COALESCE(s.status, 'RUNNING'),
    COALESCE(s.launched_at, NOW()),
    s.completed_at,
    NOW()
FROM python_ai_platform_old.old_jupyter_session s
JOIN learning_resource r ON r.id = s.resource_id AND r.type = 'LAB'
ON DUPLICATE KEY UPDATE
    workspace = VALUES(workspace),
    workspace_path = VALUES(workspace_path),
    launch_url = VALUES(launch_url),
    status = VALUES(status),
    completed_at = VALUES(completed_at),
    updated_at = NOW();

-- 学习进度：新版按用户和资源独立记录，避免旧版全局 completed/rewarded 污染不同学生。
INSERT INTO user_resource_progress(user_id, resource_id, progress_percent, completed, rewarded, last_score, completed_at, created_at, updated_at)
SELECT
    p.user_id,
    p.resource_id,
    COALESCE(p.progress_percent, CASE WHEN p.completed = 1 THEN 100 ELSE 0 END),
    COALESCE(p.completed, 0),
    COALESCE(p.rewarded, p.completed, 0),
    p.last_score,
    p.completed_at,
    COALESCE(p.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_user_resource_progress p
ON DUPLICATE KEY UPDATE
    progress_percent = VALUES(progress_percent),
    completed = VALUES(completed),
    rewarded = VALUES(rewarded),
    last_score = VALUES(last_score),
    completed_at = VALUES(completed_at);

-- Game attempts: map old game score records to the new per-user attempt table.
-- If the old project did not store score/duration, keep score=100 and duration_seconds=0 for completed rows.
INSERT INTO game_attempt(user_id, resource_id, score, duration_seconds, completed, created_at)
SELECT
    g.user_id,
    g.resource_id,
    COALESCE(g.score, 100),
    COALESCE(g.duration_seconds, 0),
    COALESCE(g.completed, 1),
    COALESCE(g.created_at, NOW())
FROM python_ai_platform_old.old_game_attempt g
JOIN learning_resource r ON r.id = g.resource_id AND r.type = 'GAME';

-- Discussions: map old course forum topics and replies if the old project has them.
INSERT INTO discussion_topic(id, course_id, user_id, title, content, pinned, reply_count, last_reply_at, created_at, updated_at)
SELECT
    t.id,
    t.course_id,
    t.user_id,
    t.title,
    t.content,
    COALESCE(t.pinned, 0),
    COALESCE(t.reply_count, 0),
    t.last_reply_at,
    COALESCE(t.created_at, NOW()),
    NOW()
FROM python_ai_platform_old.old_discussion_topic t
JOIN course c ON c.id = t.course_id
JOIN sys_user u ON u.id = t.user_id
ON DUPLICATE KEY UPDATE
    course_id = VALUES(course_id),
    user_id = VALUES(user_id),
    title = VALUES(title),
    content = VALUES(content),
    pinned = VALUES(pinned),
    reply_count = VALUES(reply_count),
    last_reply_at = VALUES(last_reply_at),
    updated_at = NOW();

INSERT INTO discussion_reply(id, topic_id, user_id, content, created_at)
SELECT
    r.id,
    r.topic_id,
    r.user_id,
    r.content,
    COALESCE(r.created_at, NOW())
FROM python_ai_platform_old.old_discussion_reply r
JOIN discussion_topic t ON t.id = r.topic_id
JOIN sys_user u ON u.id = r.user_id
ON DUPLICATE KEY UPDATE
    content = VALUES(content);
