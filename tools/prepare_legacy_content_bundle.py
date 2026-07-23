"""Build the deployable legacy-course bundle from the original project tree.

The source tree remains untouched.  The generated bundle contains one copy of
each real learning asset, a deterministic manifest, and server-compatible
versions of the two TensorFlow notebooks that no longer run on modern Keras as
originally written.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
from pathlib import Path
from typing import Any


PROJECT = Path(__file__).resolve().parents[1]
DEFAULT_SOURCE = PROJECT.parent / "ai"
DEFAULT_OUTPUT = PROJECT / "legacy-content"
DEFAULT_JUPYTER_COURSE = PROJECT / "jupyterhub" / "course"

QUESTION_GROUPS = {
    "linear-basic": {
        "setCode": "ML-LR-BASIC",
        "resourceKey": "resource.ml.lr.questions.basic",
        "chapterKey": "chapter.ml.lr.01",
        "title": "线性回归基础练习",
        "knowledge": "线性回归基础",
        "sortOrder": 2,
    },
    "linear-loss": {
        "setCode": "ML-LR-LOSS",
        "resourceKey": "resource.ml.lr.questions.loss",
        "chapterKey": "chapter.ml.lr.02",
        "title": "损失函数与优化练习",
        "knowledge": "损失函数与优化",
        "sortOrder": 1,
    },
    "linear-evaluation": {
        "setCode": "ML-LR-EVAL",
        "resourceKey": "resource.ml.lr.questions.evaluation",
        "chapterKey": "chapter.ml.lr.03",
        "title": "模型评价与诊断练习",
        "knowledge": "模型评价与诊断",
        "sortOrder": 1,
    },
    "linear-issues": {
        "setCode": "ML-LR-ISSUES",
        "resourceKey": "resource.ml.lr.questions.issues",
        "chapterKey": "chapter.ml.lr.04",
        "title": "常见问题与正则化练习",
        "knowledge": "常见问题与正则化",
        "sortOrder": 1,
    },
    "linear-application": {
        "setCode": "ML-LR-APP",
        "resourceKey": "resource.ml.lr.questions.application",
        "chapterKey": "chapter.ml.lr.05",
        "title": "线性回归工程应用练习",
        "knowledge": "线性回归工程应用",
        "sortOrder": 1,
    },
}

DIFFICULTY = {"easy": 1, "medium": 3, "hard": 5}
COURSE_ACCESS_LEVEL = 1

CNN_CODE = '''# 旧版 CNNImage 实验的服务器兼容版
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
'''

RNN_CODE = '''# 旧版 ShakespereRNN001 实验的现代 TensorFlow/Keras 兼容版
from pathlib import Path
import numpy as np
import tensorflow as tf

FALLBACK_TEXT = ("First Citizen: Before we proceed any further, hear me speak.\\n"
                 "All: Speak, speak.\\n"
                 "First Citizen: You are all resolved rather to die than to famish?\\n") * 300

data_path = Path.home() / ".keras" / "datasets" / "shakespeare.txt"
if data_path.is_file():
    text = Path(data_path).read_text(encoding="utf-8")
    print("已加载服务器缓存的 TensorFlow 教学版莎士比亚语料。")
else:
    text = FALLBACK_TEXT
    print("服务器未预置莎士比亚语料，已切换到内置离线教学语料。")

vocabulary = sorted(set(text))
char_to_id = {char: index for index, char in enumerate(vocabulary)}
id_to_char = np.array(vocabulary)
text_ids = np.array([char_to_id[char] for char in text], dtype=np.int32)

sequence_length = 80
dataset = tf.data.Dataset.from_tensor_slices(text_ids)
dataset = dataset.batch(sequence_length + 1, drop_remainder=True)
dataset = dataset.map(lambda chunk: (chunk[:-1], chunk[1:]), num_parallel_calls=tf.data.AUTOTUNE)
dataset = dataset.shuffle(10000, seed=42).batch(32, drop_remainder=True).prefetch(tf.data.AUTOTUNE)

model = tf.keras.Sequential([
    tf.keras.layers.Input(shape=(None,), dtype=tf.int32),
    tf.keras.layers.Embedding(len(vocabulary), 64),
    tf.keras.layers.GRU(128, return_sequences=True),
    tf.keras.layers.Dense(len(vocabulary)),
])
model.compile(
    optimizer="adam",
    loss=tf.keras.losses.SparseCategoricalCrossentropy(from_logits=True),
)
model.summary()
model.fit(dataset.take(120), epochs=2, verbose=1)

def generate_text(start_string: str, length: int = 300) -> str:
    generated = list(start_string)
    input_ids = [char_to_id.get(char, 0) for char in start_string]
    for _ in range(length):
        logits = model(tf.expand_dims(input_ids, 0), training=False)[0, -1]
        next_id = int(tf.random.categorical(tf.expand_dims(logits, 0), 1)[0, 0])
        generated.append(str(id_to_char[next_id]))
        input_ids = (input_ids + [next_id])[-sequence_length:]
    return "".join(generated)

print(generate_text("First Citizen: "))
'''


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def directory_hash(root: Path) -> str:
    digest = hashlib.sha256()
    files = (item for item in root.rglob("*") if item.is_file())
    for path in sorted(files, key=lambda item: item.relative_to(root).as_posix()):
        relative = path.relative_to(root).as_posix().encode("utf-8")
        digest.update(relative)
        digest.update(b"\0")
        digest.update(bytes.fromhex(sha256(path)))
    return digest.hexdigest()


def write_notebook(source: Path, target: Path, title: str, replacement_code: str | None = None) -> None:
    notebook = json.loads(source.read_text(encoding="utf-8"))
    for cell in notebook.get("cells", []):
        if cell.get("cell_type") == "code":
            cell["execution_count"] = None
            cell["outputs"] = []
        else:
            cell.pop("execution_count", None)
            cell.pop("outputs", None)
    if replacement_code is not None:
        notebook["cells"] = [
            {
                "id": "legacy-migration-intro",
                "cell_type": "markdown",
                "metadata": {},
                "source": [f"# {title}\n", "\n", "本 Notebook 由旧版实验迁移，并完成服务器与现代依赖兼容处理。\n"],
            },
            {
                "id": "legacy-migration-code",
                "cell_type": "code",
                "execution_count": None,
                "metadata": {},
                "outputs": [],
                "source": replacement_code.splitlines(keepends=True),
            },
        ]
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes((json.dumps(notebook, ensure_ascii=False, indent=1) + "\n").encode("utf-8"))


def copy_file(source: Path, target: Path) -> None:
    if not source.is_file():
        raise FileNotFoundError(f"缺少旧版文件：{source}")
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, target)


def write_python_source(source: Path, target: Path, replacement: str | None) -> None:
    text = replacement if replacement is not None else source.read_text(encoding="utf-8-sig")
    normalized = "\n".join(line.rstrip() for line in text.splitlines()) + "\n"
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open("w", encoding="utf-8", newline="\n") as output:
        output.write(normalized)


def parse_questions(source: Path) -> list[dict[str, Any]]:
    import re

    content = source.read_text(encoding="utf-8")
    insert = next((line for line in content.splitlines() if line.startswith("INSERT INTO `questions` VALUES")), None)
    if insert is None:
        raise RuntimeError("旧版题库 SQL 中未找到 questions INSERT")
    pattern = re.compile(r"\((\d+),'(.*?)','(.*?)','([A-D])','([^']+)','([^']+)'", re.DOTALL)
    questions: list[dict[str, Any]] = []
    for match in pattern.finditer(insert):
        identifier, stem, options_raw, answer, category, difficulty = match.groups()
        if category not in QUESTION_GROUPS:
            raise RuntimeError(f"未知题目分类：{category}")
        options = json.loads(options_raw.replace(r'\"', '"'))
        if len(options) != 4:
            raise RuntimeError(f"题目 {identifier} 不是四选一题")
        option_rows = [
            {"key": chr(ord("A") + index), "label": label}
            for index, label in enumerate(options)
        ]
        correct_label = option_rows[ord(answer) - ord("A")]["label"]
        group = QUESTION_GROUPS[category]
        questions.append(
            {
                "key": f"question.ml.lr.{int(identifier):03d}",
                "questionCode": f"ML-LR-{int(identifier):03d}",
                "sourceId": int(identifier),
                "sourceCategory": category,
                "courseKey": "course.ml.lr",
                "chapterKey": group["chapterKey"],
                "questionType": "SINGLE",
                "stem": stem,
                "options": option_rows,
                "correctAnswer": answer,
                "explanation": f"正确答案为 {answer}：{correct_label}。本题考查“{group['knowledge']}”相关知识。",
                "difficulty": DIFFICULTY[difficulty],
                "experience": 5,
                "knowledgePoints": f"{group['knowledge']}|{category}",
                "status": "PUBLISHED",
            }
        )
    if [item["sourceId"] for item in questions] != list(range(1, 51)):
        raise RuntimeError(f"旧版题库应包含连续的 1-50 题，实际解析 {len(questions)} 题")
    return questions


def resources() -> dict[str, list[dict[str, Any]]]:
    # Resource difficulty is the account level required to open it. Question
    # difficulty remains independently preserved on each question-bank item.
    chapter_resources = {
        "chapter.ml.lr.01": [
            {"key": "resource.ml.lr.video", "type": "VIDEO", "title": "线性回归课程视频", "fileName": "线性回归.mp4", "assetKey": "asset.video.linear-regression", "difficulty": 1, "experience": 20, "sortOrder": 1, "aliases": {"titles": ["线性回归"]}},
            {"key": "resource.ml.lr.questions.basic", "type": "QUESTION", "title": "线性回归基础练习", "difficulty": 1, "experience": 0, "sortOrder": 2},
        ],
        "chapter.ml.lr.02": [
            {"key": "resource.ml.lr.questions.loss", "type": "QUESTION", "title": "损失函数与优化练习", "difficulty": 1, "experience": 0, "sortOrder": 1},
            {"key": "resource.ml.lr.game", "type": "GAME", "title": "线性回归可视化挑战", "difficulty": 2, "experience": 25, "sortOrder": 2, "gameCode": "linear-regression"},
        ],
        "chapter.ml.lr.03": [
            {"key": "resource.ml.lr.questions.evaluation", "type": "QUESTION", "title": "模型评价与诊断练习", "difficulty": 1, "experience": 0, "sortOrder": 1},
        ],
        "chapter.ml.lr.04": [
            {"key": "resource.ml.lr.questions.issues", "type": "QUESTION", "title": "常见问题与正则化练习", "difficulty": 1, "experience": 0, "sortOrder": 1},
        ],
        "chapter.ml.lr.05": [
            {"key": "resource.ml.lr.questions.application", "type": "QUESTION", "title": "线性回归工程应用练习", "difficulty": 1, "experience": 0, "sortOrder": 1},
            {"key": "resource.ml.lr.lab", "type": "LAB", "title": "鸢尾花一元线性回归实验", "fileName": "linear_regression_tutorial.ipynb", "assetKey": "asset.lab.linear-regression", "difficulty": 1, "experience": 30, "sortOrder": 2},
            {"key": "resource.ml.lr.code", "type": "CODE", "title": "一元线性回归配套代码", "fileName": "linear_regression_tutorial.py", "assetKey": "asset.code.linear-regression", "difficulty": 1, "experience": 10, "sortOrder": 3},
        ],
        "chapter.dl.cnn.01": [
            {"key": "resource.dl.cnn.lab", "type": "LAB", "title": "CIFAR-10 卷积神经网络实验", "fileName": "CNNImage.ipynb", "assetKey": "asset.lab.cnn", "difficulty": 2, "experience": 30, "sortOrder": 1},
            {"key": "resource.dl.cnn.code", "type": "CODE", "title": "CNN 图像分类配套代码", "fileName": "CNNImage.py", "assetKey": "asset.code.cnn", "difficulty": 2, "experience": 10, "sortOrder": 2},
            {"key": "resource.dl.cnn.game", "type": "GAME", "title": "卷积神经网络特征提取", "difficulty": 2, "experience": 30, "sortOrder": 3, "gameCode": "cnn-visualization"},
        ],
        "chapter.dl.cnn.02": [
            {"key": "resource.dl.lenet.game", "type": "GAME", "title": "LeNet 手写数字识别", "difficulty": 2, "experience": 25, "sortOrder": 1, "gameCode": "lenet"},
        ],
        "chapter.dl.cnn.03": [
            {"key": "resource.dl.face.game", "type": "GAME", "title": "人脸识别训练实验", "difficulty": 2, "experience": 35, "sortOrder": 1, "gameCode": "face-recognition"},
        ],
        "chapter.nn.01": [
            {"key": "resource.nn.terms.game", "type": "GAME", "title": "神经网络术语挑战", "difficulty": 1, "experience": 20, "sortOrder": 1, "gameCode": "neural-terms"},
        ],
        "chapter.nn.02": [
            {"key": "resource.nn.mlp.lab", "type": "LAB", "title": "MLP 手写数字分类实验", "fileName": "MLPNumber.ipynb", "assetKey": "asset.lab.mlp", "difficulty": 2, "experience": 30, "sortOrder": 1},
            {"key": "resource.nn.mlp.code", "type": "CODE", "title": "MLP 手写数字配套代码", "fileName": "MLPNumber.py", "assetKey": "asset.code.mlp", "difficulty": 2, "experience": 10, "sortOrder": 2},
            {"key": "resource.nn.builder.game", "type": "GAME", "title": "可视化构建神经网络", "difficulty": 2, "experience": 25, "sortOrder": 3, "gameCode": "network-builder"},
        ],
        "chapter.nn.03": [
            {"key": "resource.nn.backprop.game", "type": "GAME", "title": "前向传播与反向传播体验", "difficulty": 2, "experience": 25, "sortOrder": 1, "gameCode": "backpropagation"},
        ],
        "chapter.nlp.01": [
            {"key": "resource.nlp.rnn.lab", "type": "LAB", "title": "RNN 字符级文本生成实验", "fileName": "ShakespereRNN001.ipynb", "assetKey": "asset.lab.rnn", "difficulty": 2, "experience": 30, "sortOrder": 1},
            {"key": "resource.nlp.rnn.code", "type": "CODE", "title": "RNN 文本生成配套代码", "fileName": "ShakespereRNN001.py", "assetKey": "asset.code.rnn", "difficulty": 2, "experience": 10, "sortOrder": 2},
        ],
        "chapter.nlp.02": [
            {"key": "resource.nlp.embedding.game", "type": "GAME", "title": "Embedding 高维向量探索", "difficulty": 2, "experience": 25, "sortOrder": 1, "gameCode": "embedding-explorer"},
        ],
    }
    for items in chapter_resources.values():
        for resource in items:
            resource["difficulty"] = COURSE_ACCESS_LEVEL
    return chapter_resources


def course_manifest() -> list[dict[str, Any]]:
    by_chapter = resources()

    def chapter(key: str, code: str, title: str, description: str, order: int, aliases: dict[str, Any] | None = None) -> dict[str, Any]:
        item: dict[str, Any] = {
            "key": key,
            "chapterCode": code,
            "title": title,
            "description": description,
            "sortOrder": order,
            "resources": by_chapter[key],
        }
        if aliases:
            item["aliases"] = aliases
        return item

    courses = [
        {
            "key": "course.ml.lr",
            "courseCode": "ML-LR",
            "categoryKey": "category.ml",
            "title": "线性回归与回归预测",
            "description": "从线性关系、损失函数和模型评价出发，通过视频、50 道题、Notebook、代码与互动游戏完成回归预测学习闭环。",
            "difficulty": 1,
            "totalExperience": 335,
            "sortOrder": 1,
            "aliases": {"codes": ["01"], "titles": ["回归预测", "线性回归"]},
            "preserveAdoptedTitle": True,
            "chapters": [
                chapter("chapter.ml.lr.01", "ML-LR-01", "第 1 章：线性回归基础", "理解线性回归目标、数学表达式、截距、斜率与残差。", 1, {"codes": ["01"], "titles": ["视频学习"]}),
                chapter("chapter.ml.lr.02", "ML-LR-02", "第 2 章：损失函数与优化", "掌握最小二乘、均方误差、梯度下降与学习率。", 2),
                chapter("chapter.ml.lr.03", "ML-LR-03", "第 3 章：模型评价与诊断", "使用 R²、残差、交叉验证和信息准则评价模型。", 3),
                chapter("chapter.ml.lr.04", "ML-LR-04", "第 4 章：常见问题与正则化", "识别多重共线性、异方差、异常值与过拟合，并理解 Ridge 和 Lasso。", 4),
                chapter("chapter.ml.lr.05", "ML-LR-05", "第 5 章：工程应用与实验", "通过特征工程、数据划分和鸢尾花 Notebook 完成实际回归建模。", 5),
            ],
        },
        {
            "key": "course.dl.cnn",
            "courseCode": "DL-CNN",
            "categoryKey": "category.dl",
            "title": "卷积神经网络与图像识别",
            "description": "通过 CIFAR-10 实验、卷积特征可视化、LeNet 手写数字识别与人脸识别理解 CNN 的完整处理流程。",
            "difficulty": 2,
            "totalExperience": 130,
            "sortOrder": 2,
            "chapters": [
                chapter("chapter.dl.cnn.01", "DL-CNN-01", "第 1 章：卷积与图像特征", "运行 CNN 图像分类实验并观察卷积、池化和特征提取过程。", 1),
                chapter("chapter.dl.cnn.02", "DL-CNN-02", "第 2 章：LeNet 手写数字识别", "通过经典 LeNet 结构完成手写数字预测。", 2),
                chapter("chapter.dl.cnn.03", "DL-CNN-03", "第 3 章：人脸识别实践", "准备样本、训练识别器并完成一次识别验证。", 3),
            ],
        },
        {
            "key": "course.nn.basic",
            "courseCode": "NN-BASIC",
            "categoryKey": "category.nn",
            "title": "神经网络基础与多层感知机",
            "description": "从神经网络术语、网络结构到前向与反向传播，配合 MLP 手写数字实验建立完整认知。",
            "difficulty": 2,
            "totalExperience": 110,
            "sortOrder": 3,
            "chapters": [
                chapter("chapter.nn.01", "NN-BASIC-01", "第 1 章：神经网络核心术语", "认识神经元、权重、偏置、激活函数、损失函数和优化器。", 1),
                chapter("chapter.nn.02", "NN-BASIC-02", "第 2 章：网络结构与 MLP", "搭建多层感知机并完成手写数字分类。", 2),
                chapter("chapter.nn.03", "NN-BASIC-03", "第 3 章：前向与反向传播", "观察信息前向流动和梯度反向更新的过程。", 3),
            ],
        },
        {
            "key": "course.nlp.rnn-embedding",
            "courseCode": "NLP-RNN-EMBED",
            "categoryKey": "category.nlp",
            "title": "循环神经网络与词向量",
            "description": "通过字符级 RNN 文本生成和 Embedding 高维向量可视化，理解序列建模与语义空间。",
            "difficulty": 3,
            "totalExperience": 65,
            "sortOrder": 4,
            "chapters": [
                chapter("chapter.nlp.01", "NLP-RNN-01", "第 1 章：RNN 字符级文本生成", "将字符映射为序列，训练循环神经网络并生成文本。", 1),
                chapter("chapter.nlp.02", "NLP-EMBED-02", "第 2 章：Embedding 语义空间", "在高维向量投影中观察距离、聚类和语义关系。", 2),
            ],
        },
    ]
    for course in courses:
        course["difficulty"] = COURSE_ACCESS_LEVEL
    return courses


def build_bundle(source_root: Path, output_root: Path, jupyter_course: Path) -> dict[str, Any]:
    source_root = source_root.resolve()
    output_root = output_root.resolve()
    jupyter_course = jupyter_course.resolve()
    output_root.mkdir(parents=True, exist_ok=True)
    jupyter_course.mkdir(parents=True, exist_ok=True)

    asset_specs = [
        ("asset.video.linear-regression", "机器学习/线性回归.mp4", "files/videos/线性回归.mp4", "线性回归.mp4", "VIDEO", "video/mp4", None),
        ("asset.lab.linear-regression", "scr/linear_regression/linear_regression_tutorial.ipynb", "files/labs/linear_regression_tutorial.ipynb", "linear_regression_tutorial.ipynb", "LAB", "application/x-ipynb+json", None),
        ("asset.code.linear-regression", "scr/linear_regression/linear_regression_tutorial.py", "files/code/linear_regression_tutorial.py", "linear_regression_tutorial.py", "CODE", "text/x-python", None),
        ("asset.lab.cnn", "scr/cnn/CNNImage.ipynb", "files/labs/CNNImage.ipynb", "CNNImage.ipynb", "LAB", "application/x-ipynb+json", CNN_CODE),
        ("asset.code.cnn", "scr/cnn/CNNImage.py", "files/code/CNNImage.py", "CNNImage.py", "CODE", "text/x-python", CNN_CODE),
        ("asset.lab.mlp", "scr/mlp/MLPNumber.ipynb", "files/labs/MLPNumber.ipynb", "MLPNumber.ipynb", "LAB", "application/x-ipynb+json", None),
        ("asset.code.mlp", "scr/mlp/MLPNumber.py", "files/code/MLPNumber.py", "MLPNumber.py", "CODE", "text/x-python", None),
        ("asset.lab.rnn", "scr/rnn/ShakespereRNN001.ipynb", "files/labs/ShakespereRNN001.ipynb", "ShakespereRNN001.ipynb", "LAB", "application/x-ipynb+json", RNN_CODE),
        ("asset.code.rnn", "scr/rnn/ShakespereRNN001.py", "files/code/ShakespereRNN001.py", "ShakespereRNN001.py", "CODE", "text/x-python", RNN_CODE),
    ]

    assets: list[dict[str, Any]] = []
    for key, source_rel, target_rel, original_name, file_type, mime_type, replacement in asset_specs:
        source = source_root / Path(source_rel)
        target = output_root / Path(target_rel)
        if not source.is_file():
            raise FileNotFoundError(f"缺少旧版资源：{source}")
        source_hash = sha256(source)
        if target.suffix == ".ipynb":
            write_notebook(source, target, original_name.removesuffix(".ipynb"), replacement)
        elif file_type == "CODE":
            write_python_source(source, target, replacement)
        else:
            copy_file(source, target)
        if file_type == "LAB":
            copy_file(target, jupyter_course / original_name)
        assets.append(
            {
                "key": key,
                "path": Path(target_rel).as_posix(),
                "originalName": original_name,
                "fileType": file_type,
                "mimeType": mime_type,
                "sizeBytes": target.stat().st_size,
                "sha256": sha256(target),
                "sourcePath": source_rel,
                "sourceSha256": source_hash,
                "compatibilityAdjusted": replacement is not None,
                "normalized": sha256(target) != source_hash,
            }
        )

    duplicate_video = source_root / "机器学习" / "afebd7bde1427acde9c30032c2112747.mp4"
    canonical_video = source_root / "机器学习" / "线性回归.mp4"
    if sha256(duplicate_video) != sha256(canonical_video):
        raise RuntimeError("旧版两个线性回归视频不再相同，不能自动去重")

    questions = parse_questions(source_root / "机器学习" / "答题" / "quiz_game_export.sql")
    question_sets = []
    for category, group in QUESTION_GROUPS.items():
        question_sets.append(
            {
                "key": f"question-set.{group['setCode'].lower()}",
                "setCode": group["setCode"],
                "resourceKey": group["resourceKey"],
                "courseKey": "course.ml.lr",
                "chapterKey": group["chapterKey"],
                "title": group["title"],
                "mode": "ORDERED",
                "drawCount": 0,
                "passScore": 60,
                "status": "PUBLISHED",
                "sortOrder": group["sortOrder"],
                "questionKeys": [item["key"] for item in questions if item["sourceCategory"] == category],
            }
        )

    game_source_checks = {
        "linear-regression": ("机器学习/线性回归", ["chart.umd.js", "chartjs-plugin-zoom.min.js", "script.js", "style.css"]),
        "neural-terms": ("神经网络v2/游戏1", ["script.js", "styles.css"]),
        "network-builder": ("神经网络v2/游戏2", ["d3.min.js", "script.js", "styles.css"]),
        "backpropagation": ("神经网络v2/游戏3", ["script.js", "styles.css", "assets/cat.jpg", "assets/elephant.jpg", "assets/rabbit.jpg"]),
        "lenet": ("卷积神经网络/lenet", ["tensorspace.js", "lenetModel/mnist.json", "lenetModel/mnist.weights.bin", "lenet/digit_web/model.json", "lenet/digit_web/group1-shard1of1.bin"]),
        "cnn-visualization": ("卷积神经网络/game3/game3", ["main.js", "style.css", "cat.png", "cat_ear.png", "cat_eye.png", "cat_mouth.png", "cat_whiskers.png"]),
        "embedding-explorer": ("embedding/embedding", ["favicon.png", "oss_data/oss_demo_projector_config.json", "oss_data/word2vec_full_200d_tensors.bytes"]),
    }
    for code, (old_root_rel, unchanged_files) in game_source_checks.items():
        old_root = source_root / Path(old_root_rel)
        new_root = PROJECT / "game-content" / code / "1.0.0"
        for relative in unchanged_files:
            old_file = old_root / Path(relative)
            new_file = new_root / Path(relative)
            if not old_file.is_file() or not new_file.is_file() or sha256(old_file) != sha256(new_file):
                raise RuntimeError(f"小游戏核心资源与旧版不一致：{code}/{relative}")

    games: list[dict[str, Any]] = []
    resource_by_game = {
        resource["gameCode"]: resource["key"]
        for rows in resources().values()
        for resource in rows
        if resource.get("gameCode")
    }
    for code, resource_key in sorted(resource_by_game.items()):
        package_root = PROJECT / "game-content" / code / "1.0.0"
        game_manifest_path = package_root / "game-manifest.json"
        game_manifest = json.loads(game_manifest_path.read_text(encoding="utf-8"))
        entry = package_root / game_manifest["entry"]
        if game_manifest.get("gameCode") != code or game_manifest.get("version") != "1.0.0" or not entry.is_file():
            raise RuntimeError(f"小游戏清单或入口无效：{code}")
        games.append(
            {
                "key": f"game.{code}",
                "resourceKey": resource_key,
                "gameCode": code,
                "version": "1.0.0",
                "packagePath": f"{code}/1.0.0",
                "packageHash": directory_hash(package_root),
            }
        )
    if len(games) != 8:
        raise RuntimeError(f"应迁移 8 个小游戏，实际清单为 {len(games)} 个")

    manifest = {
        "schemaVersion": 1,
        "bundleVersion": "2026.07.15",
        "sourceProject": source_root.name,
        "summary": {
            "categoryCount": 4,
            "courseCount": 4,
            "chapterCount": 13,
            "assetCount": len(assets),
            "videoCount": 1,
            "questionCount": len(questions),
            "questionSetCount": len(question_sets),
            "labCount": 4,
            "codeCount": 4,
            "gameCount": len(games),
        },
        "categories": [
            {"key": "category.ml", "name": "机器学习", "levelRequired": COURSE_ACCESS_LEVEL, "sortOrder": 1},
            {"key": "category.dl", "name": "深度学习", "levelRequired": COURSE_ACCESS_LEVEL, "sortOrder": 2},
            {"key": "category.nn", "name": "神经网络", "levelRequired": COURSE_ACCESS_LEVEL, "sortOrder": 3},
            {"key": "category.nlp", "name": "自然语言处理", "levelRequired": COURSE_ACCESS_LEVEL, "sortOrder": 4},
        ],
        "courses": course_manifest(),
        "assets": assets,
        "questionSets": question_sets,
        "questions": questions,
        "games": games,
        "excluded": [
            {"path": "机器学习/afebd7bde1427acde9c30032c2112747.mp4", "reason": "与线性回归.mp4 的 SHA-256 完全相同，按内容去重"},
            {"path": "scr/linear_regression/linear_regression_tutorial2.ipynb", "reason": "内容实际为 Hello World、两数求和和飞机游戏，不属于线性回归课程"},
            {"path": "scr/linear_regression/linear_regression_tutorial2.py", "reason": "与同名 Notebook 一样属于误放的混合演示代码"},
            {"path": "小游戏目录中的 start_server.py、ZIP、README、CNAME、编辑器文档", "reason": "仅用于旧版本地开发或发布，不是浏览器运行资源"},
        ],
    }
    manifest_path = output_root / "manifest.json"
    manifest_path.write_bytes((json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8"))
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser(description="准备旧版课程迁移内容包")
    parser.add_argument("--source-root", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--output-root", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--jupyter-course", type=Path, default=DEFAULT_JUPYTER_COURSE)
    args = parser.parse_args()
    manifest = build_bundle(args.source_root, args.output_root, args.jupyter_course)
    print(json.dumps({"output": str(args.output_root.resolve()), **manifest["summary"]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
