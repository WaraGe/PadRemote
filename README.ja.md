# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**1 つの Wi‑Fi で PC をトラックパッド・リモコン・クリップボード/リンク送信に使うセット** — Windows PC の常駐サーバー（Python 標準ライブラリのみ）、PC が直接配信する iPhone ウェブアプリ（PWA）、そして PadFont・PadCTS と同じリキッドグラス枠の Android タブレットアプリ。

- 最新バージョン: **v0.0.2**（`versionCode 2`）· パッケージ `dev.warage.padremote` · minSdk 28 · targetSdk 35
- ダウンロード: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.0.2.apk`、`PadRemote-0.0.2.apk.sha256`、`PadRemote-pc-server.zip`
- 署名証明書の指紋 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release、RSA 2048、v3 のみ）
- v0.0.2 の変更点：ピンチズーム（Ctrl+ホイール）、クイック PC ショートカット（F11 · Ctrl+W · Ctrl+Shift+T · Alt+F4 · デスクトップ）、RTT バッジ・自動再接続、Win32 64 ビット構造体・クリップボードのメモリリーク修正 — [CHANGELOG.md](CHANGELOG.md)
- ライセンス: GPL-3.0-only

## 構成

| コンポーネント | 場所 | 説明 |
|---|---|---|
| Windows PC サーバー | `pc-server/` | Python 3.9+ 標準ライブラリのみ（サードパーティ 0）。Win32 `ctypes` で実際のマウス移動/クリック/スクロール、キーボード、音量・メディアキー、クリップボード読み書き、URL を開く、画面ロック/オフ/スリープ/再起動/シャットダウン。コンソールと設定ページに QR コードと LAN IP を表示。`start-windows.bat` / `setup-windows.ps1` でワンクリック起動。 |
| iPhone ウェブアプリ（PWA） | `pc-server/web/` | PC サーバーがそのまま配信。`manifest.webmanifest`、iOS のホーム画面に追加、3 タブ（トラックパッド · メディア/送信 · 接続/設定）、純中立のライト/ダーク。 |
| Android タブレットアプリ | `src/` → `PadRemote-0.0.2.apk` | PadFont/PadCTS v1.2.2+ のリキッドグラス枠（3 タブのフローティングドック、アイコン 5 種、アプリ内更新）。 |

## 機能（3 タブ、セクションを明確に分離）

### 1. トラックパッド
- 大きなタッチ領域：1 本指で移動、タップ＝左クリック、ダブルタップ＝ダブルクリック、2 本指ドラッグ＝スクロール、2 本指タップ＝右クリック
- 専用ボタンバー：**左クリック / スクロール（モード）/ 右クリック**
- **ドラッグロック**（左ボタンを押したまま保持）、接続状態バッジ、折り畳み式の**感度調整**
- **ピンチズーム**：2 本指を広げる／つまむと PC に **Ctrl+ホイール** の拡大・縮小を送ります
- **遅延（RTT）バッジ・自動再接続**：状態ピルに往復遅延（ms）を表示し、Wi‑Fi が切れると数秒ごとに自動で再接続します

### 2. メディア · 送信
- **メディア操作**：前へ / 再生・一時停止 / 次へ
- **音量**：ミュート / − / + / スライダー
- **クリップボード · リンク送信**：PC へテキスト/リンク送信、PC で URL を直接開く、PC のクリップボードを取得、最近送った項目
- **キーボード · ショートカット**：テキスト送信、Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 矢印キー / **デスクトップ · F11 全画面 · Ctrl+W タブを閉じる · Ctrl+Shift+T 閉じたタブを復元 · Alt+F4 ウィンドウを閉じる**
- **PC 電源**：画面ロック / 画面オフ / スリープ / 再起動 / シャットダウン — 再起動・シャットダウンは常に不透明な確認ダイアログを通ります

### 3. 接続 · 設定
- **PC 接続**：IP · ポート · トークン（ペアリング URL を丸ごと貼り付け可）、接続 / 切断 / 接続テスト、PC サーバー起動コマンドのコピー
- **トラックパッドの動作**：カーソル・スクロール感度（20〜300%）、タップクリック、自然スクロール、触覚フィードバック
- **画面 · テーマ**：自動 / ライト / ダーク
- **リキッドグラス**：下部ドック（`dock_glass_pct`）とカード（`card_glass_pct`）の 0〜100% スライダー 2 本、100% は完全に透明、**すべてのダイアログは常に不透明（`DIALOG_PERCENT=0`）**
- **言語**：한국어 · English · 简体中文 · 日本語 · Русский · ไทย + 端末の言語に追従
- **アイコン 5 種**：クラシックリモコン（既定）/ モノダーク / ミニマルホワイト / カーソルポイント / メディア操作 — ホーム画面のアイコンとアプリ内ロゴが一緒に切り替わります
- **アプリ更新**：GitHub `WaraGe/PadRemote` を確認、起動時ポップアップ ON/OFF、SHA-256 検証、403→302 フォールバック

## クイックスタート

### 1) Windows PC
1. `PadRemote-pc-server.zip` を解凍し `start-windows.bat` を実行（または `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. コンソールに **Pairing URL** と **QR コード** が表示され、PC のブラウザーで設定ページ（`/setup`）が開きます。
3. 使っている間はウィンドウを開いたままにします。（Python 3.9+ が必要、追加パッケージ不要）

### 2) iPhone
Safari で QR/URL（`http://<PC IP>:8765/?token=...`）を開き、**共有 → ホーム画面に追加**。

### 3) Android（OPD2515 など）
`PadRemote-0.0.2.apk` をインストール → **接続 · 設定 → PC 接続** でペアリング URL を丸ごと貼るか、IP · ポート · トークンを入力 → **接続**。

## セキュリティ

- すべての `/api/*` は **ペアリングトークン**（インストールごとに 1 回ランダム生成、`%APPDATA%\PadRemote\config.json`）を `X-PadRemote-Token` ヘッダーで要求し、**定数時間比較**で検証します。無い・違う場合は 401。
- 既定では LAN のみにバインド（`0.0.0.0:8765`）。**信頼できる自宅 Wi‑Fi でのみ使用**し、ルーターのポート転送でインターネットに公開しないでください。
- QR コードとトークンを表示する `/setup` ページは**この PC 自身（ループバック）からのみ**開けます。
- PC で URL を開く機能は **`http://`・`https://` のみ許可** — `file://`、`cmd://`、`javascript:`、`data:` などはアプリとサーバーの両方で拒否します。
- 再起動・シャットダウンは API でも `"confirm": true` が無ければ 400 で拒否し、アプリ/PWA は常に不透明な確認ダイアログを先に表示します。
- Android の権限はちょうど 4 つ：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。root・フック・フォアグラウンドサービスなし。

## PC サーバー API（すべて `X-PadRemote-Token` ヘッダーが必要）

| メソッド · パス | 本文 | 説明 |
|---|---|---|
| `GET /api/status` | – | PC 名・バージョン・プラットフォーム |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | カーソルの相対移動（px） |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | クリック |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | ボタン押下/解放（ドラッグロック） |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | ホイールスクロール |
| `POST /api/mouse/zoom` | `{"delta":2}` | ピンチズーム — Ctrl+ホイール、1 ステップ 1 ノッチ（±10 まで） |
| `POST /api/key` | `{"action":"ctrl_c"}` または `{"action":"type","text":"..."}` | 許可リストのキー/ショートカット、テキスト入力 |
| `POST /api/media` | `{"action":"play_pause"}` | メディアキー |
| `POST /api/volume` | `{"value":40}` | 音量（キーを段階的に押す） |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | PC クリップボードの読み書き |
| `POST /api/openurl` | `{"url":"https://..."}` | PC の既定ブラウザーで開く（http/https のみ） |
| `POST /api/power` | `{"action":"lock","confirm":false}` | ロック/画面オフ/スリープ（再起動・シャットダウンは confirm=true 必須） |

## ソースからビルド

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0、Gradle 不使用）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# テスト（JVM 783 チェック + Python 42 テスト）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC サーバー単体で起動（開発用、非 Windows では入力制御が 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 検証状況（正直な記録）

- **自動テスト合格**：JVM 783 チェック（プロトコル直列化・URL ホワイトリスト・感度/ジェスチャー計算・中立背景/不透明ダイアログの不変条件・アイコン 5 種の一貫性・`AppUpdater` 403→302 フォールバック・SHA-256・6 言語キー）· Python 42 テスト（401/200・定数時間トークン・URL スキーム・クリップボードのモック・コマンドディスパッチ・PWA 静的アセット・マニフェスト・純中立 CSS・QR エンコーダー、v0.0.2 のピンチズーム計算・クイックショートカット許可リスト・40 バイト Win32 `INPUT` レイアウトとフェイク DLL に対するマーシャリング・PWA のクリップボードフォールバック/セーフエリア・サーバーの待ち受けキュー）。
- **実機未検証**：実際の Windows PC でのマウス/キーボード/クリップボード注入、実際の iPhone Safari PWA のタッチジェスチャー、実機 OPD2515 でのアプリ実行。このビルド環境には Windows・iPhone・実機がありません。（v0.0.2 では 64 ビット Win32 `INPUT` 構造体・キー組み合わせ・Unicode・クリップボードの所有権・スリープ引数を Linux 上の記録用フェイク Win32 DLL に対する自動テストで検証しましたが、実際の Windows 呼び出しは実行していません。）

## クレジット · ライセンス

- GPL-3.0-only。UI デザインシステムは PadFont/PadCTS を通じて [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）から適応しました — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
