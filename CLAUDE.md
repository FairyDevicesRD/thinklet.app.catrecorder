# CatRecorder（サンプル）

カメラに猫が映ったら自動で録画する Android アプリのサンプル。概要と構成は `README.md` を参照。

## 開発ルール

*   アーキテクチャは MVVM。録画の判断は `domain/`（Android に依存しない）、カメラ・エンコーダー・保存は `data/`、推論は `analysis/`、画面は `ui/` に置く
*   和田卓人さん（t_wada）のテスト駆動開発（TDD）に従う。リファクタリングは Martin Fowler の方法に従う
*   外部ライブラリを追加・更新するときは、最新の版を調べ、なるべく新しいものを使う（YOLO26 の書き出しに使う ultralytics は、出力の形式が変わるため `scripts/export_model.py` で固定している）
*   YOLO26 のモデル（AGPL-3.0）はリポジトリに入れない
*   コードを修正したら、次が成功することを確かめてから次に進む

    ```bash
    ./gradlew ktlintCheck lint build assembleDebugAndroidTest
    ```

*   `./gradlew connectedDebugAndroidTest` は端末のアプリを消すので、実機では `adb install -r` と `am instrument` を使う（README を参照）
