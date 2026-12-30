<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

讓同一 Wi-Fi 下的 Android 裝置或 iPhone 成為 Windows 電腦的觸控板與媒體遙控器，還能傳送剪貼簿文字和連結。請只在可信任的網路使用，並妥善保管配對網址與 QR 碼。

<div align="left">

- 最新版本：**v0.1.36**（`versionCode 46`）· 套件 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 下載：[Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.36.apk`、`PadRemote-0.1.36.apk.sha256`、`PadRemote-pc-server.zip`
- 簽署憑證指紋（SHA-256）：`f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release，RSA 2048，僅 v3）
- v0.1.36 變更：**依平均速度的剩餘時間（`正在下載 45% · 621 KB / 1.0 MB · 剩餘約 3 秒`；不足 1 秒、已完成、chunked、超過 1 小時、重試時省略）· [刪除檔案] 確認視窗（檔名 · 十進位大小 · SHA-256 前 12 位 + 警告，再按一次才刪除）· 記錄 3 筆以上摺疊（`檢查 N 筆(成功率 P%) · 下載 N 筆(成功率 P%)` · [展開記錄]/[收起記錄]，診斷按鈕保留在外）· 統一 [記錄摘要] 對話框（[複製] · [分享] · [關閉]，正文可選取）· 下載結果計數列（`成功 1 · 取消 1 · 失敗 1 · SHA-256 不符 ×1`）與診斷 `下載次數` 列 · 待安裝 APK SHA-256 快取（`ShaMatchCache`）與 NOFOLLOW 驗證 · 成功詳情簽章金鑰列（`待安裝 APK 簽章金鑰 · f6f996bc…9d19d2 · 一致`）· 深度稽核（待安裝 APK SHA 比對 · `sha256File` NOFOLLOW · `resolveApk` 拒絕連結 · PWA 配對網址/連線表單權杖驗證）** · 4 個權限 · 原 v3-only 簽章金鑰 · 純白/黑純色背景 · 實際 GitHub 302 `Location` 通過 · 6 位配對碼 — [CHANGELOG.md](CHANGELOG.md)

</div>

## 快速開始

### 1) Windows PC
<div align="left">

1. 解壓縮 `PadRemote-pc-server.zip`，執行 `start-windows.bat`（或 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. 主控台顯示 **Pairing URL** 與 **QR 碼**，PC 瀏覽器開啟設定頁面（`/setup`）。
3. 使用期間保持視窗開啟。（需要 Python 3.9+，不需安裝任何額外套件。）

</div>

### 2) iPhone
在 Safari 開啟 QR/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 加入主畫面**。

### 3) Android（OPD2515 等）
安裝 `PadRemote-0.1.36.apk` → **連線 · 設定 → PC 連線**：整段貼上配對 URL，或輸入 IP · 連接埠 · 代碼 → **連線**。

### 1. 觸控板
<div align="left">

- 大型觸控畫布：單指移動、輕點=左鍵、雙擊=連按兩下、雙指拖曳=捲動、雙指輕點=右鍵

</div>

<div align="left">

- **雙指縮放**：兩指張開或捏合即向 PC 傳送 **Ctrl+滾輪** 縮放

</div>

### 2. 媒體 · 傳送
<div align="left">

- **媒體控制**：上一首 / 播放·暫停 / 下一首 + **4 個播放操作鍵**：後退 5 秒（`←`）· 播放/暫停（`Space`）· 前進 5 秒（`→`）· M 靜音（`M`）（YouTube·Netflix）
- **音量**：靜音 / − / + / 滑桿
- **剪貼簿 · 連結傳送**：傳送文字/連結到 PC、在 PC 直接開啟 URL、取得 PC 剪貼簿、最近傳送項目

</div>

<div align="left">

- **PC 電源**：螢幕鎖定 / 關閉螢幕 / 睡眠 / 重新啟動 / 關機 — 重新啟動與關機一律先顯示不透明確認對話框

</div>

### 3. 連線 · 設定
<div align="left">

- **儲存的 PC 設定檔**：最多儲存 12 台 PC，點按晶片一鍵切換名稱·主機·連接埠·代碼·MAC；`儲存目前 PC`、刪除、v0.0.2 單 PC 設定自動遷移

</div>

<div align="left">

- **Wake-on-LAN（選用）**：輸入 MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）後點按 **喚醒 PC（WOL）** — 純 Java UDP 魔術封包（102 位元組，UDP 9），不新增權限

</div>

<div align="left">

- **JSON 備份 · 還原（v0.0.5）**：在 PC 連線卡片中，`匯出備份` / `匯入備份` 將已儲存的 PC 設定檔（最多 12 個）、快速 URL 晶片、快速鍵晶片與觸控板設定（游標/捲動靈敏度、點按點擊、自然捲動、觸覺回饋）存成或還原自一個 JSON 檔案。`備份中包含代碼` 預設關閉（不會把配對代碼寫入檔案），不帶代碼匯入時同一 PC 的現有代碼會保留。Android 使用系統檔案選擇器（不新增儲存權限），PWA 透過檔案下載/選擇操作，兩者格式互通。

</div>

## 安全性

<div align="left">

- 所有 `/api/*` 都需要 **配對代碼**（每次安裝隨機產生一次，存於 `%APPDATA%\PadRemote\config.json`），以 `X-PadRemote-Token` 標頭傳送並用**定時比較**驗證。缺少或錯誤回傳 401。
- 預設只綁定區網（`0.0.0.0:8765`）。**僅在可信任的家用 Wi‑Fi 使用**，切勿用路由器連接埠轉送開放到網際網路。
- 顯示 QR 碼與代碼的 `/setup` 頁面**僅限本機存取**（回送位址 IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 對應 `::ffff:127.0.0.1`，以 `ipaddress` 判定，以及本機自身的綁定/網卡位址 `AccessPlan.is_same_pc`）。

</div>

<div align="left">

- 「在 PC 開啟 URL」**只允許 `http://` 與 `https://`** — `file://`、`cmd://`、`javascript:`、`data:` 等都會被應用程式與伺服器雙方拒絕。反斜線（`http://host\@evil`）、零寬/雙向等不可見 Unicode 格式字元、C1 控制字元和超出範圍的連接埠同樣拒絕。
- 重新啟動與關機在 API 層必須帶 JSON 布林值 `"confirm": true`（`"true"`、`1` 均無效），否則回傳 400；應用程式/PWA 一律先顯示不透明確認對話框。
- Android 權限恰好四個：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。無 root、無 hook、無前景服務。

</div>

<details>
<summary>建置與測試</summary>

## 組成

| 元件 | 位置 | 說明 |
|---|---|---|
| Windows PC 伺服器 | `pc-server/` | 僅使用 Python 3.9+ 標準函式庫（零第三方套件）。透過 Win32 `ctypes` 實際控制滑鼠移動/點擊/捲動、鍵盤、音量與媒體鍵、剪貼簿讀寫、開啟 URL、螢幕鎖定/關閉/睡眠/重新啟動/關機。在主控台與設定頁面顯示 QR 碼與區網 IP。提供 `start-windows.bat` / `setup-windows.ps1` 一鍵啟動。 |
| iPhone 網頁應用程式（PWA） | `pc-server/web/` | 直接由 PC 伺服器提供。含 `manifest.webmanifest`、iOS 加入主畫面、三個分頁（觸控板 · 媒體/傳送 · 連線/設定）、純中性淺色/深色。 |
| Android 平板應用程式 | `src/` → `PadRemote-0.1.36.apk` | PadFont/PadCTS v1.2.2+ 液態玻璃框架（三分頁浮動底座、5 種應用程式圖示、應用程式內更新）。 |

## PC 伺服器 API（皆需 `X-PadRemote-Token` 標頭）

| 方法 · 路徑 | 內容 | 說明 |
|---|---|---|
| `GET /api/status` | – | PC 名稱、版本、平台 |
| `GET /api/ping` | – | v0.0.6：`serverVersion`·`apiVersion`·`capabilities`·`pong`（舊版伺服器回傳 405） |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | 相對移動游標（px） |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | 點擊 |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | 按下/放開（拖曳鎖定） |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | 滾輪捲動 |
| `POST /api/mouse/zoom` | `{"delta":2}` | 雙指縮放 — Ctrl+滾輪，每格 1 檔（限 ±10） |
| `POST /api/key` | `{"action":"ctrl_c"}` 或 `{"action":"type","text":"..."}` | 白名單按鍵/快速鍵、輸入文字 · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | 媒體鍵 |
| `POST /api/volume` | `{"value":40}` | 音量（逐步按鍵） |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | 讀寫 PC 剪貼簿 |
| `POST /api/openurl` | `{"url":"https://..."}` | 以 PC 預設瀏覽器開啟（僅 http/https） |
| `POST /api/power` | `{"action":"lock","confirm":false}` | 鎖定/關閉螢幕/睡眠（重新啟動、關機需 confirm=true） |

## 從原始碼建置

<div align="left">

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0，不使用 Gradle）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 測試（JVM 8,677 項檢查 + Python 404 個測試）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# 單獨執行 PC 伺服器（開發用；非 Windows 主機上輸入控制回傳 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## 致謝 · 授權

<div align="left">

- GPL-3.0-only。UI 設計系統經由 PadFont/PadCTS 改編自 [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）——見 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

</div>

[舊版說明](https://github.com/WaraGe/PadRemote/blob/c66e30f822858588bdbea8b01ad0d7fad61e75f7/README.zh-TW.md)

<details>
<summary>其他連結</summary>

[CHANGELOG.md](CHANGELOG.md)

</details>

</div>
