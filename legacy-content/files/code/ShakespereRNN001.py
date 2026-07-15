# 旧版 ShakespereRNN001 实验的现代 TensorFlow/Keras 兼容版
from pathlib import Path
import numpy as np
import tensorflow as tf

FALLBACK_TEXT = ("First Citizen: Before we proceed any further, hear me speak.\n"
                 "All: Speak, speak.\n"
                 "First Citizen: You are all resolved rather to die than to famish?\n") * 300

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
