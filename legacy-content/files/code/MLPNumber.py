#本书配套的培训视频请在B站搜索并关注用户：“入门AI的第一本书”
import numpy as np
from sklearn.datasets import load_digits
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler
from sklearn.neural_network import MLPClassifier
import matplotlib.pyplot as plt

# 加载手写数字数据集
digits = load_digits()

# 数据预处理
X = digits.data
y = digits.target

# 数据归一化
scaler = StandardScaler()
X_scaled = scaler.fit_transform(X)

# 拆分数据集为训练集和测试集
X_train, X_test, y_train, y_test = train_test_split(X_scaled, y, test_size=0.2, random_state=42)

# 构建前馈神经网络模型
mlp = MLPClassifier(hidden_layer_sizes=(100,), max_iter=500, alpha=1e-4,
                    solver='sgd', verbose=10, tol=1e-4, random_state=1,
                    learning_rate_init=.1)

# 训练模型|
mlp.fit(X_train, y_train)

# 评估模型性能
print("Training set score: %f" % mlp.score(X_train, y_train))
print("Test set score: %f" % mlp.score(X_test, y_test))

# 随机选择一个样本进行预测
idx = np.random.randint(0, len(X_test))

# 显示测试集中的随机选择的图像，增强显示效果
sample = X_test[idx].reshape(8, 8)  # 保持8x8的数组形状

# 绘制8*8的模糊图像
plt.figure(figsize=(2, 2))
plt.imshow(sample, cmap='gray')

# 增大图像的显示尺寸以提高清晰度，使用插值方法提升显示质量
plt.figure(figsize=(4, 4))  # 增大图像窗口尺寸
plt.imshow(sample, cmap='gray', interpolation='bicubic')  # 使用 bicubic 插值方法使得放大后的图像更平滑

# 设置更详细的标题和去除坐标轴
plt.title(f"Sample from Test Set\nTrue Label: {y_test[idx]}, Predicted Label: {mlp.predict([X_test[idx]])[0]}", fontsize=10)
plt.axis('off')  # 不显示坐标轴

# 确保图像周围有足够的边距，避免标题和图像重叠
plt.tight_layout()

plt.show()

