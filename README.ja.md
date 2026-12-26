# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**1 つの Wi‑Fi で PC をトラックパッド・リモコン・クリップボード/リンク送信に使うセット** — Windows PC の常駐サーバー（Python 標準ライブラリのみ）、PC が直接配信する iPhone ウェブアプリ（PWA）、そして PadFont・PadCTS と同じリキッドグラス枠の Android タブレットアプリ。

- 最新バージョン: **v0.1.8**（`versionCode 18`）· パッケージ `dev.warage.padremote` · minSdk 28 · targetSdk 35
- ダウンロード: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.8.apk`、`PadRemote-0.1.8.apk.sha256`、`PadRemote-pc-server.zip`
- 署名証明書の指紋 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release、RSA 2048、v3 のみ）
- v0.1.8 の変更点：アプリのアップデータが HTML5 と同じく `<` の直後が ASCII 英字のときだけタグを開き（`<3 <link …>` の `<3` は文字）、`</3 …>` は最初の `>` までの偽コメントとして飛ばし `</>` は何も出しません。タグ名は空白・`/`・`>` までの全体を比べるので、`<link<link …>`・`<link2 <link …>`・`</link <link …>` の中の偽 `<link>` が canonical を奪えません。`rel` は HTML5 の空白だけで区切り ASCII の大文字小文字だけを畳みます（`ı`・`İ`・ケルビン `K` は i/k と一致せず、末尾の垂直タブも trim されません）。PC サーバーは `Host`/`Origin` の前後の SP/HTAB だけを整え、`Host` ポートは 1〜5 桁の ASCII 数字（1〜65535）だけを受け付け、許可するホスト名は ASCII のみ・末尾の点は 1 つまでにし、`AuthThrottle` は NaN/無限の時計でもロックアウトを保ちます。保存済み PC・テーマ・タブ・修飾キーボタンと PWA のテーマ選択に選択状態のアクセシビリティ（`setSelected`・`aria-pressed`）を加えました — [CHANGELOG.md](CHANGELOG.md)
- v0.1.7 の変更点：更新 APK を渡す `UpdateProvider.openFile` が `O_NOFOLLOW` で一度だけ開き、`fstat` の `S_ISREG` を確認してから `ParcelFileDescriptor.dup` だけを渡します（パスを開き直してリンクを辿る TOCTOU を除去）。`storeVerifiedApk` はハードリンクされた `.part` も先に削除して作り直し、開いた直後にも再確認します。`apkFileIntact` は `NOFOLLOW_LINKS` の `FileChannel` 1 回で開き同じチャネルから読みます。バックアップの時刻は `MAX_AT_MS`（UTC+14 でも 9999 年・16 文字）以下だけを受け付け、C1 制御文字（U+0080–U+009F）を整理・エスケープします。PC サーバーの残余バイトドレインは 0.25 秒の 1 期限を共有し、64 超えの接続はノンブロッキング 503 で断ります。バックアップを読み込むと `復元前のこの端末` と差分の要約が結果カードに付きます — [CHANGELOG.md](CHANGELOG.md)
- v0.1.6 の変更点：アプリのアップデータのフォールバックリンクスキャナーが、タグの引用符付き属性値にある `<!--`・`<![CDATA[`・`<!DOCTYPE`・`<?`（例: `<div title="<!--">`）をマークアップと誤認しなくなり、後続の本物の `/releases/tag/` リンクを失いません。複数トークンの `rel`（`canonical alternate`・`alternate canonical` など）と HTML5 の数値文字参照（不正なコードポイントは `U+FFFD`、C1 は windows-1252 でマッピング）をブラウザー同様に扱います。バックアップカードの「最後の JSON バックアップ」行には、書き出し時点の内容（PC・チップ・設定）と現在を比べた「現在と同じ / その後変更あり」のヒントが付きます — [CHANGELOG.md](CHANGELOG.md)
- v0.1.5 の変更点：アプリのアップデータが HTML5 のトークナイザーと同じようにタグと属性を読み、他の属性値や `<script>`・`<style>`・`<title>`・`<textarea>` の文字列内の偽 `rel='canonical'`、コメント・属性値・スクリプト内の偽 `</head>` が本物の canonical リンクに勝たなくなりました（どのチャンク切れでも同じ結果）。バッファに先頭バイトが積まれているパイプライン要求も要求開始から 5 秒の期限を守り、ワーカースレッドの起動失敗で他の接続のスロットを二重に解放しなくなりました。接続診断とラベル・チップ・履歴の切り詰めは絵文字（サロゲートペア）を半分にせず、Android・PWA の `✓ コピーしました` ボタンはバックグラウンド・回転・タブ非表示で即座に元へ戻り、バックアップカードに `最後の JSON バックアップ: 12月26日 16:05 (たった今) · 保存済み PC 2 台` の 1 行が出ます — [CHANGELOG.md](CHANGELOG.md)
- v0.1.4 の変更点：PC サーバーの slowloris 対策（リクエスト先頭バイトから 5 秒の全体期限）と同時接続上限 64・超過時はスレッドを作らず即 503 `server_busy`、`config.json` のシンボリックリンク防御と排他的一時ファイルによる原子的書き込み、Win32 クリック/クリップボード/スリープの例外からの安全な復帰、更新ツールのリンクされた `updates` ディレクトリ拒否・6 時間超の孤立 `.part` 掃除・0 バイトストリーム防御・SHA-256 行の厳格な検査、コピーボタンの `✓ コピーしました` フィードバック（Android・PWA・PC `/setup`）— [CHANGELOG.md](CHANGELOG.md)
- v0.1.3 の変更点：PC サーバーのリクエストスマグリング境界を強化（重複 Content-Length、値が空の Transfer-Encoding ヘッダー、重複 Host/Origin を拒否し、接続終了時に残りバイトをドレイン）、破損した `config.json` の復旧（BOM 許容、過大/バイナリファイルや URL に安全でないトークンを再発行）、0 バイトストリームでの無限ループを停止、`cleanupStaleApks` が keepName と同名のシンボリックリンクを残さない、診断ブロックの Unicode 行区切り（U+2028/U+2029）を空白化、`Lang.format` を単一パス置換に、"最終成功" 行に PC サーバーのバージョンと ping 遅延を表示 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.2 の変更点： アップデータの HTML5 空コメント（`<!-->`・`<!--->`）と `--!>`・CDATA スキップ修正、SharedPreferences の型安全な読み取り（`SafePrefs`）、PC サーバーのトークンファイル耐性（非オブジェクト JSON・数値トークンの再発行、プロセス別一時ファイルの原子的置換）と IPv6 ペアリング URL の角括弧、状態バッジの「トークンを確認」と別タブで更新されたトークンの自動反映、画面回転中のカーソル飛び防止 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.1 の変更点：スクロールを整数ノッチで送り端数を次へ繰り越す（低いスクロール感度でゆっくり動かしても PC の丸めで消えていた問題を修正、Android・PWA）、ドラッグロックの解除が切断中に失敗しても再接続時に PC の左ボタンを自動で離す、開く URL の 4 重以上のパーセントエンコード回避を遮断（サーバー・PWA とも最大 8 回デコードし上限でなお変化するなら不安全）、本文を読まない応答で接続を閉じる（リクエストスマグリング対策）・Host ポートは ASCII 数字のみ、Win32 修飾キー解放は OSError などでも全キーを離す、アップデーターの `.part` 整理範囲とシンボリックリンク保護 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.0 の変更点：接続 · 設定の最下部に `アプリ情報` カード（バージョン v0.1.0・要求権限 4 種のチップ・PC サーバー最小対応 v0.0.6 以上・保存済み PC 数バッジ）、バックアップ書き出し結果に実際に保存した PC プロフィール／チップ数を表示、最終回帰監査（`readHtmlTag` の HTML コメント・DOCTYPE・処理命令スキップ、引用属性内の `>` 保護、敵対的スキャンの線形化、予算途中で切れたタグ片の遮断、`\u` は ASCII 4 桁 hex のみ、`RemoteBackup`・PWA `app.js` ガード、PC サーバー境界の再確認）— [CHANGELOG.md](CHANGELOG.md)
- ライセンス: GPL-3.0-only

## 構成

| コンポーネント | 場所 | 説明 |
|---|---|---|
| Windows PC サーバー | `pc-server/` | Python 3.9+ 標準ライブラリのみ（サードパーティ 0）。Win32 `ctypes` で実際のマウス移動/クリック/スクロール、キーボード、音量・メディアキー、クリップボード読み書き、URL を開く、画面ロック/オフ/スリープ/再起動/シャットダウン。コンソールと設定ページに QR コードと LAN IP を表示。`start-windows.bat` / `setup-windows.ps1` でワンクリック起動。 |
| iPhone ウェブアプリ（PWA） | `pc-server/web/` | PC サーバーがそのまま配信。`manifest.webmanifest`、iOS のホーム画面に追加、3 タブ（トラックパッド · メディア/送信 · 接続/設定）、純中立のライト/ダーク。 |
| Android タブレットアプリ | `src/` → `PadRemote-0.1.8.apk` | PadFont/PadCTS v1.2.2+ のリキッドグラス枠（3 タブのフローティングドック、アイコン 5 種、アプリ内更新）。 |

## 機能（3 タブ、セクションを明確に分離）

### 1. トラックパッド
- 大きなタッチ領域：1 本指で移動、タップ＝左クリック、ダブルタップ＝ダブルクリック、2 本指ドラッグ＝スクロール、2 本指タップ＝右クリック
- 専用ボタンバー：**左クリック / スクロール（モード）/ 右クリック**
- **ドラッグロック**（左ボタンを押したまま保持）、接続状態バッジ、折り畳み式の**感度調整**
- **ピンチズーム**：2 本指を広げる／つまむと PC に **Ctrl+ホイール** の拡大・縮小を送ります
- **遅延（RTT）バッジ・自動再接続**：状態ピルに往復遅延（ms）を表示し、Wi‑Fi が切れると数秒ごとに自動で再接続します

### 2. メディア · 送信
- **メディア操作**：前へ / 再生・一時停止 / 次へ + **再生操作キー 4 個**：5 秒戻る（`←`）· 再生/一時停止（`Space`）· 5 秒進む（`→`）· M ミュート（`M`）（YouTube・Netflix）
- **音量**：ミュート / − / + / スライダー
- **クリップボード · リンク送信**：PC へテキスト/リンク送信、PC で URL を直接開く、PC のクリップボードを取得、最近送った項目
- **クイック URL チップ（v0.0.4）**：http(s) アドレスを最大 8 個保存し、タップで PC のブラウザーで開きます（既存の URL ホワイトリストとサーバー検証のまま）
- **キーボード · ショートカット**：テキスト送信、Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 矢印キー / **デスクトップ · F11 全画面 · Ctrl+W タブを閉じる · Ctrl+Shift+T 閉じたタブを復元 · Alt+F4 ウィンドウを閉じる**
- **修飾キーロック · ショートカットチップ（v0.0.4）**：Ctrl / Shift / Alt / Win をオンにして次にキー（A–Z · 0–9 · 矢印 · Tab…）を押すと、1 回の組み合わせリクエスト（Ctrl+A、Shift+Tab…）として送信します。キー 1 回で自動解除され、`ロック解除` は PC に残った押しっぱなしのキーを解放します。キーを長押しするとショートカットチップに固定
- **PC 電源**：画面ロック / 画面オフ / スリープ / 再起動 / シャットダウン — 再起動・シャットダウンは常に不透明な確認ダイアログを通ります

### 3. 接続 · 設定
- **保存済み PC プロフィール**：最大 12 台を保存し、チップをタップしてラベル・ホスト・ポート・トークン・MAC を 1 タップで切替。`現在の PC を保存`・削除、v0.0.2 の単一 PC 設定を自動移行
- **PC 接続**：IP · ポート · トークン（ペアリング URL を丸ごと貼り付け可）、接続 / 切断 / 接続テスト、PC サーバー起動コマンドのコピー
- **Wake-on-LAN（任意）**：MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）を入力して **PC を起動 (WOL)** — 純 Java の UDP マジックパケット（102 バイト、UDP 9）、新しい権限なし
- **Wake-on-LAN の案内改善（v0.0.4）**：対象ごとにマジックパケットを 3 回送り、結果に応じた原因別の案内（同じ Wi‑Fi でない / ソケット失敗 / 送信済み — BIOS WOL・有線 LAN・高速スタートアップを確認）を表示します
- **JSON バックアップ · 復元（v0.0.5）**：PC 接続カードの `バックアップを書き出す` / `バックアップを読み込む` で、保存済み PC プロフィール（最大 12）・クイック URL チップ・ショートカットチップ・トラックパッド設定（カーソル/スクロール感度・タップクリック・自然スクロール・ハプティクス）を 1 つの JSON ファイルに保存・復元します。`バックアップにトークンを含める` は既定でオフ（ペアリングトークンはファイルに書きません）、トークンなしで読み込むと同じ PC の既存トークンは保持されます。Android はシステムのファイル選択画面（ストレージ権限の追加なし）、PWA はファイルのダウンロード/選択で動作し、形式は相互互換です。
- **復元結果の要約・PC サーバー互換案内（v0.0.6）**：バックアップを読み込むと、PC プロフィール・URL チップ・ショートカットチップの追加/更新/スキップ件数とスキップ理由（不正な項目・重複・上限超過）をカードに表示します。接続時に `GET /api/ping` のバージョンと機能フラグを確認し、PC サーバーが v0.0.6 より古い場合は更新を案内します。
- **プロフィール編集・複製・サーバーバージョン/RTT 表示（v0.0.7）**：現在のプロフィールの `編集` で名前・IP・ポートを 1 つのダイアログで変更し（他のプロフィールと同じアドレス・ポートは拒否）、`複製` で新しい名前のコピーを作って別の PC のアドレスとして保存できます。プロフィール状態のキャプションには `GET /api/ping` で確認した PC サーバーのバージョンと往復遅延（ms）も表示します（例: "• 自宅 PC — たった今 接続済み · v0.0.7 · 12 ms"）。
- **接続診断のコピー・保存済み PC の要約（v0.0.8）**：PC 接続カードの `接続診断をコピー` を押すと、アプリ版・PC アドレス:ポート・接続状態・PC サーバーバージョンと互換性（最低 v0.0.6）・状態/ ping RTT（ms）・最後の成功/失敗時刻をまとめてコピーします — **ペアリングトークンは生成器の引数にすらなく、テキストに含まれることはありません**。保存済み PC チップの上には「保存済み 3 件 · 最近の接続: 家 PC (たった今)」のような 1 行の要約を表示します。
- **PWA の接続診断コピー・バックアップメタ（v0.0.9）**：PWA（PC サーバー `web/`）の接続 · 設定 → PC 接続カードにも `연결 진단 복사` ボタンを追加し、Android と同じ 8 行の診断ブロック（アプリ版 v0.0.9 (PWA)、PC ラベル/アドレス:ポート、接続状態、PC サーバーバージョンと互換性、状態 RTT、最後の成功/最後の試行）をコピーします。生成器はプレーンな値だけを受け取り、トークンは引数にすらありません。ラベル・エラータグの制御文字/改行は 1 行に整理され、行の偽造はできません。Android `RemoteBackup` と PWA バックアップ JSON には `schema: "PadRemote.backup.v1"` と `exportedAt`（ms）が入り、`schema` のない旧 v1 バックアップも 100% 互換で、他の `schema` 値は拒否されます。
- **アプリ情報カード・バックアップ書き出し結果（v0.1.0）**：接続 · 設定の最下部に `アプリ情報` カードを追加し、アプリ版（v0.1.0）、要求権限 4 種（`INTERNET`・`ACCESS_NETWORK_STATE`・`VIBRATE`・`REQUEST_INSTALL_PACKAGES`）の折り返しチップ、PC サーバー最小対応（v0.0.6 以上）、保存済み PC 数バッジ（`保存済み PC N/12`）をまとめて確認できます。バックアップ JSON を書き出すと、トーストと結果案内に実際に書かれた PC プロフィール・チップ数（例:「PC プロフィール 2 件・チップ 3 件を保存しました。」）が表示されます。PWA の書き出しトーストも同じ数を示します。
- **スクロール繰り越し・切断に強いドラッグロック (v0.1.1)**: ホイール差分は整数ノッチで送り、端数は次の移動へ繰り越すため、低いスクロール感度でゆっくり動かしても PC の丸めで 0 にならず消えません（Android `TrackpadMath.carryWheel`、PWA `takeWheel`）。ドラッグロック中に切断されて左ボタンの解放が失敗しても、再接続できた瞬間に PC の左ボタンを自動で離します。
- **トークン確認バッジ · 回転の安全 (v0.1.2)**: PC サーバーのトークンが変わって 401 が返ると、状態バッジが「切断」ではなく**トークンを確認**と原因を表示します。別タブや新しいペアリングリンクが保存した新トークンは、タブに戻ったときに自動で反映され、画面を回転したりバックグラウンドから戻ってもカーソルが大きく飛びません（PWA）。
- **コピー ✓ フィードバック (v0.1.4)**: 接続 · 設定の `PC サーバー起動コマンドをコピー`・`接続診断をコピー` ボタン（Android・PWA）と PC `/setup` ページの `ペアリング URL をコピー`・`トークンをコピー` ボタンは、コピー成功時に 1.8 秒間 `✓ コピーしました` に変わり、失敗時は成功したふりをせず失敗だけを伝えます。
- **バックアップ時刻の 1 行 (v0.1.5)**: PC 接続カードのバックアップ欄に `最後の JSON バックアップ: … · 保存済み PC N 台` を 1 行で表示します。書き出しが実際に成功すると時刻を記憶し（Android は `SafePrefs` の `long`、PWA は `localStorage`）、未書き出しなら「まだありません」と表示します。
- **バックアップ変更ヒント (v0.1.6)**: PC 接続カードの「最後の JSON バックアップ」行が、書き出し時点の内容（PC プロフィール・URL/ショートカットチップ・トラックパッド設定、トークンは含まない）の指紋と現在を比べ、同じなら ` · 現在と同じ`、PC・チップ・設定が変わっていれば ` · その後変更あり` を付けます（Android・PWA）。
- **選択状態のアクセシビリティ (v0.1.8)**: 保存済み PC プロフィール・テーマ・言語の選択セル、下部タブ、点灯中の修飾キーロックボタンに `setSelected` を付け、TalkBack が「選択中」の文言に加えて選択状態も読み上げます。PWA のダーク・ライト・自動テーマボタンは `aria-pressed` を公開し、URL・ショートカットチップの行は名前付きの `role="group"` です。
- **復元差分の要約 (v0.1.7)**: バックアップを読み込むと結果カードの下に「復元前のこの端末: PC 1 台 · URL チップ 2 個 · ショートカットチップ 0 個」「変わった点: PC 1 → 2 台 (+1) · URL チップ 2 → 3 個 (+1)」「今回復元したバックアップ: 2026-12-26 15:40 · PC 2 台 · …」を付けます（Android · PWA）。件数が同じなら内容の指紋で比較し、バックアップ時刻は UTC+14 でも 9999 年の 16 文字です。
- **最終成功行にサーバーバージョン・遅延を表示 (v0.1.3)**: 接続 · 設定の "最終成功" 行と保存済み PC の状態キャプションに、接続中の PC サーバーのバージョンと ping の往復遅延 (ms) をあわせて表示します（例: "最終成功: たった今 · v0.1.3 · 4ms"、PWA は "最終成功: たった今 (14:50) · v0.1.3"）。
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
`PadRemote-0.1.8.apk` をインストール → **接続 · 設定 → PC 接続** でペアリング URL を丸ごと貼るか、IP · ポート · トークンを入力 → **接続**。

## セキュリティ

- すべての `/api/*` は **ペアリングトークン**（インストールごとに 1 回ランダム生成、`%APPDATA%\PadRemote\config.json`）を `X-PadRemote-Token` ヘッダーで要求し、**定数時間比較**で検証します。無い・違う場合は 401。
- 既定では LAN のみにバインド（`0.0.0.0:8765`）。**信頼できる自宅 Wi‑Fi でのみ使用**し、ルーターのポート転送でインターネットに公開しないでください。
- QR コードとトークンを表示する `/setup` ページは**この PC 自身（ループバック）からのみ**開けます（IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 マップ `::ffff:127.0.0.1` を `ipaddress` で判定）。
- **CSRF · Origin · DNS リバインディングガード**：`/api/*` は他オリジンの `Origin`（403 `forbidden_origin`）、`Sec-Fetch-Site: cross-site`、公開ドメインの `Host`（403 `forbidden_host`）を拒否し、`Access-Control-Allow-Origin` は一切返さず `OPTIONS` は 405 です。
- **認証ブルートフォース対策（v0.0.4）**：同じ端末で 60 秒間にトークンを 10 回間違えると 30 秒（繰り返すと最大 5 分）ロックし、HTTP 429 `too_many_attempts` と `Retry-After` を返します。正しいトークンで記録を消します。チャンク本文（`Transfer-Encoding`）は 400 で拒否して接続を閉じ、アイドルの keep-alive 接続は 30 秒でタイムアウトします。
- **セキュリティ再監査（v0.0.5）**：クライアントアドレスを IPv6 正規化（`::ffff:127.0.0.1`・`::ffff:7f00:1`・`0:0:0:0:0:0:0:1` → 同一キー）し、アドレスファミリーを変えて試行枠を二重にできないようにしました。スロットル表は重複しないクライアント数で上限を守り、満杯でもロックの倍加段階を保持します。重複・非数字の `Content-Length`（符号・アンダースコア・非 ASCII 数字）は 400、`/api/openurl` は `%0a`・`%250a` などのエンコード/二重エンコードの制御文字・バックスラッシュ・パーセントを含むホスト・全角ポートを拒否し、`/api/clipboard` の非文字列テキストは 400 `bad_text` です。Win32 の `release_modifiers` は 1 つのキー解除が失敗しても 4 つの修飾キーすべてを再試行し、`SendInput` 失敗には Win32 エラーコードを含めます。
- **互換性・フレーミング監査（v0.0.6）**：`GET /api/ping`（トークン必須）が `serverVersion`・`apiVersion`・`capabilities` を返し、`/api/status` にも同じ項目を追加。`HEAD` はヘッダーのみで本文を返さず、31 桁以上（4,300 桁超を含む）の `Content-Length` は 413 `payload_too_large` で即時に拒否します。charset のない UTF-8 本文と UTF-8 BOM も受け入れ、Win32 の入力シーケンス（combo・`release_modifiers`・クリック・文字入力・音量）はスレッド間で直列化され、`AuthThrottle` は並行リクエストでも試行上限を守り、期限切れの失敗記録を先に整理して有効なロックアウトを追い出しません。非 UTF-8 のコンソールでもバナーが落ちません。
- **仕上げ監査（v0.0.7）**：時計が戻っても（NTP 補正など）`AuthThrottle` は最高水位を基準に経過時間を数え続けるため、古い失敗が残り続けたりロックアウトが延びたりせず、長時間後は正しく期限切れになります。`--port`・`PADREMOTE_PORT` は ASCII 数字のみを受け付けるので（`８０`・`8_765`・`+80` は別ポートではなく拒否）、エラー表示は cp1252/ASCII の stderr でも落ちません。Win32 の `_input_lock` は再入可能な唯一のロックで、長いテキスト入力・音量は SendInput のバッチ/タップ単位でロックを取ります。Android の JSON パーサーはネスト 64 段まで（それ以上は無視、スタックオーバーフローなし）、`readHtmlTag` は 1〜N バイトの任意分割・重なる接頭辞でも本文全体と同じタグを線形時間で返し、最大サイズのバックアップ（43,463 バイト）も 256 KiB 上限内で往復します。
- **仕上げ回帰監査（v0.0.8）**：200 のリリース HTML は `<link rel="canonical">` → `og:url` → `twitter:url` を優先して読むため、本文中の別リリースへのリンクに惑わされません（1 バイト分割・大文字小文字・一重引用符・実体参照・`&amp;` でも同じ結果）。`.sha256` は本物の sha256sum / BSD / `sha256:` 行だけを受け付け、URL・JSON・単語の中に埋まった 64 桁 hex は拒否します。破損・古い待機 APK は `apkFileIntact`/`pendingState` が検出して削除し、`cleanupStaleApks` が古い APK・`.part`・孤立した `.idsig` を片付けます。バックアップは 64 段・10 万段のネストを安全に拒否し、孤立サロゲートは `\uXXXX` で書き出すので UTF-8 往復がバイト単位で一致し、256 KiB 上限は文字数ではなく UTF-8 バイトで検査します。システムのダーク/ライトが切り替わると、開いているダイアログの背景・文字・入力欄・ボタンの配色が即座に更新され、テーマ切替・再生成後も入力中の接続フィールドが保たれます。`onDestroy` は進行中の更新コールバックを手放し、アクティビティの漏れを防ぎます。
- **最終監査（v0.0.9）**：Android・PWA のバックアップは文書の最上位メンバーだけを読み、`{"meta":{"app":"OtherApp","profiles":[…]}}` のようなネスト文書をバックアップと誤読しません（ネストされた profiles/チップ/設定は取り込みません）。64 段を超えるネスト（65 段・10 万段を含む）は安全に拒否します（PWA は `JSON.parse` の前に文字列とエスケープを飛ばす原文スキャンで検査）。孤立サロゲートは Android は `\uXXXX` エスケープ、PWA は `JSON.stringify` のエスケープで UTF-8 往復がバイト単位で一致します。`AppUpdater` の JSON パーサーは `\u` エスケープにちょうど 4 桁の hex だけを許し（`\u+123` を拒否）、`cleanupStaleApks` は `.part`/`.idsig` の掃除を `PadRemote-` ファイルに限定して他アプリのファイルを消しません。Win32 `volume` は呼び出し単位のロック（`_volume_lock`、順序 `_volume_lock` → `_input_lock`）で並行の逆方向目標（90↔10）のタップ交錯を防ぎ、`SendInput` 途中失敗時は実際に送ったタップだけを `_volume` に反映します。`ConnectionDiagnostics` はリフレクション・静的・6 言語動的テストでトークンパラメータ・認証ヘッダー・トークン文字列がないことを再確認し、`GET /api/ping`・HEAD 本文なし・`AuthThrottle` 高水位時計・`parse_port_arg`・cp1252 コンソール・`_input_lock`・`readHtmlTag` canonical 優先・`parseSha256File`・prerelease/draft 拒否を回帰テストで再固定しました。
- **深層監査 (v0.1.1)**: 開く URL のパーセントデコードを最大 8 回まで展開し、上限でもまだ変化する連鎖は不安全と判定して 4 重エンコード改行（`%252525250a`）の回避を塞ぎました（サーバー・PWA 共通）。PC サーバーは本文を読まない応答（非 `/api` への POST 404、本文付き OPTIONS/GET/HEAD）で接続を閉じてリクエストスマグリングを防ぎ、Host ポートは ASCII 数字のみ受け付け、Win32 の修飾キー解放は `BackendError` 以外の例外（OSError など）でも全キーを離します。アップデーターの `storeVerifiedApk` は `PadRemote-` 接頭辞の `.part` だけを整理し、シンボリックリンクを保留 APK として扱わずリンク自体だけを消します。開いているダイアログのテーマ再描画（`restyleActiveDialog`）と 6 言語 README を再確認しました。
- **最終監査 (v0.1.2)**: アップデータの HTML スキャナーは HTML5 の空コメント `<!-->`・`<!--->` を即座に閉じ、`--!>` も認識し、CDATA は `]]>` まで、DOCTYPE は引用符外の `>` まで、その他の `<!…`・`<?…` は最初の `>` までスキップするため、コメント/宣言内の偽の `/releases/tag/` リンクや孤立した引用符で canonical リンクが隠れなくなりました（1 バイトずつの分割でも同じ結果・線形時間）。アップデータ状態・折りたたみ・接続設定は `getInt/getString/getBoolean/getLong` を直接呼ばず（型違いで `ClassCastException`）、`getAll()` のスナップショットを `SafePrefs` で読み、既定値に戻ります。PC サーバーは `config.json` が非オブジェクト JSON や数値トークンでも停止せずトークンを再発行し、プロセス別の一時ファイルから原子的に置き換えます。`/setup` とコンソールバナーは IPv6 の LAN アドレスを `[fe80::1]` のように角括弧で表示し、IPv6 の `Host`/`Origin` ガードと CORS ヘッダーなしを HTTP テストで再固定しました。
- **深層監査 (v0.1.8)**: アップデータは HTML5 トークナイザーと同じくタグを開き — `<` の直後が ASCII 英字でなければ文字（`<3 <link …>`）、`</` の直後が英字でない `</3 …>` は最初の `>` までの偽コメント、`</>` は何も出さない — タグ名は空白・`/`・`>` までの全体を比較して `<link<link …>`・`<link2 <link …>`・`</link <link …>` の偽リンクや `<script<x>` の生テキスト誤認を防ぎました。`rel` は ASCII 空白だけで区切り `asciiEqualsIgnoreCase` で比較（U+0131 `ı`・U+0130 `İ`・U+212A ケルビン `K` を畳まず、制御バイトを trim しない）、垂直タブ U+000B を HTML5 空白から外し、1 バイトからの全チャンク切れで一括読み取りと同じ結果です。PC サーバーは `Host`/`Origin`/`Sec-Fetch-Site` の OWS として SP/HTAB だけを整え（U+00A0・U+0085・U+000B は拒否）、`Host` ポートは 1〜5 桁 ASCII 数字 1〜65535 のみ（全角数字・0・20 桁を拒否）、許可ホスト名は ASCII のみ・末尾の点 1 つまで（`localhost..`・全角・ケルビンを拒否）。`parse_port_arg` は Unicode 空白を拒否し、`AuthThrottle` は NaN/±inf の時計を最後の正常時刻に置き換えます（ロックアウト回避や `until - now` の NaN を防ぎ、64 並列でも試行上限を守ることを確認）。`RestoreDelta`・`MAX_AT_MS`（253402250399999 = UTC+14 `9999-12-31 23:59`）・トークンを含まない `backupSignature`・C1 整理・`quote` エスケープ・回転保持・ドレイン 0.25 秒・非ブロッキング 503 を再確認しました。
- **深層監査 (v0.1.7)**: `UpdateProvider.openFile` は `O_NOFOLLOW` で一度だけ開き、`fstat` の `S_ISREG` を確認してから `ParcelFileDescriptor.dup` だけを返します（開き直しの TOCTOU を除去）。`storeVerifiedApk` はハードリンクされた `.part` を含む残りを先に削除して再確認し、開いた直後にもリンク・非通常ファイルを拒否します。`apkFileIntact` は `NOFOLLOW_LINKS` の `FileChannel` 1 回で開き、同じチャネルの位置指定読み取りで大きさ・先頭・EOCD を読みます。韓国語タイトル 1400 字（4,200 バイト）・4200 字のページも全カットで読めます。バックアップの `exportedAt` は `MAX_AT_MS`（253402250399999 — UTC+14 で 9999-12-31 23:59）以下だけを受け付け、16 桁の時刻は無視します。C1 制御文字（U+0080–U+009F）はラベルから空白へ整理し、JSON では `\uXXXX` で書きます。PC サーバーのドレインは 0.25 秒の 1 期限を共有し、64 超えの接続はノンブロッキング 503 で断り、C1 ログ経路・`config.json` シンボリックリンク・原子書き込み・Win32 `BaseException` 復旧を再確認しました。
- **深層監査 (v0.1.6)**: アップデータのフォールバックマーカースキャナーは通常のタグを引用符を認識する mode 5 で読み飛ばすため、`<div title="<!--">` のように引用符付き属性値の中のコメント・CDATA・DOCTYPE・PI の開始があっても後続の本物の `/releases/tag/` リンクを見つけます（属性値内 `href` のマーカーはそのまま読み、1 バイトのカットから全区間で一致）。複数トークンの `rel`（`canonical alternate`・`alternate canonical`・実体参照の区切り・大文字小文字）と HTML5 の数値文字参照（U+0000・代理ペア・範囲外は `U+FFFD`、C1 は windows-1252）を再確認し、`.part` の 6 時間境界と植えられた `.part` リンクだけを削除（対象は不変）することを再固定しました。PC サーバーは実 HTTP で再確認：`Transfer-Encoding`・重複 `Content-Length` 400、重複 `Host`/`Origin`・`cross-site` 403、本文付き GET の `Connection: close` と残りのバイトのドレイン、U+2028/U+2029 のログ平坦化、`config.json` シンボリックリンク防御、`SafePrefs` 以外の生の getter は 0 件です。
- **深層監査 (v0.1.5)**: アップデータの canonical 抽出は引用符を認識する HTML5 属性パーサーで `<link>`・`<meta>` 以外の要素ヘッダーを読み飛ばし、`script`・`style`・`title`・`textarea` などの生テキスト内容も飛ばします。ヘッド終端の走査はチャンクをまたいで再開する HTML5 トークナイザー（コメント・DOCTYPE・CDATA・処理命令・引用符属性・生テキスト）なので、他の属性値やスクリプト文字列内の偽 `rel='canonical'` や偽 `</head>` は効かず、どのチャンク切れでも同じ結果です。`updatesDirSafe` は親ディレクトリがシンボリックリンクの updates も拒否し、6 時間の孤立 `.part` はちょうど 6 時間なら残し 1ms 超で削除します。PC サーバーのリーダーはバッファに先頭バイトがあるパイプライン要求の 5 秒時計を要求開始から回し、接続スロットは `shutdown_request` だけが返します（スレッド起動失敗で二重に減りません）。`sanitize_log_path` は U+2028/U+2029 を `?` にし、Win32 の解放ヘルパーは `BaseException` も吸収し、`clipboard_set` は `GlobalAlloc`・`GlobalLock` の例外を `BackendError` にします。接続診断とラベル・チップ・履歴の切り詰めは絵文字ペアを割らず、Android のコピーフィードバックは pause・resume・render で即座に戻り、PWA はタブ非表示・`pagehide` で戻ります。
- **最終監査 (v0.1.4)**: PC サーバーは先頭バイトから 5 秒以内にリクエスト全体（リクエスト行・ヘッダー・本文）が届かない接続を閉じ（`_RequestDeadlineReader`、slowloris）、同時接続 64 を超える接続はスレッドを作らず即 503 `server_busy` で拒否します。`config.json` はシンボリックリンクをたどって読まず、排他的な一時ファイル（`O_EXCL`・0600・fsync）を `os.replace` で原子的に差し替えます。Win32 のクリックはボタンアップが失敗してもボタンを離し、クリップボードアクセスは直列化され、スリープ・電源の例外は `BackendError` になります。更新ツールはリンクされた `updates` ディレクトリを拒否し、6 時間を超えた孤立 `.part` だけを消し、0 を返し続けるストリームでは `IOException("empty read")` で失敗し、SHA-256 行の制御文字・BOM を厳しく拒否します。`SafePrefs` 以外の生の SharedPreferences getter は 0 件で、タブ非表示/復帰時に止まったピング・移動ループと失敗した修飾キー解除は自動で復帰します。
- **最終監査 (v0.1.3)**: 本文を読まない応答では、重複した `Content-Length`（1 行目が 0 でも）・値が空の `Transfer-Encoding` ヘッダー・重複した `Host`/`Origin` も拒否し（403 / 接続終了）、接続を閉じるときは既に届いているバイトだけを最大 64 KiB 静かに読み捨て（ドレイン）て、TCP RST による応答の消失や再利用ソケットでのスマグリングを防ぎます。破損した `config.json` は 64 KiB までしか読まず、先頭 BOM を許容し、制御文字・空白・`&`・`#`・非 ASCII・128 文字超のトークンは再発行します。アップデータの `readHtmlTag` は 0 バイトしか返さないストリームで `IOException` で終わり（無限ループ防止）、`cleanupStaleApks` は `keepName` と同名のシンボリックリンクも削除し、DOCTYPE の内部サブセット（引用符・`>`・`-->` を含む）は 1 バイト分割でも線形に読み飛ばします。診断は U+2028/U+2029 も空白にし、`Lang.format` は単一パス置換で PC 名の `{2}` などが他の引数に化けません。PWA のバックアップ上限は UTF-8 バイトで数え、回転・タブ非表示時には未送信のスクロールノッチも捨てます。
- **最終監査（v0.1.0）**：200 リリースページの HTML スキャンは HTML コメント（`<!-- … -->`）・`<!DOCTYPE>`・処理命令（`<?…?>`）を要素と見なさなくなり、コメントアウトされた canonical リンクや DOCTYPE 内のリリース URL に騙されません。引用属性内の `>` で要素が途中で終わることもありません。40 万文字の属性、閉じない `</head`、2 万件のコメントでも線形時間で、2 MB のスキャン予算がタグの途中で切れても断片タグは返さず "response too large" で終わります（予算内の完全なタグは採用）。`\u` エスケープは ASCII hex 4 桁のみ許可し（全角・アラビア数字を拒否）、`parseSha256File` は行形式を厳格に保ち、`cleanupStaleApks` は `PadRemote-` 接頭辞の APK・`.part`・`.idsig` だけを整理します。バックアップのガード（schema/exportedAt・最上位メンバーのみ・深さ 64 超の拒否・孤立サロゲート UTF-8）、`ConnectionDiagnostics` のトークン排除、PC サーバー境界（`_volume_lock`・`_input_lock`・`GET /api/ping`・HEAD 無本文・`AuthThrottle` 高水位時計・`parse_port_arg`・cp1252 コンソール）を回帰テストで再固定しました。
- PC で URL を開く機能は **`http://`・`https://` のみ許可** — `file://`、`cmd://`、`javascript:`、`data:` などはアプリとサーバーの両方で拒否します。バックスラッシュ（`http://host\@evil`）、ゼロ幅・双方向などの Unicode 書式文字、C1 制御文字、範囲外ポートも拒否します。
- 再起動・シャットダウンは API でも JSON 真偽値 `"confirm": true`（`"true"`・`1` は不可）が無ければ 400 で拒否し、アプリ/PWA は常に不透明な確認ダイアログを先に表示します。
- Android の権限はちょうど 4 つ：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。root・フック・フォアグラウンドサービスなし。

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

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0、Gradle 不使用）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# テスト（JVM 4,531 チェック + Python 262 テスト）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC サーバー単体で起動（開発用、非 Windows では入力制御が 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 検証状況（正直な記録）

- **自動テスト合格**：JVM 4,531 チェック（プロトコル直列化・URL ホワイトリスト・感度/ジェスチャー計算・中立背景/不透明ダイアログの不変条件・アイコン 5 種の一貫性・`AppUpdater` 403→302 フォールバック・SHA-256・6 言語キー、v0.0.3 の `PcProfiles` MAC 検証・102 バイトのマジックパケット・直列化/移行・`WakeOnLan.broadcastTargets`・`onConfigurationChanged` ジェスチャー取消/フォーカス復元・新 31 キー × 6 言語・PWA バックオフ/SW/再生行）· Python 262 テスト（401/200・定数時間トークン・URL スキーム・クリップボードのモック・コマンドディスパッチ・PWA 静的アセット・マニフェスト・純中立 CSS・QR エンコーダー、v0.0.2 のピンチズーム/ショートカット/40 バイト Win32 `INPUT` マーシャリング、v0.0.3 の Origin・Sec-Fetch-Site・Host ガード 403・CORS ヘッダー無し・ループバック住所形式・負の Content-Length 400・深いネスト JSON 400・`confirm` 厳格真偽値・URL 強化・M/Space/矢印キーのマッピング、v0.0.5 の IPv6 スロットル正規化・満杯時のロック倍加・重複 Content-Length 400・二重エンコード URL 400・`RemoteBackup` トークン既定除外/上限/マージ・`QuickChips` 区切り文字エスケープ・MAC 4 表記・WOL 失敗耐性・WCAG コントラスト・6 言語プレースホルダー一致）。 v0.0.6：互換案内・復元要約・HEAD 本文なし・31 桁 Content-Length 413・UTF-8 本文・Win32 入力直列化・スロットル並行/期限・`readHtmlTag` 512KB 超 HTML・`parseSha256File` 64 文字・prerelease/draft 拒否・PWA バックアップ往復（quickjs）・WCAG コントラスト。 v0.0.7: プロフィール編集/複製ヘルパーと状態キャプションのバージョン/RTT、`readHtmlTag` 1〜48 バイト分割・重なる接頭辞・300k の線形時間、JSON ネスト 64 制限（10 万深も安全）、最大バックアップ 43,463 B の往復と超過拒否、`PcProfiles` の衝突/複製、6 言語キー、WCAG コントラスト維持; Python: `AuthThrottle` の時計逆行・長期期限切れ、`/api/ping` の Origin/Host/Sec-Fetch-Site/トークン HTTP 境界、厳格なポート解析と cp1252 エラーコンソール、`_input_lock` 混合負荷とバッチ/タップ単位のロック、0.0.7 サーバーを PWA が受け入れ。 v0.0.8: 接続診断 6 言語・トークン非含有・行注入防止、PC プロフィール要約、`readHtmlTag` canonical/og:url/twitter:url 優先（8 種の分割）、厳格 sha256sum 行、`apkFileIntact`/`cleanupStaleApks`、バックアップ ネスト 64/10 万 安全・孤立サロゲート `\uXXXX`・UTF-8 バイト上限、ダイアログ配色フック・入力状態保持・`onDestroy` コールバック解放、WCAG コントラスト維持; Python: HEAD 401/403/404/429 無本文、`/api/ping` クエリ・トークン位置、`AuthThrottle` の繰り返し時計逆行、ASCII ストリームのコンソール、Win32 12 スレッド混合負荷、PWA `padremote-v0.0.8`・Unicode/サロゲートのバックアップ往復。 v0.0.9: PWA 接続診断コピー（トークン非含有・行注入防止）、バックアップ schema/exportedAt・最上位メンバーのみ・ネスト 64/65/10 万拒否・サロゲート `\uXXXX` 有効 UTF-8、AppUpdater `\u` 4 桁 hex と PadRemote 範囲の cleanup、Win32 並行音量一貫性と部分失敗状態; Python: `GET /api/ping`・HEAD 無本文・`AuthThrottle` 高水位・`parse_port_arg`・cp1252 コンソール、PWA quickjs 診断/バックアップ/360px、WCAG コントラスト維持。 v0.1.0：アプリ情報カード（権限 4 チップ・最小対応・保存済み PC バッジ）と書き出し数、`readHtmlTag` コメント/DOCTYPE/PI、引用内 `>`、線形スキャン（40 万属性・閉じない `</head`・2 万コメント）、予算 1..60 の断片 0、全角/アラビア `\u` 拒否、`RemoteBackup`/PWA ガード、PC サーバー境界、Win32 ロック、WCAG コントラスト再確認。 v0.1.1: 整数ノッチ繰り越し（12×0.1 → 1 ノッチ、総和不変）、`storeVerifiedApk` の PadRemote 接頭辞限定整理、シンボリックリンク（保留 APK にしない・リンクだけ削除・リンク先は不変）、`onConfigurationChanged` 再描画; Python: 8 回デコード fail-closed（1〜12 重エンコード `%0a` を拒否）、Host 全角ポート 403、非 `/api` への POST と本文付き OPTIONS·GET で接続を閉じる（応答は 1 つだけ）、20 万重 JSON 400、Win32 OSError 中の修飾キー全解放（コンボ・ズーム・`release_modifiers`・タップ）、PWA の 8 回 fail-closed URL ガード・切断中のドラッグロック解放と再接続時の再試行・整数ノッチスクロール。 v0.1.3：0 バイトストリーム `IOException`・`MAX_ZERO_READS` 16、keepName シンボリックリンク削除（対象は不変）、DOCTYPE 内部サブセット 1〜24 バイト分割と約 37 万文字の 7 バイト読み込みが線形（<2 秒）、診断 U+2028/U+2029 の行偽造防止、`Lang.format` 単一パス、`ProfileStatus.withServerInfo`；Python：config BOM 復旧・11 種の URL 不安全トークン再発行・64 KiB 超/バイナリ/空ファイル再発行、重複 CL（GET/HEAD/OPTIONS）1 応答で終了、空 TE 400/終了、重複 Host/Origin 403、40 KB 本文ドレイン後の応答完全受信、PWA 診断区切り文字・NaN タイムスタンプ・UTF-8 バックアップ上限（韓国語 9 万文字拒否）・`connLast` バージョン・回転/非表示時の未送信スクロール破棄。 v0.1.4: 先頭バイトから 5 秒の期限（ヘッダー・リクエスト行・本文の細切れ送信）で切断、64 接続超過は 503 非ブロッキング・スロット解放後 200、keep-alive 5.6 秒アイドル後の再利用とパイプライン 200、`config.json` シンボリックリンク先は不変・リンク差し替え・0600・一時ファイルなし、Win32 クリックのボタンアップ復帰・クリップボード 6 スレッド直列化（同時オープン最大 1）・電源例外 `backend_error`、PWA コピーボタン `✓ コピーしました` 切替・1.8 秒復元・失敗時はラベル維持、非表示中に止まったピング/移動の復帰後の再開; JVM: リンクされた updates ディレクトリ拒否・孤立 `.part` 6 時間境界・`readText`/`readDownloadBody` 0 バイトストリーム `empty read`・`parseSha256File` BOM/制御文字拒否・生 prefs getter 0 件スキャン・`copy_done_label` 6 言語・MainActivity/PWA ソース不変項。 v0.1.5: 偽 canonical（他の属性値・script・style・title・textarea 内）と偽 `</head>`（コメント・属性・スクリプト）を遮断、HTML5 混合マトリクスの全カット（1..1,046 B）一致、`isCanonicalElement` 属性パーサー、`updatesDirSafe` 親シンボリックリンク拒否、`.part` ちょうど 6 時間境界、`TextLimits`/`oneLine` サロゲート安全、`Lang.format` 単一パス再確認、バックアップ `lastBackupLine` 6 言語、コピーフィードバックの pause/resume/render とタブ非表示復元、`cutUnits`/`diagOneLine` 絵文字保持、PWA バックアップカード 1 行、`/setup` 非表示復元; Python: バッファ済みパイプライン要求が 5 秒期限で終了、`begin_request` バッファ判定、スレッド起動失敗でスロットを 1 回だけ返却（上限 2 の実要求 200）、70k URL 414 / ヘッダー 431、非 UTF-8 パス 404 / メソッド 501 / ヘッダー 200、U+2028/U+2029 ログ平坦化、Win32 `BaseException` と `GlobalAlloc`/`GlobalLock` → `BackendError`、PWA 絵文字カット / 非表示復元 / バックアップ 1 行（quickjs）。 v0.1.6: 属性値内の `<!--`/`<![CDATA[` 誤認の修正、複数トークンの `rel`、HTML5 数値文字参照（`U+FFFD`/windows-1252）、フォールバックスキャナーの全カット一致、`.part` 6 時間境界、サーバーのフレーミング/ガードを実 HTTP で再確認、PWA バックアップ変更ヒント（現在と同じ/その後変更あり、トークン非依存、旧書き出しはヒントなし）、`SafePrefs` 以外の生 getter 0 件。 v0.1.7: openFile O_NOFOLLOW+fstat S_ISREG+dup の TOCTOU、ハードリンク .part の対象保持、単一 NOFOLLOW の apkFileIntact、韓国語タイトル 1400 字、MAX_AT_MS 5 タイムゾーン 16 文字、C1 整理・エスケープ、RestoreDelta（増加・同一・内容変更・スタンプ）、6 言語、360dp トークン、0.25 秒ドレイン期限、ノンブロッキング 503、C1 ログ 32 文字。
- **実機未検証**：実際の Windows PC でのマウス/キーボード/クリップボード注入、実際のルーター・WOL 対応 PC での Wake-on-LAN マジックパケット受信（パケットとブロードキャスト先のみ JVM テストで検証）、実際の iPhone Safari PWA のタッチジェスチャー・バックオフ ピング・ネットワーク優先 SW、実機 OPD2515 でのプロフィール切替・MAC 入力・フォーカス復元・再生操作行、v0.0.5 の Android SAF バックアップファイル選択・PWA バックアップの保存/読み込み・360px 狭幅レイアウト・実機での色コントラスト。このビルド環境には Windows・iPhone・実機がありません。 v0.0.6：実際の旧版（0.0.5）PC サーバーでの互換案内、実 Windows での並行入力直列化と非 UTF-8 コンソール、実機での SAF 回転状態保持・復元結果カード・ダイアログ重複防止。 v0.0.7: 実機でのプロフィール編集ダイアログ・複製フロー・状態キャプションのバージョン/RTT 表示、実際の Windows PC での長文入力中のマウス応答と cp1252 stderr、実環境で時計が補正されたときのスロットル動作。 v0.0.8: 実機での接続診断コピーと要約行の表示、システムテーマ切替中の開いたダイアログ配色更新・回転/再生成後の入力フィールド保持、実際の Windows PC での 12 スレッド同時入力・破損した待機 APK の整理。 v0.0.9: 実機 iPhone Safari での PWA 接続診断コピーのクリップボードと 360px レイアウト、実際の Windows PC での並行音量変更・`SendInput` 途中失敗、実機 Android での schema 付きバックアップ出力/読み込み。 v0.1.0：実機 360dp での `アプリ情報` カードのチップ折り返しと書き出し結果トースト、実際の iPhone Safari での PWA 書き出しトースト数値。 v0.1.1: 実機での整数ノッチスクロールの感触・ドラッグロック中に切断→再接続した際の PC 左ボタン解放、実 Windows での OSError 時の修飾キー解放、接続を閉じるスマグリング境界。 v0.1.2: トークン再発行後の「トークンを確認」バッジと別タブのトークン自動反映、回転中の再アンカーとバックグラウンド復帰時のジェスチャー初期化、実際の IPv6 LAN での `/setup` QR/URL ペアリング。 v0.1.3: 実際の Windows PC での重複 Content-Length・空 Transfer-Encoding のスマグリング境界と残りバイトのドレイン、実際の iPhone Safari での回転・タブ非表示時の未送信スクロールノッチ破棄。 v0.1.4: 実際の Windows PC での 5 秒 slowloris 切断と 503 の体感、実アプリ・PWA・`/setup` の `✓ コピーしました` 表示と 1.8 秒後の復元、実際の iPhone Safari で長時間タブを隠して戻った後のピング/移動再開。 v0.1.5: 偽リンクの多い実ページでの canonical 選択、実機での回転・バックグラウンド復帰時のコピーフィードバック復元とバックアップカードの時刻表示、実 iPhone Safari でタブ切替後のコピーボタン復元。 v0.1.6: 実際のウェブページでのフォールバックリンク選択（属性値に `<!--` があるページ）と、実機でバックアップ後に PC・チップ・設定を変えたときの「現在と同じ」→「その後変更あり」表示。 v0.1.7: Os.open(O_NOFOLLOW)·Os.fstat·ParcelFileDescriptor.dup で開いた更新 APK のインストール画面、ハードリンク .part 防御の体感、実機での復元要約段落の 360dp 折り返し・回転保持。

## クレジット · ライセンス

- GPL-3.0-only。UI デザインシステムは PadFont/PadCTS を通じて [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）から適応しました — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
