# CatRecorder

[![CI](https://github.com/FairyDevicesRD/thinklet.app.catrecorder/actions/workflows/ci.yml/badge.svg)](https://github.com/FairyDevicesRD/thinklet.app.catrecorder/actions/workflows/ci.yml)

カメラに猫が映ったら自動で録画する Android アプリのサンプルです。Fairy Devices のウェアラブルカメラ [THINKLET](https://mimi.fairydevices.jp/technology/device/thinklet/) で、エッジ推論をしながら 30fps で録画するための工夫を実装しています。

工夫の内容と計測の結果は、Zenn の記事「[THINKLETでエッジ推論しながら30fpsで録画する：LiteRTのGPU推論を活かす工夫](https://zenn.dev/fairydevices/articles/916cdffe02b80f)」で紹介しています。

## 主な機能

- **猫の検出**：物体検出モデルの YOLO26n（TFLite）を LiteRT の `CompiledModel` で動かします。`Accelerator.GPU` と `Accelerator.CPU` を両方指定し、GPU で動かせない後処理（NMS の INT64 の CAST や GATHER_ND など）だけを CPU に回します
- **GPU の初期化を隠す**：起動直後はすぐ使える CPU で推論し、裏のスレッドで GPU を準備して、できたら次のフレームから `SwitchableEngine` で切り替えます。`GpuOptions` で GPU のコンパイル結果をキャッシュし、2 回目以降の起動を速くします
- **録画**：MediaCodec のエンコーダーの入力 Surface を、CameraX の `Preview` の出力先として直接つなぎます（OpenGL を通さないので、推論と GPU を取り合いません）。映像（H.264、1280×720・30fps）と音声（AAC）を常にエンコードし、猫を検出する前の 5 秒（プリロール）も録画の先頭に含めます
- **自動録画の長さ**：猫が映っている間は録画を延長し、映らなくなって 10 秒経つか、録画開始から 60 秒に達したら終了します（`domain/RecordingPolicy.kt`）。1 フレームだけの誤検出では始めず（2 回続けて検出したら開始、`domain/CatDetectionPolicy.kt`）、録画の直後や手で止めた直後はしばらく自動では始めません
- **効果音**：録画の開始と終了で別の短い効果音を鳴らします。THINKLET は画面を見ずに使うことが多いためです
- **画面表示**：ライブ映像の代わりに、推論に使った画像に検出枠を重ねて表示します（CameraX が同時に出せる映像の本数に収めるため）。録画中は経過時間と停止ボタンを出します
- **端末への保存**：録画は共有ストレージの `Movies/CatRecorder/cat-video-<日時>.mp4` に保存します
- **暗いときは休止**：映像の平均輝度が低い状態が 30 秒続いたら、推論とプリロールのエンコードを止めて電池を節約します（録画中は止めません。`domain/DarknessPolicy.kt`）

## 動作環境

- THINKLET（Android 8.1）で確かめています。minSdk は 27 です
- ビルド：Android Studio（JDK 17）、Gradle 9.9.4、Android Gradle Plugin 9.5.3、Kotlin 2.5.0
- モデルの書き出し：[uv](https://docs.astral.sh/uv/)（Python は uv が用意します）

## モデルとライセンス

物体検出には [Ultralytics YOLO26](https://docs.ultralytics.com/models/yolo26/) の `yolo26n`（COCO の 80 クラスで学習済み）を使います。**YOLO26 のモデルは [AGPL-3.0](https://github.com/ultralytics/ultralytics/blob/main/LICENSE) で提供されているため、このリポジトリには含めていません。** 使う前に、ライセンスの条件（AGPL-3.0、または Ultralytics の [Enterprise License](https://www.ultralytics.com/license)）を確かめてください。モデルを組み込んだアプリを配布する場合も、そのライセンスに従う必要があります。

モデルは、次のスクリプトで Ultralytics の公式の重み（`yolo26n.pt`）を取ってきて、TFLite（float16）に書き出します。

```bash
uv run scripts/export_model.py
```

- 書き出したモデルは `app/src/main/assets/yolo26n_float16.tflite` に置かれます（Git の管理外）。作業ファイルは `yolo_work/` に残ります
- アプリは、入力が 640×640 の RGB、出力が NMS 済みの `[1, 300, 6]`（xmin, ymin, xmax, ymax, score, classId。座標は 0〜1）のモデルを前提にしています。ultralytics の新しい版は書き出しの形式が変わったため、スクリプトでは版を 8.4.14 に固定しています
- モデルが無いままビルドすると、`checkModel` タスクが止めて、このスクリプトを案内します

## ビルドと実行

```bash
# モデルを用意する（初回だけ）
uv run scripts/export_model.py

# フォーマット・Lint・ビルド・テスト（コードを修正したら毎回）
./gradlew ktlintCheck lint build assembleDebugAndroidTest

# 端末へのインストール（権限はまとめて付与されます）
./gradlew installDebug
```

THINKLET には画面が無いので、画面の確認には [scrcpy](https://github.com/Genymobile/scrcpy) などでミラーしてください。録画の開始・終了の判断は `adb logcat -s CameraViewModel` で、推論の時間とバックエンド（CPU / GPU）は `adb logcat -s CatAnalyzer` で確かめられます。

### Instrumented テスト

`./gradlew connectedDebugAndroidTest` は、テストの後にアプリをアンインストールします（THINKLET では `-r` なしのインストールに失敗した上で、元のアプリが消えます）。アプリのデータを残したいときは、APK を上書きしてから `am instrument` で直接走らせてください。

```bash
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r -t -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -t -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w ai.fd.thinklet.app.catrecorder.test/androidx.test.runner.AndroidJUnitRunner
```

## 構成

MVVM に従い、UI・ドメイン・データ・解析のレイヤーに分けています。

```
app/src/main/java/ai/fd/thinklet/app/catrecorder/
├── MainActivity.kt              # 権限の確認とカメラ画面
├── AppPermissions.kt            # 要求する権限（マイクは任意）
├── CatRecorderApplication.kt    # CameraX の設定を渡す（背面カメラだけを使う）
├── analysis/                    # 猫の検出
│   ├── CatAnalyzer.kt           # CameraX の ImageAnalysis。前処理・推論・後処理と、CPU から GPU への切り替え
│   ├── LiteRtEngine.kt          # LiteRT の CompiledModel（GPU＋CPU の指定、GpuOptions のキャッシュ）
│   ├── InferenceEngine.kt       # SwitchableEngine（推論を止めずにエンジンを差し替える）
│   ├── ImagePreprocessor.kt     # 回転とリサイズ、正規化
│   └── LumaMeter.kt             # 映像の平均輝度
├── domain/                      # 録画の判断（Android に依存しない）
│   ├── RecordingPolicy.kt       # プリロール・猶予時間・最大録画時間・クールダウン
│   ├── CatDetectionPolicy.kt    # 猫の判定（スコアの閾値・連続回数）
│   ├── DarknessMonitor.kt       # 暗いときの休止
│   └── ...
├── data/
│   ├── camera/CameraSession.kt  # CameraX のユースケース（エンコーダー用の Preview と ImageAnalysis）
│   ├── camera/BackCameraConfig.kt # 前面カメラを探すリトライ（約 6 秒）を避ける CameraX の設定
│   ├── recording/               # 常時エンコード・プリロール・MP4 への書き出し・MediaStore への保存
│   └── SoundPoolSoundPlayer.kt  # 効果音
└── ui/                          # Jetpack Compose の画面と CameraViewModel
```

## 使っている主なライブラリ

- CameraX 1.7.0（`camera-core` / `camera-camera2` / `camera-lifecycle`）
- LiteRT 2.4.2（`litert` / `litert-gpu`）
- Jetpack Compose（BOM 2026.12.00）、Material 3、Lifecycle 2.11.0
- テスト：JUnit 4、kotlinx-coroutines-test、AndroidX Test、Compose UI Test

## コントリビューション

Issue や Pull Request の送り方は [CONTRIBUTING.md](CONTRIBUTING.md) を、脆弱性の報告は [SECURITY.md](SECURITY.md) を参照してください。

## ライセンス

このリポジトリのコードは [MIT License](LICENSE) です。録画の開始と終了の効果音（`app/src/main/res/raw/` の `cat_record_start.wav` と `cat_record_end.wav`）はこのサンプルのために自作したもので、同じく MIT License です。YOLO26 のモデルは含まれず、上の「モデルとライセンス」のとおり AGPL-3.0 です。
