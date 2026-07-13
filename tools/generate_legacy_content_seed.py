"""Generate repeatable H2/MySQL seed SQL from the legacy linear-regression quiz export."""

from __future__ import annotations

import json
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
PROJECT = ROOT / "new-ai"
SOURCE = ROOT / "ai" / "机器学习" / "答题" / "quiz_game_export.sql"
H2_OUTPUT = PROJECT / "backend" / "src" / "main" / "resources" / "db" / "content-seed-h2.sql"
MYSQL_OUTPUT = PROJECT / "backend" / "src" / "main" / "resources" / "db" / "content-seed-mysql.sql"

CATEGORY_MAP = {
    "linear-basic": (1, "ML-LR-BASIC", 101, "线性回归基础练习"),
    "linear-loss": (2, "ML-LR-LOSS", 102, "损失函数与优化练习"),
    "linear-evaluation": (3, "ML-LR-EVAL", 103, "模型评价与诊断练习"),
    "linear-issues": (4, "ML-LR-ISSUES", 104, "常见问题与正则化练习"),
    "linear-application": (5, "ML-LR-APP", 105, "线性回归应用练习"),
}

RESOURCE_BY_SET = {
    "ML-LR-BASIC": 1002,
    "ML-LR-LOSS": 1007,
    "ML-LR-EVAL": 1011,
    "ML-LR-ISSUES": 1012,
    "ML-LR-APP": 1013,
    "DL-CNN-BASIC": 2002,
    "NN-BASIC-ACTIVATION": 3002,
    "PY-DATA-ARRAY": 4002,
}

DIFFICULTY = {"easy": 1, "medium": 3, "hard": 5}


def sql(value: object) -> str:
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def parse_legacy_questions() -> list[dict[str, object]]:
    content = SOURCE.read_text(encoding="utf-8")
    insert = next(line for line in content.splitlines() if line.startswith("INSERT INTO `questions` VALUES"))
    pattern = re.compile(
        r"\((\d+),'(.*?)','(.*?)','([A-D])','([^']+)','([^']+)'",
        re.DOTALL,
    )
    questions: list[dict[str, object]] = []
    for match in pattern.finditer(insert):
        identifier, stem, options_raw, answer, category, difficulty = match.groups()
        options = json.loads(options_raw.replace(r'\"', '"'))
        set_id, set_code, chapter_id, _ = CATEGORY_MAP[category]
        correct_text = options[ord(answer) - ord("A")]
        questions.append(
            {
                "id": int(identifier),
                "code": f"ML-LR-{int(identifier):03d}",
                "set_id": set_id,
                "set_code": set_code,
                "course_id": 1,
                "chapter_id": chapter_id,
                "type": "SINGLE",
                "stem": stem,
                "options": [
                    {"key": chr(ord("A") + index), "label": label}
                    for index, label in enumerate(options)
                ],
                "answer": answer,
                "explanation": (
                    f"正确答案是“{correct_text}”。本题用于检查“{category}”相关概念，"
                    "提交后可继续查看 AI 结合课程内容生成的详细解析。"
                ),
                "difficulty": DIFFICULTY[difficulty],
                "knowledge": category,
                "order": int(identifier),
            }
        )
    if len(questions) != 50:
        raise RuntimeError(f"Expected 50 legacy questions, found {len(questions)}")
    return questions


def extra_questions() -> list[dict[str, object]]:
    return [
        {
            "id": 101,
            "code": "DL-CNN-001",
            "set_id": 6,
            "set_code": "DL-CNN-BASIC",
            "course_id": 2,
            "chapter_id": 201,
            "type": "SINGLE",
            "stem": "CNN 中卷积核的主要作用是什么？",
            "options": [
                {"key": "A", "label": "压缩数据库字段"},
                {"key": "B", "label": "提取局部图像特征"},
                {"key": "C", "label": "发送网络请求"},
                {"key": "D", "label": "直接生成标签名称"},
            ],
            "answer": "B",
            "explanation": "卷积核在局部感受野上滑动，用于提取边缘、纹理等局部特征。",
            "difficulty": 2,
            "knowledge": "卷积核|局部特征",
            "order": 1,
        },
        {
            "id": 102,
            "code": "NN-BASIC-001",
            "set_id": 7,
            "set_code": "NN-BASIC-ACTIVATION",
            "course_id": 3,
            "chapter_id": 301,
            "type": "SINGLE",
            "stem": "激活函数在神经网络中的主要作用是什么？",
            "options": [
                {"key": "A", "label": "只负责保存模型文件"},
                {"key": "B", "label": "引入非线性表达能力"},
                {"key": "C", "label": "删除输入特征"},
                {"key": "D", "label": "固定所有权重不变"},
            ],
            "answer": "B",
            "explanation": "激活函数引入非线性，使多层网络能够拟合复杂关系。",
            "difficulty": 2,
            "knowledge": "激活函数|非线性",
            "order": 1,
        },
        {
            "id": 103,
            "code": "PY-DATA-001",
            "set_id": 8,
            "set_code": "PY-DATA-ARRAY",
            "course_id": 4,
            "chapter_id": 401,
            "type": "SINGLE",
            "stem": "NumPy 数组相比普通 Python 列表更适合数值计算的原因是什么？",
            "options": [
                {"key": "A", "label": "只能存储字符串"},
                {"key": "B", "label": "支持高效向量化计算"},
                {"key": "C", "label": "不能进行切片"},
                {"key": "D", "label": "必须连接数据库"},
            ],
            "answer": "B",
            "explanation": "NumPy 使用紧凑数组存储并提供向量化运算，适合矩阵和批量数值计算。",
            "difficulty": 1,
            "knowledge": "NumPy|向量化",
            "order": 1,
        },
    ]


def structural_rows() -> dict[str, list[tuple]]:
    return {
        "categories": [(5, "自然语言处理", None, 2, 5)],
        "courses": [
            (5, "NLP-EMBED", 5, "自然语言处理", "词向量与 Embedding", "通过高维向量可视化理解词语语义空间。", 3, 0, 80, 5)
        ],
        "chapters": [
            (103, "ML-LR-03", 1, "第 3 章：模型评价与诊断", "使用 R²、残差和交叉验证评价模型。", 0, 3),
            (104, "ML-LR-04", 1, "第 4 章：常见问题与正则化", "识别共线性、异方差、过拟合并使用正则化。", 0, 4),
            (105, "ML-LR-05", 1, "第 5 章：工程应用", "完成特征工程、数据划分和实际回归建模。", 0, 5),
            (501, "NLP-EMBED-01", 5, "第 1 章：认识词向量", "观察词语在高维空间中的距离与聚类。", 0, 1),
        ],
        "resources": [
            (1011, 103, "QUESTION", "模型评价与诊断练习", "", 3, 0, 2),
            (1012, 104, "QUESTION", "常见问题与正则化练习", "", 4, 0, 2),
            (1013, 105, "QUESTION", "线性回归应用练习", "", 3, 0, 2),
            (1004, 101, "GAME", "线性回归可视化挑战", "/games/linear-regression/1.0.0/index.html", 2, 25, 4),
            (2004, 201, "GAME", "LeNet 手写数字识别", "/games/lenet/1.0.0/lenet.html", 3, 25, 4),
            (2006, 201, "GAME", "人脸识别训练实验", "/games/face-recognition/1.0.0/index.html", 4, 35, 5),
            (2007, 201, "GAME", "卷积神经网络特征提取", "/games/cnn-visualization/1.0.0/index.html", 4, 30, 6),
            (3004, 301, "GAME", "神经网络术语挑战", "/games/neural-terms/1.0.0/index.html", 2, 20, 4),
            (3005, 301, "GAME", "可视化构建神经网络", "/games/network-builder/1.0.0/index.html", 3, 25, 5),
            (3006, 301, "GAME", "前向传播与反向传播体验", "/games/backpropagation/1.0.0/index.html", 3, 25, 6),
            (5001, 501, "GAME", "Embedding 高维向量探索", "/games/embedding-explorer/1.0.0/index.html", 3, 25, 1),
        ],
        "sets": [
            (1, "ML-LR-BASIC", 1002, 1, 101, "线性回归基础练习", "ORDERED", 0, 60, 1),
            (2, "ML-LR-LOSS", 1007, 1, 102, "损失函数与优化练习", "ORDERED", 0, 60, 2),
            (3, "ML-LR-EVAL", 1011, 1, 103, "模型评价与诊断练习", "ORDERED", 0, 60, 3),
            (4, "ML-LR-ISSUES", 1012, 1, 104, "常见问题与正则化练习", "ORDERED", 0, 60, 4),
            (5, "ML-LR-APP", 1013, 1, 105, "线性回归应用练习", "ORDERED", 0, 60, 5),
            (6, "DL-CNN-BASIC", 2002, 2, 201, "CNN 基础练习", "ORDERED", 0, 60, 1),
            (7, "NN-BASIC-ACTIVATION", 3002, 3, 301, "神经网络基础练习", "ORDERED", 0, 60, 1),
            (8, "PY-DATA-ARRAY", 4002, 4, 401, "Python 数据基础练习", "ORDERED", 0, 60, 1),
        ],
        "games": [
            (1, 1004, "linear-regression", "线性回归可视化挑战", 1, "1.0.0", "STATIC", "linear-regression/1.0.0", "index.html", "", 60),
            (2, 3004, "neural-terms", "神经网络术语挑战", 2, "1.0.0", "STATIC", "neural-terms/1.0.0", "index.html", "", 100),
            (3, 3005, "network-builder", "可视化构建神经网络", 3, "1.0.0", "STATIC", "network-builder/1.0.0", "index.html", "", 60),
            (4, 3006, "backpropagation", "前向传播与反向传播体验", 4, "1.0.0", "STATIC", "backpropagation/1.0.0", "index.html", "", 100),
            (5, 2004, "lenet", "LeNet 手写数字识别", 5, "1.0.0", "STATIC", "lenet/1.0.0", "lenet.html", "", 60),
            (6, 2006, "face-recognition", "人脸识别训练实验", 6, "1.0.0", "SERVICE", "face-recognition/1.0.0", "index.html", "/game-services/face", 100),
            (7, 2007, "cnn-visualization", "卷积神经网络特征提取", 7, "1.0.0", "STATIC", "cnn-visualization/1.0.0", "index.html", "", 100),
            (8, 5001, "embedding-explorer", "Embedding 高维向量探索", 8, "1.0.0", "STATIC", "embedding-explorer/1.0.0", "index.html", "", 60),
        ],
    }


def h2_insert(table: str, columns: list[str], values: tuple, key_column: str = "id") -> str:
    rendered = ", ".join(sql(value) for value in values)
    key_index = columns.index(key_column)
    return (
        f"INSERT INTO {table}({', '.join(columns)}) SELECT {rendered} "
        f"WHERE NOT EXISTS (SELECT 1 FROM {table} WHERE {key_column} = {sql(values[key_index])});"
    )


def mysql_insert(table: str, columns: list[str], values: tuple, key_column: str = "id") -> str:
    rendered = ", ".join(sql(value) for value in values)
    return f"INSERT IGNORE INTO {table}({', '.join(columns)}) VALUES({rendered});"


def generate(dialect: str) -> str:
    insert = h2_insert if dialect == "h2" else mysql_insert
    rows = structural_rows()
    lines = [
        "-- Generated from the legacy project by tools/generate_legacy_content_seed.py.",
        "-- Initial content uses insert-if-absent semantics and does not overwrite administrator edits.",
        "" if dialect == "h2" else "USE python_ai_platform_new;",
    ]
    for item in rows["categories"]:
        lines.append(insert("tech_category", ["id", "name", "parent_id", "level_required", "sort_order"], item))
    for item in rows["courses"]:
        lines.append(insert("course", ["id", "course_code", "category_id", "category_name", "title", "description", "difficulty", "progress", "total_experience", "sort_order"], item))
    for item in rows["chapters"]:
        lines.append(insert("course_chapter", ["id", "chapter_code", "course_id", "title", "description", "progress", "sort_order"], item))
    for item in rows["resources"]:
        lines.append(insert("learning_resource", ["id", "chapter_id", "type", "title", "file_name", "difficulty", "experience", "sort_order"], item))

    questions = parse_legacy_questions() + extra_questions()
    for item in questions:
        values = (
            item["id"], item["code"], item["course_id"], item["chapter_id"], item["type"], item["stem"],
            json.dumps(item["options"], ensure_ascii=False), item["answer"], item["explanation"], item["difficulty"],
            10, item["knowledge"], "PUBLISHED",
        )
        lines.append(insert("question_bank", [
            "id", "question_code", "course_id", "chapter_id", "question_type", "stem", "options_json",
            "correct_answer", "explanation", "difficulty", "experience", "knowledge_points", "status"
        ], values))

    for item in rows["sets"]:
        lines.append(insert("question_set", [
            "id", "set_code", "resource_id", "course_id", "chapter_id", "title", "mode", "draw_count",
            "pass_score", "status", "sort_order"
        ], (*item[:9], "PUBLISHED", item[9])))

    link_id = 1
    for item in questions:
        values = (link_id, item["set_id"], item["id"], item["order"])
        lines.append(insert("question_set_question", ["id", "question_set_id", "question_id", "sort_order"], values))
        link_id += 1

    for definition_id, resource_id, code, name, version_id, version, runtime, package_path, entry, service_url, pass_score in rows["games"]:
        lines.append(insert("game_definition", [
            "id", "resource_id", "game_code", "name", "status", "active_version_id"
        ], (definition_id, resource_id, code, name, "PUBLISHED", version_id)))
        manifest_path = PROJECT / "game-content" / package_path / "game-manifest.json"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        lines.append(insert("game_version", [
            "id", "game_definition_id", "version", "runtime", "package_path", "entry_path", "service_url",
            "completion_mode", "pass_score", "viewport_width", "viewport_height", "responsive",
            "permissions_json", "manifest_json", "status"
        ], (
            version_id, definition_id, version, runtime, package_path, entry, service_url or None,
            manifest["completion"]["mode"], pass_score, manifest["viewport"]["width"],
            manifest["viewport"]["height"], manifest["viewport"]["responsive"],
            json.dumps(manifest["permissions"], ensure_ascii=False), json.dumps(manifest, ensure_ascii=False), "PUBLISHED"
        )))
    lines.append("")
    return "\n".join(lines)


def main() -> None:
    H2_OUTPUT.write_text(generate("h2"), encoding="utf-8")
    MYSQL_OUTPUT.write_text(generate("mysql"), encoding="utf-8")
    print(f"generated {H2_OUTPUT}")
    print(f"generated {MYSQL_OUTPUT}")


if __name__ == "__main__":
    main()
