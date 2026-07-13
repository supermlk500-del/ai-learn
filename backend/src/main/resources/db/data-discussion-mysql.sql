USE python_ai_platform_new;

INSERT INTO discussion_topic(id, course_id, user_id, title, content, pinned, reply_count, last_reply_at)
VALUES
(1, 1, 1, '线性回归实验里学习率怎么选？', '我在 Notebook 中把学习率调到 1.0 后损失函数震荡得很厉害，大家通常会怎么观察学习率是否合适？', 1, 1, NOW()),
(2, 4, 1, 'NumPy 数组和普通列表的区别', '做 Python 数据分析基础课程时，感觉 NumPy 数组和 list 都能存数字，什么时候必须用 NumPy？', 0, 0, NULL)
ON DUPLICATE KEY UPDATE
    title = VALUES(title),
    content = VALUES(content),
    pinned = VALUES(pinned),
    reply_count = VALUES(reply_count),
    last_reply_at = VALUES(last_reply_at);

INSERT INTO discussion_reply(id, topic_id, user_id, content)
VALUES
(1, 1, 99, '可以先从 0.01 或 0.001 开始，观察损失曲线是否稳定下降；如果震荡或变大，通常说明学习率过高。')
ON DUPLICATE KEY UPDATE content = VALUES(content);
