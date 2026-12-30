<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

同じ Wi-Fi 上の Android 端末や iPhone を Windows PC のトラックパッドやメディアリモコンとして使えます。クリップボードのテキストやリンクも送れます。信頼できるネットワークでのみ使用し、ペアリング用 URL と QR コードは共有しないでください。

<div align="left">

- 最新バージョン: **v0.1.35**（`versionCode 45`）· パッケージ `dev.warage.padremote` · minSdk 28 · targetSdk 35
- ダウンロード: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.35.apk`、`PadRemote-0.1.35.apk.sha256`、`PadRemote-pc-server.zip`
- 署名証明書の指紋 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release、RSA 2048、v3 のみ）
- v0.1.35 の変更点：**待機中の更新ファイル概要（名前 · 十進サイズ · SHA-256 先頭 12 桁）と [ファイルを削除]（シンボリックリンクはリンクのみ削除 · ダウンロード中は拒否）· 成功したダウンロード記録をタップすると成功詳細ダイアログ（[コピー] · [閉じる] · [ファイルを削除]）· `.sha256` チェックサムファイル自体の損傷原因を細分化（`65桁の16進` · `ファイル名のハッシュ` · `異なるハッシュ2つ` · `空ファイル` · `形式エラー` — `チェックサムファイル破損` ラベル）· サイズ既知のダウンロード進行にも十進の受信 / 全体（`45% · 621 KB / 1.4 MB`）· 時刻が空のダウンロード行を非表示 · ダウンロード履歴の全体/成功/失敗フィルターチップ（統計・平均所要をフィルター別に再計算、3 件以上で折りたたみ/展開、診断共有ヘッダー `直近のダウンロード概要`）· 深掘り監査（PWA が `#token=` フラグメントをアドレスバーから除去 · 待機 APK のメタ・署名・インストールで NOFOLLOW シンボリックリンク検査）** · 権限 4 個 · 既存 v3-only 署名キー · 純白/黒単色背景 · 実際の GitHub 302 `Location` 通過 · 6 桁ペアリングコード — [CHANGELOG.md](CHANGELOG.md)

</div>

## クイックスタート

### 1) Windows PC
<div align="left">

1. `PadRemote-pc-server.zip` を解凍し `start-windows.bat` を実行（または `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. コンソールに **Pairing URL** と **QR コード** が表示され、PC のブラウザーで設定ページ（`/setup`）が開きます。
3. 使っている間はウィンドウを開いたままにします。（Python 3.9+ が必要、追加パッケージ不要）

</div>

### 2) iPhone
Safari で QR/URL（`http://<PC IP>:8765/?token=...`）を開き、**共有 → ホーム画面に追加**。

### 3) Android（OPD2515 など）
`PadRemote-0.1.35.apk` をインストール → **接続 · 設定 → PC 接続** でペアリング URL を丸ごと貼るか、IP · ポート · トークンを入力 → **接続**。

### 1. トラックパッド
<div align="left">

- 大きなタッチ領域：1 本指で移動、タップ＝左クリック、ダブルタップ＝ダブルクリック、2 本指ドラッグ＝スクロール、2 本指タップ＝右クリック

</div>

<div align="left">

- **ピンチズーム**：2 本指を広げる／つまむと PC に **Ctrl+ホイール** の拡大・縮小を送ります

</div>

### 2. メディア · 送信
<div align="left">

- **メディア操作**：前へ / 再生・一時停止 / 次へ + **再生操作キー 4 個**：5 秒戻る（`←`）· 再生/一時停止（`Space`）· 5 秒進む（`→`）· M ミュート（`M`）（YouTube・Netflix）
- **音量**：ミュート / − / + / スライダー
- **クリップボード · リンク送信**：PC へテキスト/リンク送信、PC で URL を直接開く、PC のクリップボードを取得、最近送った項目

</div>

<div align="left">

- **PC 電源**：画面ロック / 画面オフ / スリープ / 再起動 / シャットダウン — 再起動・シャットダウンは常に不透明な確認ダイアログを通ります

</div>

### 3. 接続 · 設定
<div align="left">

- **保存済み PC プロフィール**：最大 12 台を保存し、チップをタップしてラベル・ホスト・ポート・トークン・MAC を 1 タップで切替。`現在の PC を保存`・削除、v0.0.2 の単一 PC 設定を自動移行

</div>

<div align="left">

- **Wake-on-LAN（任意）**：MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）を入力して **PC を起動 (WOL)** — 純 Java の UDP マジックパケット（102 バイト、UDP 9）、新しい権限なし

</div>

<div align="left">

- **JSON バックアップ · 復元（v0.0.5）**：PC 接続カードの `バックアップを書き出す` / `バックアップを読み込む` で、保存済み PC プロフィール（最大 12）・クイック URL チップ・ショートカットチップ・トラックパッド設定（カーソル/スクロール感度・タップクリック・自然スクロール・ハプティクス）を 1 つの JSON ファイルに保存・復元します。`バックアップにトークンを含める` は既定でオフ（ペアリングトークンはファイルに書きません）、トークンなしで読み込むと同じ PC の既存トークンは保持されます。Android はシステムのファイル選択画面（ストレージ権限の追加なし）、PWA はファイルのダウンロード/選択で動作し、形式は相互互換です。

</div>

## セキュリティ

<div align="left">

- すべての `/api/*` は **ペアリングトークン**（インストールごとに 1 回ランダム生成、`%APPDATA%\PadRemote\config.json`）を `X-PadRemote-Token` ヘッダーで要求し、**定数時間比較**で検証します。無い・違う場合は 401。
- 既定では LAN のみにバインド（`0.0.0.0:8765`）。**信頼できる自宅 Wi‑Fi でのみ使用**し、ルーターのポート転送でインターネットに公開しないでください。
- QR コードとトークンを表示する `/setup` ページは**この PC 自身からのみ**開けます（ループバック IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 マップ `::ffff:127.0.0.1` を `ipaddress` で判定し、さらにこの PC 自身のバインド/アダプターアドレス `AccessPlan.is_same_pc` も受け付けます）。

</div>

<div align="left">

- PC で URL を開く機能は **`http://`・`https://` のみ許可** — `file://`、`cmd://`、`javascript:`、`data:` などはアプリとサーバーの両方で拒否します。バックスラッシュ（`http://host\@evil`）、ゼロ幅・双方向などの Unicode 書式文字、C1 制御文字、範囲外ポートも拒否します。
- 再起動・シャットダウンは API でも JSON 真偽値 `"confirm": true`（`"true"`・`1` は不可）が無ければ 400 で拒否し、アプリ/PWA は常に不透明な確認ダイアログを先に表示します。
- Android の権限はちょうど 4 つ：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。root・フック・フォアグラウンドサービスなし。

</div>

<details>
<summary>ビルドとテスト</summary>

## 構成

| コンポーネント | 場所 | 説明 |
|---|---|---|
| Windows PC サーバー | `pc-server/` | Python 3.9+ 標準ライブラリのみ（サードパーティ 0）。Win32 `ctypes` で実際のマウス移動/クリック/スクロール、キーボード、音量・メディアキー、クリップボード読み書き、URL を開く、画面ロック/オフ/スリープ/再起動/シャットダウン。コンソールと設定ページに QR コードと LAN IP を表示。`start-windows.bat` / `setup-windows.ps1` でワンクリック起動。 |
| iPhone ウェブアプリ（PWA） | `pc-server/web/` | PC サーバーがそのまま配信。`manifest.webmanifest`、iOS のホーム画面に追加、3 タブ（トラックパッド · メディア/送信 · 接続/設定）、純中立のライト/ダーク。 |
| Android タブレットアプリ | `src/` → `PadRemote-0.1.35.apk` | PadFont/PadCTS v1.2.2+ のリキッドグラス枠（3 タブのフローティングドック、アイコン 5 種、アプリ内更新）。 |

## PC サーバー API（すべて `X-PadRemote-Token` ヘッダーが必要）

| メソッド · パス | 本文 | 説明 |
|---|---|---|
| `GET /api/status` | – | PC 名・バージョン・プラットフォーム |
| `GET /api/ping` | – | v0.0.6：`serverVersion`・`apiVersion`・`capabilities`・`pong`（旧サーバーは 405） |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | カーソルの相対移動（px） |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | クリック |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | ボタン押下/解放（ドラッグロック） |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | ホイールスクロール |
| `POST /api/mouse/zoom` | `{"delta":2}` | ピンチズーム — Ctrl+ホイール、1 ステップ 1 ノッチ（±10 まで） |
| `POST /api/key` | `{"action":"ctrl_c"}` または `{"action":"type","text":"..."}` | 許可リストのキー/ショートカット、テキスト入力 · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | メディアキー |
| `POST /api/volume` | `{"value":40}` | 音量（キーを段階的に押す） |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | PC クリップボードの読み書き |
| `POST /api/openurl` | `{"url":"https://..."}` | PC の既定ブラウザーで開く（http/https のみ） |
| `POST /api/power` | `{"action":"lock","confirm":false}` | ロック/画面オフ/スリープ（再起動・シャットダウンは confirm=true 必須） |

## ソースからビルド

<div align="left">

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0、Gradle 不使用）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# テスト（JVM 8,677 チェック + Python 404 テスト）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC サーバー単体で起動（開発用、非 Windows では入力制御が 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## クレジット · ライセンス

<div align="left">

- GPL-3.0-only。UI デザインシステムは PadFont/PadCTS を通じて [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）から適応しました — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

</div>

[以前の README](https://github.com/WaraGe/PadRemote/blob/c66e30f822858588bdbea8b01ad0d7fad61e75f7/README.ja.md)

<details>
<summary>関連リンク</summary>

[CHANGELOG.md](CHANGELOG.md)

</details>

</div>
