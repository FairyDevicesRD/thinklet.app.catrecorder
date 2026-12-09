# /// script
# requires-python = ">=3.10,<3.13"
# dependencies = [
#     # 新しい版は TFLite の書き出しが LiteRT 形式に変わり、出力が NMS 済みの [1, 300, 6] でなくなるため固定する
#     "ultralytics==8.4.14",
#     # 以下は ultralytics 8.4.14 の TFLite の書き出し（onnx2tf 経由）に要るもの。実行中に自動で入れようとさせない
#     "tensorflow>=2.0.0,<=2.19.0",
#     "tf_keras<=2.19.0",
#     "sng4onnx>=1.0.1",
#     "onnx_graphsurgeon>=0.3.26",
#     "ai-edge-litert>=1.2.0,<1.4.0; sys_platform == 'darwin'",
#     "ai-edge-litert>=1.2.0; sys_platform != 'darwin'",
#     "onnx>=1.12.0,<2.0.0",
#     "onnx2tf>=1.26.3,<1.29.0",
#     "onnxslim>=0.1.71",
#     "onnxruntime",
#     "protobuf>=5",
# ]
# ///
"""Ultralytics の YOLO26n（COCO で学習済み）を TFLite（float16）に書き出し、アプリの assets に置く。

使い方（リポジトリの直下で）:

    uv run scripts/export_model.py

YOLO26 のモデルは AGPL-3.0 です。詳しくは README の「モデルとライセンス」を参照してください。
"""

import os
import shutil
import sys
from pathlib import Path

from ultralytics import YOLO

ROOT = Path(__file__).resolve().parent.parent
WORK_DIR = ROOT / "yolo_work"
ASSET = ROOT / "app" / "src" / "main" / "assets" / "yolo26n_float16.tflite"

# アプリ（CatAnalyzer）の前提: 入力は 640×640 の RGB、出力は NMS 済みの [1, 300, 6]
# （xmin, ymin, xmax, ymax, score, classId。座標は 0〜1）
IMAGE_SIZE = 640


def main() -> int:
    WORK_DIR.mkdir(exist_ok=True)
    # 書き出しの途中のファイル（キャリブレーション用のデータなど）も作業ディレクトリに置く
    os.chdir(WORK_DIR)
    # yolo26n.pt は Ultralytics の GitHub Releases から作業ディレクトリに取ってくる
    model = YOLO("yolo26n.pt")
    saved_model_dir = Path(model.export(format="tflite", imgsz=IMAGE_SIZE)).parent
    exported = saved_model_dir / "yolo26n_float16.tflite"
    if not exported.exists():
        print(f"{exported} が見つかりません", file=sys.stderr)
        return 1
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(exported, ASSET)
    print(f"Copied {exported} -> {ASSET.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
