USE python_ai_platform_new;

INSERT INTO sys_user(id, nickname, phone, qq, school, college, password_hash, role, level, experience, level_name, last_login_at)
VALUES
(1, '李同学', '13800000000', '123456', 'AI 实验中学', '人工智能社团', '{noop}123456', 'STUDENT', 3, 860, '进阶学习者', NOW()),
(99, '管理员', 'admin', 'adminqq', '平台运营', '后台管理', '{noop}admin', 'ADMIN', 5, 0, '管理员', NOW())
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname), role = VALUES(role);

INSERT INTO tech_category(id, name, parent_id, level_required, sort_order)
VALUES
(1, 'Python 基础', NULL, 1, 1),
(2, '机器学习', NULL, 2, 2),
(3, '深度学习', NULL, 3, 3),
(4, '神经网络', NULL, 3, 4)
ON DUPLICATE KEY UPDATE name = VALUES(name), level_required = VALUES(level_required), sort_order = VALUES(sort_order);

INSERT INTO course(id, category_id, category_name, title, description, difficulty, progress, total_experience, sort_order)
VALUES
(1, 2, '机器学习', '线性回归入门', '围绕一个课程主线组织视频讲解、题目练习、Notebook 实验、小游戏和配套代码，帮助初学者理解线性回归训练流程。', 2, 0, 180, 1),
(2, 3, '深度学习', '卷积神经网络图像识别', '通过 CNNImage Notebook、图像分类小游戏、题目练习和视频资源掌握 CNN 基础。', 4, 0, 220, 2),
(3, 4, '神经网络', '神经网络基础', '从感知机、多层网络到激活函数，建立深度学习前置知识。', 3, 0, 160, 3),
(4, 1, 'Python 基础', 'Python 数据分析基础', '使用 NumPy、Pandas 和可视化库处理 AI 实验数据。', 1, 0, 120, 4)
ON DUPLICATE KEY UPDATE title = VALUES(title), description = VALUES(description), difficulty = VALUES(difficulty), total_experience = VALUES(total_experience);

UPDATE course SET course_code = 'ML-LR' WHERE id = 1;
UPDATE course SET course_code = 'DL-CNN' WHERE id = 2;
UPDATE course SET course_code = 'NN-BASIC' WHERE id = 3;
UPDATE course SET course_code = 'PY-DATA' WHERE id = 4;

INSERT INTO course_chapter(id, course_id, title, description, progress, sort_order)
VALUES
(101, 1, '第 1 章：认识线性回归', '从房价预测出发理解特征、参数和预测函数。', 0, 1),
(102, 1, '第 2 章：损失函数与梯度下降', '理解损失函数如何衡量误差，以及梯度下降如何优化参数。', 0, 2),
(201, 2, '第 1 章：CNN 基础', '卷积核、池化和特征图。', 0, 1),
(301, 3, '第 1 章：感知机与激活函数', '理解神经元如何组合成网络。', 0, 1),
(401, 4, '第 1 章：数组与表格数据', '学习 AI 实验常用数据结构。', 0, 1)
ON DUPLICATE KEY UPDATE title = VALUES(title), description = VALUES(description), sort_order = VALUES(sort_order);

UPDATE course_chapter SET chapter_code = 'ML-LR-01' WHERE id = 101;
UPDATE course_chapter SET chapter_code = 'ML-LR-02' WHERE id = 102;
UPDATE course_chapter SET chapter_code = 'DL-CNN-01' WHERE id = 201;
UPDATE course_chapter SET chapter_code = 'NN-BASIC-01' WHERE id = 301;
UPDATE course_chapter SET chapter_code = 'PY-DATA-01' WHERE id = 401;

INSERT INTO learning_resource(id, chapter_id, type, title, file_name, file_resource_id, difficulty, experience, completed, rewarded, sort_order)
VALUES
(1001, 101, 'VIDEO', '什么是线性回归', 'linear_regression_intro.mp4', NULL, 2, 20, 0, 0, 1),
(1002, 101, 'QUESTION', '线性回归基础单选题', '', NULL, 2, 10, 0, 0, 2),
(1003, 101, 'LAB', 'linear_regression_tutorial.ipynb', 'linear_regression_tutorial.ipynb', NULL, 2, 35, 0, 0, 3),
(1004, 101, 'GAME', '参数调参小游戏', '/games/linear-regression', NULL, 1, 25, 0, 0, 4),
(1005, 101, 'CODE', 'linear_regression_tutorial.py', 'linear_regression_tutorial.py', NULL, 2, 15, 0, 0, 5),
(1006, 102, 'VIDEO', '损失函数讲解', 'loss_function.mp4', NULL, 3, 20, 0, 0, 1),
(1007, 102, 'QUESTION', '损失函数选择题', '', NULL, 3, 10, 0, 0, 2),
(1008, 102, 'LAB', 'gradient_descent.ipynb', 'gradient_descent.ipynb', NULL, 3, 35, 0, 0, 3),
(1009, 102, 'GAME', '梯度下降挑战', '/games/gradient-descent', NULL, 3, 25, 0, 0, 4),
(1010, 102, 'CODE', 'gradient_descent.py', 'gradient_descent.py', NULL, 3, 15, 0, 0, 5),
(2001, 201, 'VIDEO', '卷积与池化', 'cnn_pooling.mp4', NULL, 4, 25, 0, 0, 1),
(2002, 201, 'QUESTION', 'CNN 基础题', '', NULL, 4, 12, 0, 0, 2),
(2003, 201, 'LAB', 'CNNImage.ipynb', 'CNNImage.ipynb', NULL, 4, 45, 0, 0, 3),
(2004, 201, 'GAME', '图像分类挑战', '/games/cnn-image', NULL, 4, 35, 0, 0, 4),
(2005, 201, 'CODE', 'CNNImage.py', 'CNNImage.py', NULL, 4, 18, 0, 0, 5),
(3001, 301, 'VIDEO', '神经元模型', 'neuron.mp4', NULL, 3, 20, 0, 0, 1),
(3002, 301, 'QUESTION', '激活函数基础题', '', NULL, 3, 10, 0, 0, 2),
(3003, 301, 'LAB', 'MLPNumber.ipynb', 'MLPNumber.ipynb', NULL, 3, 35, 0, 0, 3),
(4001, 401, 'VIDEO', 'NumPy 数组', 'numpy.mp4', NULL, 1, 15, 0, 0, 1),
(4002, 401, 'QUESTION', 'Python 数据基础题', '', NULL, 1, 8, 0, 0, 2),
(4003, 401, 'CODE', 'numpy_demo.py', 'numpy_demo.py', NULL, 1, 12, 0, 0, 3)
ON DUPLICATE KEY UPDATE title = VALUES(title), file_name = VALUES(file_name), difficulty = VALUES(difficulty), experience = VALUES(experience), sort_order = VALUES(sort_order);

INSERT INTO level_config(id, level, level_name, min_experience, badge_color, description, sort_order)
VALUES
(1, 1, '初学者', 0, 'blue', '刚开始学习 Python 与 AI 基础概念。', 1),
(2, 2, '入门实践者', 300, 'cyan', '能够完成基础题目和简单代码实践。', 2),
(3, 3, '进阶学习者', 700, 'green', '能够跟随课程完成机器学习实验和小游戏挑战。', 3),
(4, 4, '熟练学习者', 1000, 'orange', '能够独立完成较复杂的 Notebook 实验。', 4),
(5, 5, '模型工程师', 1500, 'purple', '能够综合使用视频、题目、实验、游戏和代码完成项目训练。', 5)
ON DUPLICATE KEY UPDATE
    level_name = VALUES(level_name),
    min_experience = VALUES(min_experience),
    badge_color = VALUES(badge_color),
    description = VALUES(description),
    sort_order = VALUES(sort_order);

INSERT INTO experience_reward_rule(id, resource_type, default_experience, reward_once, enabled, description, sort_order)
VALUES
(1, 'VIDEO', 20, 1, 1, '视频观看到 100% 后发放，重复观看不重复奖励。', 1),
(2, 'QUESTION', 10, 1, 1, '题目答对后发放，答错不扣经验。', 2),
(3, 'LAB', 35, 1, 1, 'Notebook 实验完成后发放，按学生独立会话记录。', 3),
(4, 'GAME', 25, 1, 1, '课程配套小游戏完成后发放，同时记录得分和用时。', 4),
(5, 'CODE', 15, 1, 1, '代码资源学习完成后发放，鼓励复现实验代码。', 5)
ON DUPLICATE KEY UPDATE
    default_experience = VALUES(default_experience),
    reward_once = VALUES(reward_once),
    enabled = VALUES(enabled),
    description = VALUES(description),
    sort_order = VALUES(sort_order);

INSERT INTO system_setting(id, setting_group, setting_key, setting_label, setting_value, value_type, editable, description, sort_order)
VALUES
(1, 'AI', 'ai.provider', 'AI 服务提供商', 'KIMI/Moonshot', 'TEXT', 1, 'AI 助手调用的服务商展示配置，真实密钥仍建议通过环境变量维护。', 1),
(2, 'AI', 'ai.model', 'AI 模型名称', 'moonshot-v1-8k', 'TEXT', 1, '当前默认 AI 对话模型。', 2),
(3, 'AI', 'ai.fallback_enabled', '本地兜底回复', 'true', 'BOOLEAN', 1, '未配置 API Key 或调用失败时使用本地教学兜底回复。', 3),
(4, 'JUPYTER', 'jupyter.base_url', 'JupyterHub 地址', 'http://localhost:8000/hub', 'URL', 1, '学生进入 Notebook 实验时跳转的 JupyterHub 服务地址。', 1),
(5, 'JUPYTER', 'jupyter.workspace_template', '学生工作区模板', 'jupyterhub-user-{userId}', 'TEXT', 1, '为不同学生创建独立实验工作区的命名模板。', 2),
(6, 'UPLOAD', 'upload.local_dir', '本地文件目录', 'uploads-new', 'TEXT', 1, '上传文件保存到后端本地目录。', 1),
(7, 'UPLOAD', 'upload.max_file_size_mb', '最大上传大小 MB', '500', 'NUMBER', 1, '视频、Notebook、代码等资源上传大小限制。', 2),
(8, 'EMAIL', 'email.provider', '验证码邮箱服务', 'QQ_MAIL', 'TEXT', 1, '注册和重置密码仍沿用 QQ 邮箱验证码。', 1),
(9, 'EMAIL', 'email.code_expire_minutes', '验证码有效期分钟', '10', 'NUMBER', 1, '邮箱验证码过期时间。', 2),
(10, 'SECURITY', 'jwt.access_token_seconds', 'AccessToken 有效期秒', '7200', 'NUMBER', 1, 'JWT accessToken 默认有效期。', 1),
(11, 'SECURITY', 'jwt.refresh_token_seconds', 'RefreshToken 有效期秒', '604800', 'NUMBER', 1, 'JWT refreshToken 默认有效期。', 2),
(12, 'EMAIL', 'email.smtp_enabled', '启用 QQ SMTP 发送', 'false', 'BOOLEAN', 1, '启用前需要通过环境变量配置 QQ_MAIL_USERNAME 和 QQ_MAIL_AUTH_CODE。', 3),
(13, 'EMAIL', 'email.debug_code_enabled', '响应中返回调试验证码', 'true', 'BOOLEAN', 1, '仅限本地开发；正式环境必须关闭。', 4)
ON DUPLICATE KEY UPDATE
    setting_group = VALUES(setting_group),
    setting_label = VALUES(setting_label),
    setting_value = VALUES(setting_value),
    value_type = VALUES(value_type),
    editable = VALUES(editable),
    description = VALUES(description),
    sort_order = VALUES(sort_order);

INSERT INTO question_detail(id, resource_id, question_stem, option_a, option_b, option_c, option_d, correct_answer, explanation)
VALUES
(1, 1002, '在线性回归中，损失函数通常用于衡量什么？', '随机删除训练数据', '预测结果与真实结果之间的差距', '将模型转换为图片', '增加模型复杂度', 'B', '损失函数用于衡量模型预测值和真实值之间的差距，训练目标是让损失尽可能小。'),
(2, 1007, '梯度下降在训练线性回归模型时主要用于什么？', '随机打乱所有标签', '逐步调整参数以降低损失函数', '把所有特征都转换为图片', '只增加模型复杂度', 'B', '梯度下降会根据损失函数对参数的梯度，沿着损失下降方向更新参数。'),
(3, 2002, 'CNN 中卷积核的主要作用是什么？', '压缩数据库字段', '提取局部图像特征', '发送网络请求', '直接生成标签名称', 'B', '卷积核在局部感受野上滑动，用于提取边缘、纹理等局部特征。'),
(4, 3002, '激活函数在神经网络中的主要作用是什么？', '只负责保存模型文件', '引入非线性表达能力', '删除输入特征', '固定所有权重不变', 'B', '激活函数让神经网络能够拟合非线性关系，是多层网络表达能力的重要来源。'),
(5, 4002, 'NumPy 数组相比普通 Python 列表更适合数值计算的原因是什么？', '只能存储字符串', '支持高效向量化计算', '不能进行切片', '必须连接数据库', 'B', 'NumPy 数组底层连续存储并支持向量化运算，适合 AI 实验中的矩阵和数值计算。')
ON DUPLICATE KEY UPDATE
    question_stem = VALUES(question_stem),
    option_a = VALUES(option_a),
    option_b = VALUES(option_b),
    option_c = VALUES(option_c),
    option_d = VALUES(option_d),
    correct_answer = VALUES(correct_answer),
    explanation = VALUES(explanation);

-- 所有课程及配套资源从 Lv.1 起开放；题库题目自身的难度标签保持不变。
UPDATE tech_category SET level_required = 1;
UPDATE course SET difficulty = 1;
UPDATE learning_resource SET difficulty = 1;
