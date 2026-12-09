# コントリビューションについて

CatRecorder は、THINKLET でエッジ推論をしながら録画する方法を示すためのサンプルです。Issue や Pull Request を歓迎しますが、サンプルという性格上、対応は時間のあるときに行います。あらかじめご了承ください。

## Issue

- 不具合の報告には、端末（THINKLET か、それ以外の機種と Android の版）、再現の手順、`adb logcat -s CameraViewModel CatAnalyzer` のログを添えてください
- 脆弱性は Issue に書かず、[SECURITY.md](SECURITY.md) の方法で報告してください

## Pull Request

1. 大きな変更は、先に Issue で相談してください
2. 開発の準備（モデルの書き出しを含む）は [README](README.md) の「ビルドと実行」を参照してください
3. 送る前に、次が成功することを確かめてください（CI でも同じものを実行します）

   ```bash
   ./gradlew ktlintCheck lint build assembleDebugAndroidTest
   ```

4. カメラ・エンコーダー・推論に関わる変更は、できれば実機で Instrumented テストも走らせてください（README の「Instrumented テスト」を参照）

### 開発の方針

- アーキテクチャは MVVM です。録画の判断は `domain/`（Android に依存しない）、カメラ・エンコーダー・保存は `data/`、推論は `analysis/`、画面は `ui/` に置きます
- テスト駆動開発（TDD）で進めます。振る舞いを変えるときは、先に失敗するテストを書いてください
- 外部ライブラリを追加・更新するときは、なるべく新しい版を使います
- **YOLO26 のモデル（AGPL-3.0）や、そこから書き出したファイルはコミットしないでください**

## ライセンス

このリポジトリへのコントリビューションは、[MIT License](LICENSE) で提供されるものとします。第三者のコードや素材を含める場合は、MIT License と両立するライセンスであることを確かめ、出典を明記してください。
