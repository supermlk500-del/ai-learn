import json
import os
import re
from pathlib import Path

import cv2
import numpy as np
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware


DATA_ROOT = Path(os.getenv("FACE_DATA_DIR", "/data")).resolve()
MAX_IMAGE_BYTES = int(os.getenv("FACE_MAX_IMAGE_BYTES", str(10 * 1024 * 1024)))
IDENTIFIER_PATTERN = re.compile(r"^[A-Za-z0-9_-]{8,80}$")
LABEL_PATTERN = re.compile(r"^[^\\/:*?\"<>|]{1,50}$")

app = FastAPI(title="领域大模型人脸识别实验服务", version="1.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["null"],
    allow_credentials=False,
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["*"],
)
detector = cv2.CascadeClassifier(
    str(Path(cv2.data.haarcascades) / "haarcascade_frontalface_default.xml")
)


def safe_experiment(experiment_id: str) -> Path:
    if not IDENTIFIER_PATTERN.fullmatch(experiment_id or ""):
        raise HTTPException(status_code=400, detail="实验标识不合法")
    path = (DATA_ROOT / "experiments" / experiment_id).resolve()
    if DATA_ROOT not in path.parents:
        raise HTTPException(status_code=400, detail="实验路径不合法")
    path.mkdir(parents=True, exist_ok=True)
    return path


def safe_label(label: str) -> str:
    value = (label or "").strip()
    if not LABEL_PATTERN.fullmatch(value):
        raise HTTPException(status_code=400, detail="人物名称长度应为 1 到 50，且不能包含路径字符")
    return value


async def decode_upload(file: UploadFile) -> np.ndarray:
    content = await file.read(MAX_IMAGE_BYTES + 1)
    if not content or len(content) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=400, detail="图片为空或超过大小限制")
    image = cv2.imdecode(np.frombuffer(content, dtype=np.uint8), cv2.IMREAD_COLOR)
    if image is None:
        raise HTTPException(status_code=400, detail=f"无法读取图片：{file.filename or '未命名文件'}")
    return image


def normalized_face(image: np.ndarray) -> np.ndarray:
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    faces = detector.detectMultiScale(gray, scaleFactor=1.1, minNeighbors=4, minSize=(48, 48))
    if len(faces):
        x, y, width, height = max(faces, key=lambda item: item[2] * item[3])
        gray = gray[y : y + height, x : x + width]
    else:
        height, width = gray.shape[:2]
        side = min(height, width)
        x = max(0, (width - side) // 2)
        y = max(0, (height - side) // 2)
        gray = gray[y : y + side, x : x + side]
    return cv2.equalizeHist(cv2.resize(gray, (160, 160)))


@app.get("/health")
def health() -> dict:
    return {"status": "UP", "engine": "OpenCV LBPH"}


@app.post("/api/datasets")
async def add_dataset(
    experiment_id: str = Form(...),
    label: str = Form(...),
    files: list[UploadFile] = File(...),
) -> dict:
    root = safe_experiment(experiment_id)
    name = safe_label(label)
    if not files or len(files) > 30:
        raise HTTPException(status_code=400, detail="每次请上传 1 到 30 张训练图片")
    label_dir = root / "dataset" / name
    label_dir.mkdir(parents=True, exist_ok=True)
    accepted = 0
    for file in files:
        image = await decode_upload(file)
        face = normalized_face(image)
        target = label_dir / f"sample-{len(list(label_dir.glob('*.png'))) + 1:04d}.png"
        if not cv2.imwrite(str(target), face):
            raise HTTPException(status_code=500, detail="训练样本保存失败")
        accepted += 1
    return {"experiment_id": experiment_id, "label": name, "accepted": accepted}


@app.post("/api/train")
def train(experiment_id: str = Form(...)) -> dict:
    root = safe_experiment(experiment_id)
    dataset = root / "dataset"
    label_dirs = sorted(path for path in dataset.glob("*") if path.is_dir()) if dataset.exists() else []
    if len(label_dirs) < 2:
        raise HTTPException(status_code=400, detail="至少需要两个不同人物的训练样本")

    images: list[np.ndarray] = []
    targets: list[int] = []
    labels: dict[int, str] = {}
    for label_id, directory in enumerate(label_dirs):
        labels[label_id] = directory.name
        for image_path in directory.glob("*.png"):
            image = cv2.imread(str(image_path), cv2.IMREAD_GRAYSCALE)
            if image is not None:
                images.append(image)
                targets.append(label_id)
    if len(images) < 4:
        raise HTTPException(status_code=400, detail="有效训练样本不足，建议每个人至少上传 3 张图片")

    recognizer = cv2.face.LBPHFaceRecognizer_create(radius=1, neighbors=8, grid_x=8, grid_y=8)
    recognizer.train(images, np.asarray(targets, dtype=np.int32))
    recognizer.write(str(root / "model.yml"))
    (root / "labels.json").write_text(json.dumps(labels, ensure_ascii=False), encoding="utf-8")
    return {"experiment_id": experiment_id, "sample_count": len(images), "label_count": len(labels)}


@app.post("/api/recognize")
async def recognize(experiment_id: str = Form(...), file: UploadFile = File(...)) -> dict:
    root = safe_experiment(experiment_id)
    model_path = root / "model.yml"
    labels_path = root / "labels.json"
    if not model_path.exists() or not labels_path.exists():
        raise HTTPException(status_code=400, detail="请先完成本次实验模型训练")

    image = await decode_upload(file)
    face = normalized_face(image)
    recognizer = cv2.face.LBPHFaceRecognizer_create()
    recognizer.read(str(model_path))
    label_id, distance = recognizer.predict(face)
    labels = json.loads(labels_path.read_text(encoding="utf-8"))
    label = labels.get(str(label_id))
    confidence = max(0.0, min(1.0, 1.0 - float(distance) / 150.0))
    if label is None or confidence < 0.35:
        raise HTTPException(status_code=422, detail="暂时无法可靠识别，请增加同一人物的清晰训练样本")
    return {
        "experiment_id": experiment_id,
        "label": label,
        "confidence": round(confidence, 4),
        "distance": round(float(distance), 2),
    }
