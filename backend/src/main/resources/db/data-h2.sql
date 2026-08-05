MERGE INTO sys_user KEY(id) VALUES
(1, '李同学', '13800000000', '123456', 'AI 实验中学', '人工智能社团', '{noop}123456', 'STUDENT', 3, 860, '进阶学习者', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(99, '管理员', 'admin', 'adminqq', '平台运营', '后台管理', '{noop}admin', 'ADMIN', 5, 0, '管理员', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO tech_category KEY(id) VALUES
(1, 'Python 基础', NULL, 1, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, '机器学习', NULL, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, '深度学习', NULL, 3, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, '神经网络', NULL, 3, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO course(id, course_code, category_id, category_name, title, description, difficulty, progress, total_experience, sort_order, created_at, updated_at) KEY(id) VALUES
(1, 'ML-LR', 2, '机器学习', '线性回归入门', '围绕一个课程主线组织视频讲解、题目练习、Notebook 实验、小游戏和配套代码，帮助初学者理解线性回归训练流程。', 2, 0, 180, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 'DL-CNN', 3, '深度学习', '卷积神经网络图像识别', '通过 CNNImage Notebook、图像分类小游戏、题目练习和视频资源掌握 CNN 基础。', 4, 0, 220, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 'NN-BASIC', 4, '神经网络', '神经网络基础', '从感知机、多层网络到激活函数，建立深度学习前置知识。', 3, 0, 160, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 'PY-DATA', 1, 'Python 基础', 'Python 数据分析基础', '使用 NumPy、Pandas 和可视化库处理 AI 实验数据。', 1, 0, 120, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO course_chapter(id, chapter_code, course_id, title, description, progress, sort_order, created_at, updated_at) KEY(id) VALUES
(101, 'ML-LR-01', 1, '第 1 章：认识线性回归', '从房价预测出发理解特征、参数和预测函数。', 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(102, 'ML-LR-02', 1, '第 2 章：损失函数与梯度下降', '理解损失函数如何衡量误差，以及梯度下降如何优化参数。', 0, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(201, 'DL-CNN-01', 2, '第 1 章：CNN 基础', '卷积核、池化和特征图。', 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(301, 'NN-BASIC-01', 3, '第 1 章：感知机与激活函数', '理解神经元如何组合成网络。', 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(401, 'PY-DATA-01', 4, '第 1 章：数组与表格数据', '学习 AI 实验常用数据结构。', 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO learning_resource(
id, chapter_id, type, title, file_name, difficulty, experience, completed, rewarded, sort_order, created_at, updated_at
) KEY(id) VALUES
(1001, 101, 'VIDEO', '什么是线性回归', 'linear_regression_intro.mp4', 2, 20, FALSE, FALSE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1002, 101, 'QUESTION', '线性回归基础单选题', '', 2, 10, FALSE, FALSE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1003, 101, 'LAB', 'linear_regression_tutorial.ipynb', 'linear_regression_tutorial.ipynb', 2, 35, FALSE, FALSE, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1004, 101, 'GAME', '参数调参小游戏', '/games/linear-regression', 1, 25, FALSE, FALSE, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1005, 101, 'CODE', 'linear_regression_tutorial.py', 'linear_regression_tutorial.py', 2, 15, FALSE, FALSE, 5, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1006, 102, 'VIDEO', '损失函数讲解', 'loss_function.mp4', 3, 20, FALSE, FALSE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1007, 102, 'QUESTION', '损失函数选择题', '', 3, 10, FALSE, FALSE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1008, 102, 'LAB', 'gradient_descent.ipynb', 'gradient_descent.ipynb', 3, 35, FALSE, FALSE, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1009, 102, 'GAME', '梯度下降挑战', '/games/gradient-descent', 3, 25, FALSE, FALSE, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(1010, 102, 'CODE', 'gradient_descent.py', 'gradient_descent.py', 3, 15, FALSE, FALSE, 5, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2001, 201, 'VIDEO', '卷积与池化', 'cnn_pooling.mp4', 4, 25, FALSE, FALSE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2002, 201, 'QUESTION', 'CNN 基础题', '', 4, 12, FALSE, FALSE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2003, 201, 'LAB', 'CNNImage.ipynb', 'CNNImage.ipynb', 4, 45, FALSE, FALSE, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2004, 201, 'GAME', '图像分类挑战', '/games/cnn-image', 4, 35, FALSE, FALSE, 4, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2005, 201, 'CODE', 'CNNImage.py', 'CNNImage.py', 4, 18, FALSE, FALSE, 5, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3001, 301, 'VIDEO', '神经元模型', 'neuron.mp4', 3, 20, FALSE, FALSE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3002, 301, 'QUESTION', '激活函数基础题', '', 3, 10, FALSE, FALSE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3003, 301, 'LAB', 'MLPNumber.ipynb', 'MLPNumber.ipynb', 3, 35, FALSE, FALSE, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4001, 401, 'VIDEO', 'NumPy 数组', 'numpy.mp4', 1, 15, FALSE, FALSE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4002, 401, 'QUESTION', 'Python 数据基础题', '', 1, 8, FALSE, FALSE, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4003, 401, 'CODE', 'numpy_demo.py', 'numpy_demo.py', 1, 12, FALSE, FALSE, 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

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

MERGE INTO question_detail KEY(resource_id) VALUES
(1, 1002, '在线性回归中，损失函数通常用于衡量什么？', '随机删除训练数据', '预测结果与真实结果之间的差距', '将模型转换为图片', '增加模型复杂度', 'B', '损失函数用于衡量模型预测值和真实值之间的差距，训练目标是让损失尽可能小。', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 1007, '梯度下降在训练线性回归模型时主要用于什么？', '随机打乱所有标签', '逐步调整参数以降低损失函数', '把所有特征都转换为图片', '只增加模型复杂度', 'B', '梯度下降会根据损失函数对参数的梯度，沿着损失下降方向更新参数。', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(3, 2002, 'CNN 中卷积核的主要作用是什么？', '压缩数据库字段', '提取局部图像特征', '发送网络请求', '直接生成标签名称', 'B', '卷积核在局部感受野上滑动，用于提取边缘、纹理等局部特征。', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(4, 3002, '激活函数在神经网络中的主要作用是什么？', '只负责保存模型文件', '引入非线性表达能力', '删除输入特征', '固定所有权重不变', 'B', '激活函数让神经网络能够拟合非线性关系，是多层网络表达能力的重要来源。', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(5, 4002, 'NumPy 数组相比普通 Python 列表更适合数值计算的原因是什么？', '只能存储字符串', '支持高效向量化计算', '不能进行切片', '必须连接数据库', 'B', 'NumPy 数组底层连续存储并支持向量化运算，适合 AI 实验中的矩阵和数值计算。', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 所有课程及配套资源从 Lv.1 起开放；题库题目自身的难度标签保持不变。
UPDATE tech_category SET level_required = 1;
UPDATE course SET difficulty = 1;
UPDATE learning_resource SET difficulty = 1;
