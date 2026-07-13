INSERT INTO sys_user(
    id, nickname, phone, qq, school, college, password_hash, role,
    level, experience, level_name, last_login_at, created_at, updated_at
)
SELECT 1, '李同学', '13800000000', '123456', 'AI 实验中学', '人工智能社团',
       '{noop}123456', 'STUDENT', 1, 0, '初学者', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 1);

INSERT INTO sys_user(
    id, nickname, phone, qq, school, college, password_hash, role,
    level, experience, level_name, last_login_at, created_at, updated_at
)
SELECT 99, '管理员', 'admin', 'adminqq', '平台运营', '后台管理',
       '{noop}admin', 'ADMIN', 5, 0, '管理员', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE id = 99);

MERGE INTO level_config KEY(level) VALUES
(1, 1, '初学者', 0, 'blue', '刚开始学习 Python 与 AI 基础概念。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 2, '入门实践者', 300, 'cyan', '能够完成基础题目和简单代码实践。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 3, '进阶学习者', 700, 'green', '能够跟随课程完成机器学习实验和小游戏挑战。', 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 4, '熟练学习者', 1000, 'orange', '能够独立完成较复杂的 Notebook 实验。', 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(5, 5, '模型工程师', 1500, 'purple', '能够综合使用视频、题目、实验、游戏和代码完成项目训练。', 5, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO experience_reward_rule KEY(resource_type) VALUES
(1, 'VIDEO', 20, TRUE, TRUE, '视频观看到 100% 后发放，重复观看不重复奖励。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 'QUESTION', 10, TRUE, TRUE, '题目答对后发放，答错不扣经验。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 'LAB', 35, TRUE, TRUE, 'Notebook 实验完成后发放，按学生独立会话记录。', 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 'GAME', 25, TRUE, TRUE, '课程配套小游戏完成后发放，同时记录得分和用时。', 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(5, 'CODE', 15, TRUE, TRUE, '代码资源学习完成后发放，鼓励复现实验代码。', 5, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO system_setting KEY(setting_key) VALUES
(1, 'AI', 'ai.provider', 'AI 服务提供商', 'KIMI/Moonshot', 'TEXT', TRUE, 'AI 助手调用的服务商展示配置，真实密钥仍建议通过环境变量维护。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 'AI', 'ai.model', 'AI 模型名称', 'moonshot-v1-8k', 'TEXT', TRUE, '当前默认 AI 对话模型。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 'AI', 'ai.fallback_enabled', '本地兜底回复', 'true', 'BOOLEAN', TRUE, '未配置 API Key 或调用失败时使用本地教学兜底回复。', 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 'JUPYTER', 'jupyter.base_url', 'JupyterHub 地址', 'http://localhost:8000/hub', 'URL', TRUE, '学生进入 Notebook 实验时跳转的 JupyterHub 服务地址。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(5, 'JUPYTER', 'jupyter.workspace_template', '学生工作区模板', 'jupyterhub-user-{userId}', 'TEXT', TRUE, '为不同学生创建独立实验工作区的命名模板。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(6, 'UPLOAD', 'upload.local_dir', '本地文件目录', 'uploads-new', 'TEXT', TRUE, '上传文件保存到后端本地目录。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(7, 'UPLOAD', 'upload.max_file_size_mb', '最大上传大小 MB', '500', 'NUMBER', TRUE, '视频、Notebook、代码等资源上传大小限制。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(8, 'EMAIL', 'email.provider', '验证码邮箱服务', 'QQ_MAIL', 'TEXT', TRUE, '注册和重置密码仍沿用 QQ 邮箱验证码。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(9, 'EMAIL', 'email.code_expire_minutes', '验证码有效期分钟', '10', 'NUMBER', TRUE, '邮箱验证码过期时间。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(10, 'SECURITY', 'jwt.access_token_seconds', 'AccessToken 有效期秒', '7200', 'NUMBER', TRUE, 'JWT accessToken 默认有效期。', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(11, 'SECURITY', 'jwt.refresh_token_seconds', 'RefreshToken 有效期秒', '604800', 'NUMBER', TRUE, 'JWT refreshToken 默认有效期。', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(12, 'EMAIL', 'email.smtp_enabled', '启用 QQ SMTP 发送', 'false', 'BOOLEAN', TRUE, '启用前需要通过环境变量配置 QQ_MAIL_USERNAME 和 QQ_MAIL_AUTH_CODE。', 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(13, 'EMAIL', 'email.debug_code_enabled', '响应中返回调试验证码', 'true', 'BOOLEAN', TRUE, '仅限本地开发；正式环境必须关闭。', 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
