import pandas as pd
import matplotlib.pyplot as plt
from sklearn.datasets import load_iris
from sklearn.linear_model import LinearRegression
import platform

if platform.system() == "Windows":
    plt.rcParams["font.sans-serif"] = ["SimHei", "Microsoft YaHei"]
else:
    plt.rcParams["font.sans-serif"] = ["Noto Sans CJK SC", "Noto Sans CJK JP", "DejaVu Sans"]

plt.rcParams["axes.unicode_minus"] = False

print("使用鸢尾花数据集：每种鸢尾花有四个特征（萼片长度、萼片宽度、花瓣长度和花瓣宽度）")

iris = load_iris()
data = pd.DataFrame(iris.data, columns=["sepal-length", "sepal-width", "petal-length", "petal-width"])
data.head()

X = data["petal-length"].values.reshape(-1, 1)
y = data["petal-width"].values.reshape(-1, 1)

print("X shape:", X.shape, "y shape:", y.shape)

model = LinearRegression()
model.fit(X, y)

print("系数 coef_:", model.coef_)
print("截距 intercept_:", model.intercept_)

y_pred = model.predict(X)

plt.figure(figsize=(7, 5))
plt.scatter(X, y, s=50)
plt.plot(X, y_pred, "k-", linewidth=2)

plt.xlabel("花瓣长度")
plt.ylabel("花瓣宽度")
plt.title("一元线性回归：用花瓣长度预测花瓣宽度")

for i, x1 in enumerate(X):
    plt.plot([x1, x1], [y[i], y_pred[i]], color="gray", linestyle="--", linewidth=0.8)

plt.show()

x_new = [[8.0]]
y_new = model.predict(x_new)
print("对长度为 8.0 的花，预测其花瓣宽度：", y_new[0][0])

