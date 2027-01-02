<div align="center">

# PadRemote

[한국어](../README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | 日本語 | [ไทย](README.th.md)

同じ Wi-Fi 上の Android 端末や iPhone を Windows PC の**トラックパッド・メディアリモコン**として使い、テキスト・リンク・クリップボードをやり取りするアプリです。

**[⬇ PadRemote-1.0.0.apk をダウンロード](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC サーバー ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [リリースページ](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## 主な機能

| タブ | できること |
|---|---|
| トラックパッド | 1 本指でカーソル移動・タップで左クリック、2 本指タップで右クリック、ドラッグでスクロール、広げる・つまむで拡大縮小 |
| メディア · 送信 | 再生/一時停止・音量、PC のクリップボード読み書き、リンクを開く、キーボードショートカット・文字入力、画面ロック・電源制御 |
| 接続 · 設定 | PC を最大 12 台まで保存、接続遅延・最近の状態、感度・ジェスチャー調整、Wake-on-LAN |

- iPhone は Safari で QR/URL を開き **共有 → ホーム画面に追加** すると同じウェブアプリ（PWA）として使えます。
- ホーム画面ウィジェット（メディア · 接続状態）と設定 JSON バックアップ（ペアリングトークンは既定で除外）に対応します。

## 動作環境

| 項目 | 内容 |
|---|---|
| PC | Windows · Python 3.9+（追加パッケージ不要） |
| Android | 8.0（API 28）以上 · targetSdk 35 · v1.0.0（versionCode 54） · `dev.warage.padremote` |
| iPhone | iOS Safari（ホーム画面に追加したウェブアプリ） |
| ネットワーク | PC と同じ Wi-Fi · PC サーバーの既定ポート TCP 8765 |

## インストールと使い方

1. **Windows PC** — `PadRemote-pc-server.zip` を展開して `start-windows.bat` を実行します（または PowerShell で `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。コンソールに **Pairing URL** と **QR コード** が表示され、PC のブラウザーに設定ページ（`http://127.0.0.1:8765/setup`）が開きます。Windows ファイアウォールの確認が出たら**プライベートネットワーク**で許可し、コンソールのウィンドウは開いたままにします。
2. **Android** — `PadRemote-1.0.0.apk` をインストール → **接続 · 設定 → PC 接続**：ペアリング URL を丸ごと貼り付けるか、IP・ポート・トークンを入力 → **接続**。
3. **iPhone** — Safari で QR/URL（`http://<PC IP>:8765/?token=...`）を開く → **共有 → ホーム画面に追加**。

## 変更履歴

以前のバージョンは [GitHub Releases](https://github.com/WaraGe/PadRemote/releases) から入手でき、バージョンごとの変更履歴も同じページにあります。

<details>
<summary><b>権限 · セキュリティ · 注意事項</b></summary>

- **信頼できる自宅の Wi-Fi でのみ**使ってください。ペアリング URL と QR コードには PC を操作できるトークンが含まれます。他人に送ったり、ルーターのポート転送でインターネットに公開したりしないでください。
- QR とトークンを表示する `/setup` ページは、その PC からしか開けません。
- PC で開く URL は `http://`・`https://` のみ許可します。再起動・終了は確認ダイアログを経て実行します。
- Android の権限はちょうど 4 つ：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。root・フック・フォアグラウンドサービスはありません。
- 接続できないときは、同じ Wi-Fi かどうか、ファイアウォールがプライベートネットワークで Python と TCP 8765 を許可しているかを確認してください。

</details>

<details>
<summary><b>バックアップ · ウィジェット · よくある質問</b></summary>

- PC プロフィール・ショートカット・トラックパッド設定は JSON でバックアップし、Android とウェブアプリの間で移せます。ペアリングトークンは既定でバックアップから除かれます。
- ホーム画面ウィジェット：**PadRemote メディア**（前へ · 再生/一時停止 · 次へ）、**PadRemote 接続状態**（選んだ 1 台の応答時間）。
- PC サーバーが古いという案内が出たら、[リリースページ](https://github.com/WaraGe/PadRemote/releases/latest) から新しい `PadRemote-pc-server.zip` を入手してサーバーを入れ替えます。
- PC サーバーは Windows PC 用です。Windows 以外では入力制御が 501 を返します。

</details>

<details>
<summary><b>開発 · ビルド</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0、Gradle 不要)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # JVM + Python テスト

# PC サーバー単体実行（開発用）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- PC サーバー: `pc-server/`（Python 3.9+ 標準ライブラリのみ） · iPhone ウェブアプリ（PWA）: `pc-server/web/`
- リリースノート: `docs/releases/` · 詳細履歴: `CHANGELOG.md`

</details>

## ライセンス

GPL-3.0-only · [LICENSE](../LICENSE) · [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
