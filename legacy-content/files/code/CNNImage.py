# 旧版 CNNImage 实验的服务器兼容版
from pathlib import Path
import numpy as np
import matplotlib.pyplot as plt
import tensorflow as tf
from tensorflow.keras import datasets, layers, models
from sklearn.datasets import load_digits
from sklearn.model_selection import train_test_split

print("TensorFlow:", tf.__version__)
cifar_cache = Path.home() / ".keras" / "datasets" / "cifar-10-batches-py-target" / "data_batch_1"
if cifar_cache.is_file():
    (train_images, train_labels), (test_images, test_labels) = datasets.cifar10.load_data()
    # 课程服务器采用教学子集，避免一次实验长时间占用 CPU 和内存。
    train_images, train_labels = train_images[:10000] / 255.0, train_labels[:10000].reshape(-1)
    test_images, test_labels = test_images[:2000] / 255.0, test_labels[:2000].reshape(-1)
    class_names = ["airplane", "automobile", "bird", "cat", "deer", "dog", "frog", "horse", "ship", "truck"]
    print("已使用服务器缓存的 CIFAR-10 教学子集。")
else:
    digits = load_digits()
    images = (digits.images / 16.0).astype("float32")[..., np.newaxis]
    train_images, test_images, train_labels, test_labels = train_test_split(
        images,
        digits.target,
        test_size=0.2,
        random_state=42,
        stratify=digits.target,
    )
    class_names = [str(index) for index in range(10)]
    print("服务器未预置 CIFAR-10，已使用 scikit-learn 内置手写数字数据完成离线 CNN 实验。")

model = models.Sequential([
    layers.Input(shape=train_images.shape[1:]),
    layers.Conv2D(32, (3, 3), padding="same", activation="relu"),
    layers.MaxPooling2D((2, 2)),
    layers.Conv2D(64, (3, 3), padding="same", activation="relu"),
    layers.MaxPooling2D((2, 2)),
    layers.Conv2D(64, (3, 3), padding="same", activation="relu"),
    layers.GlobalAveragePooling2D(),
    layers.Dense(64, activation="relu"),
    layers.Dense(10),
])
model.compile(
    optimizer="adam",
    loss=tf.keras.losses.SparseCategoricalCrossentropy(from_logits=True),
    metrics=["accuracy"],
)
model.summary()
model.fit(
    train_images,
    train_labels,
    epochs=2,
    batch_size=64,
    validation_data=(test_images, test_labels),
    verbose=1,
)

test_loss, test_accuracy = model.evaluate(test_images, test_labels, verbose=0)
print(f"测试损失: {test_loss:.4f}")
print(f"测试准确率: {test_accuracy:.2%}")

rng = np.random.default_rng(42)
sample_index = int(rng.integers(0, len(test_images)))
prediction = model.predict(test_images[sample_index:sample_index + 1], verbose=0)[0]
predicted_class = int(np.argmax(prediction))
actual_class = int(test_labels[sample_index])

plt.figure(figsize=(4, 4))
sample_image = test_images[sample_index]
plt.imshow(sample_image.squeeze(), cmap="gray" if sample_image.shape[-1] == 1 else None)
plt.title(f"Predicted: {class_names[predicted_class]} / Actual: {class_names[actual_class]}")
plt.axis("off")
plt.show()
