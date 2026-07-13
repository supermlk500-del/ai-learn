MERGE INTO discussion_topic KEY(id) VALUES
(1, 1, 1, '线性回归实验里学习率怎么选？', '我在 Notebook 中把学习率调到 1.0 后损失函数震荡得很厉害，大家通常会怎么观察学习率是否合适？', TRUE, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
(2, 4, 1, 'NumPy 数组和普通列表的区别', '做 Python 数据分析基础课程时，感觉 NumPy 数组和 list 都能存数字，什么时候必须用 NumPy？', FALSE, 0, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

MERGE INTO discussion_reply KEY(id) VALUES
(1, 1, 99, '可以先从 0.01 或 0.001 开始，观察损失曲线是否稳定下降；如果震荡或变大，通常说明学习率过高。', CURRENT_TIMESTAMP);
