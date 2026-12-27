# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**只靠一個 Wi‑Fi，把 PC 當作觸控板、遙控器與剪貼簿/連結傳送工具** — Windows PC 搭配伺服器（只用 Python 標準函式庫）、由 PC 直接提供的 iPhone 網頁應用程式（PWA），以及與 PadFont、PadCTS 同一套液態玻璃框架的 Android 平板應用程式。

- 最新版本：**v0.1.15**（`versionCode 25`）· 套件 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 下載：[Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.15.apk`、`PadRemote-0.1.15.apk.sha256`、`PadRemote-pc-server.zip`
- 簽署憑證指紋（SHA-256）：`f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release，RSA 2048，僅 v3）
- v0.1.15 變更：連線品質一行現在附帶最近成功樣本的最小~最大延遲範圍、抖動與樣本數（`12ms · 양호 · 평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)`，不足 2 個樣本時只顯示摘要；Remotle Jitter 基準）。已固定的快捷鍵晶片新增一眼可見的數量·順序行（`고정한 단축키 3/8 · 순서: …`）、點按即解除的編輯模式和帶確認視窗的 `전체 초기화`（Android·PWA，360dp 換行安全）。交叉安全稽核讓診斷報告遮蔽 lowerCamelCase 秘密鍵（`accessToken=`、`refreshToken=`、`clientSecret=`、`idToken=`、`myPassword=`、`sessionId=`、`xApiKey=`、`privateKey=`）並保留 `mytoken=` / `privacy key`，`AppUpdater`·`RemoteProtocol` 透過 `isVersionToken` 拒絕無數字標籤（`"v"`、`"vv"`、`"v-"`、`"v."`），並修復了 `ConnectionQuality.addSample`、PWA RTT 計時、`qualityValidSamples` 的額外缺陷 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.15 變更：PC 連線品質一行摘要 — 在連線徽章下方顯示目前延遲（`12ms · 양호` / `85ms · 보통` / `210ms · 느림`），並與最近 5 次成功的中位數比較，附上 `평소 12ms`（平時 12ms）或 `평소보다 느림`（比平時慢）（`ConnectionQuality`，RustDesk 品質監視器 · Remotle 基準）。連線失敗時以一行說明最可能的原因（代碼、PC 睡眠、防火牆、同一 Wi‑Fi、伺服器錯誤），並在下方提供 `빠른 재연결`（快速重連）按鈕執行一鍵復原（Android · PWA，360dp 自動換行）。交叉安全與解析器稽核：診斷報告現在會遮蔽帶前綴的秘密金鑰（`access_token=`、`refresh_token=`、`client_secret=`、`id_token=`、`my_password=`、`x-api-key`、`x-session-id`，Android · PWA）；`AppUpdater` JSON 拒絕非字串的 `tag_name`/資源欄位、非布林 `prerelease`/`draft` 與 `1e999`（Infinity）；`RemoteBackup`、`RemoteProtocol` 也會拒絕非有限數字與缺少/多餘逗號。PWA 一鍵復原的延遲現在只計算 `/api/status` 一次往返 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.13 變更：快捷鍵預設 — 鍵盤卡片頂端新增一行精簡預設列（`Alt+Tab`、`Win+Shift+S` 截圖、`Ctrl+C`/`V`、顯示桌面、媒體上一首/播放/下一首）與多螢幕預設（`Win+Shift+←/→` 移動目前視窗、`Win+P` 顯示模式）。360dp 手機可橫向捲動，平板橫向一行放滿，所有組合只使用 PC 伺服器已允許的按鍵表（`parse_combo_action`）。長按預設可固定為「我的快捷鍵晶片」（Unified Remote Quick Actions 基準，Android + PWA）。交叉安全稽核：`AppUpdater`/`RemoteBackup` 的 JSON 解析器依 RFC 8259 拒絕 `01`、`1.`、`.5`、`+1` 等非標準數字，`RemoteProtocol` 伺服器回應解析器採用同樣嚴格的數字與跳脫規則；診斷報告會遮蔽 `"password":"…"` 這類引號包住的鍵值以及 `cookie`、`session_id`、`Cookie:` 標頭。版本比較忽略阿拉伯文/全形數字、超長數字不溢位（`compareNumeric`），並修正了預發布順序（`beta.2 < beta.10`） — [CHANGELOG.md](CHANGELOG.md)
- v0.1.12 變更：交叉稽核與即時重排 — 更新器 JSON 解析器依 RFC 8259 拒絕字串內的原始控制字元（U+0000–U+001F），診斷報告會把 PEM 私鑰區塊（`-----BEGIN … PRIVATE KEY-----`，含截斷區塊與 PGP）遮罩為 `[REDACTED]`，並先移除未配對的代理項。下載進度不再因 `done*100` 溢位 Long（改以 `AppUpdater.progressPercent` 計算，顯示 99%），APK 提供者的 projection 會丟棄 NBSP、全形空白、BOM、零寬等不可見欄名。平板（≥600dp）上的直向卡片/對話框按鈕改為內容寬度膠囊（WRAP_CONTENT）；對話框開啟時更改系統字體大小或螢幕密度，會依 1.25/1.2 倍上限重新計算對話框文字並重新量測視窗（`refitActiveDialogText` · `resizeActiveDialog`），旋轉/縮放時對話框寬度跟隨新螢幕。PWA 同步了 PEM 遮罩、13 位以上 hex MAC 完整遮罩與寬螢幕 `.btn.full` 膠囊 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.11 變更：按鈕與對話框字級全面稽核 — 對話框標題 20→17sp、內文 15→14sp、按鈕 15sp/50dp→14sp/40dp、內距 28→20dp，頁面按鈕 50→40dp、按鍵格線 48→40dp（12sp）、選擇格 46→40dp；系統字體縮放僅在對話框按 1.25 倍、按鈕/標題按 1.2 倍生效（UiScale · Views.cappedText · sizeDialogText）。更新對話框摘要依目前螢幕截斷（手機約 320 字、平板上限 480 字，取消固定 700 字），平板橫向按鈕列限制為 420dp（CappedRow），8 個設定分組標題改為 14sp 兩行換行 + 11sp 狀態。PWA 按鈕 40px/14px、確認窗 85dvh 可捲動（內距 20px、標題 17px/內文 14px）。修正：summarizeBody 清理 Markdown 分隔線、DiagnosticReport.maskMac 不再洩露 13 位以上 hex 的前 6 位、PWA 日光節約日期計算、連線測試後刷新徽章、下載進度最後 100% 不再遺失 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.10 變更：配對權杖預設以 `••••` 遮蔽，只能透過 `보기`/`숨기기` 顯示原文，並提供 `토큰 복사` 按鈕。連線卡片顯示 `마지막 연결 · 오늘 01:20` / `연결 기록 없음`，連線失敗時提供**一鍵復原**按鈕並指出最明確的下一步（檢查權杖 · 同一 Wi‑Fi/防火牆 · 已儲存 MAC 時喚醒 PC(WOL) · 重試）。備份檔案在套用前嚴格檢查 schema、version、型別、大小與巢狀深度，顯示確切的錯誤欄位與原因，失敗時不寫入任何內容。`진단 로그 내보내기` 複製已移除權杖、認證標頭、配對 URL 機密並遮蔽 MAC 與 IP 末段的報告。Android 更新以 `.part` 檔案串流寫入並顯示進度（`42% · 0.4 / 1.0 MB`），在替換舊 APK 前驗證大小與 SHA-256，失敗時提供 `다시 시도` 設定分頁改為 8 個可折疊群組（連線 PC · 觸控板 · 主題 · Liquid Glass · 語言 · 圖示 · 更新 · 應用程式資訊），預設全部收起，右側顯示即時狀態（`연결됨 · 12ms`、`감도 100/100%`、`하단 50% · 카드 20%`、`v0.1.10 · 권한 4개`），一次只展開一個群組（PWA 同樣改為 5 個群組）。修正了更新權限說明中錯誤的「3 個監視權限 / 共 5 個 / 鉤子」、簽章不一致說明中的 KernelSU 以及 PWA 設定簡介中 Android 專屬項目的文案。 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.9 變更：Android 所有對話框（名稱、設定檔編輯、確認）改為標題 + 可捲動本文 + 固定底部按鈕的結構，並以螢幕高度的 85% 為上限（ScreenFit），在 360 dp 手機橫向或鍵盤彈出時取消/儲存/確認按鈕也始終可見。全面屏（edge-to-edge）頁面補上鍵盤（IME）內距，編輯中的輸入框會捲動到鍵盤上方；"傳送到 PC"、修飾鍵鎖定等重繪後仍保留焦點與鍵盤。Windows setup-windows.ps1 修正了只安裝 python 時引數被錯誤展開（反序範圍 1..0）的問題，start-windows.bat 改為逐一檢查啟動器版本並跳脫 echo 括號，-Firewall 會更換不同連接埠的規則，主控台與 /setup 在找不到 LAN IP 時顯示警告，/setup 增加了「無法連線時請檢查」清單。PWA 修正了橫向瀏海 Safe Area 與主題色 meta — [CHANGELOG.md](CHANGELOG.md)
- v0.1.8 變更：應用程式更新器比照 HTML5 只在 `<` 後為 ASCII 字母時開啟標籤（`<3 <link …>` 的 `<3` 是文字），`</3 …>` 視為到第一個 `>` 的偽註解跳過，`</>` 不產生任何內容；標籤名稱比較到空白 / `/` / `>` 的完整範圍，`<link<link …>`、`<link2 <link …>`、`</link <link …>` 裡的假 `<link>` 無法再搶走 canonical。`rel` 僅以 HTML5 空白分詞並只折疊 ASCII 大小寫（`ı`、`İ`、克耳文 `K` 不再等於 i/k，結尾的垂直定位字元不再被 trim 掉）。PC 伺服器的 `Host`/`Origin` 只修剪 SP/HTAB，`Host` 連接埠僅接受 1~5 位 ASCII 數字（1~65535），允許的主機名稱僅 ASCII 且最多一個結尾句點，`AuthThrottle` 在 NaN/無限時鐘下仍維持鎖定。為已儲存 PC、主題、分頁、修飾鍵按鈕與 PWA 主題選擇強化選取狀態無障礙（`setSelected`、`aria-pressed`）— [CHANGELOG.md](CHANGELOG.md)
- v0.1.7 變更：提供更新 APK 的 `UpdateProvider.openFile` 只用 `O_NOFOLLOW` 開啟一次，確認 `fstat` 的 `S_ISREG` 後才交出 `ParcelFileDescriptor.dup`（移除重新開啟路徑的 TOCTOU）；`storeVerifiedApk` 會先刪除殘留（包含與其他檔案硬連結）的 `.part` 再複查；`apkFileIntact` 以一次 `NOFOLLOW_LINKS` `FileChannel` 開啟並在同一通道讀取。備份的 `exportedAt` 受 `MAX_AT_MS`（UTC+14 也是 9999 年、16 字元）限制，C1 控制字元（U+0080–U+009F）會被整理並跳脫。PC 伺服器的殘餘位元組排空共用 0.25 秒一個期限，超過 64 個連線以非阻塞 503 拒絕。還原備份後結果卡片會附上 `還原前本機` 的差異摘要 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.6 變更：應用程式更新器的後備連結掃描器不再把標籤引號屬性值裡的 `<!--`、`<![CDATA[`、`<!DOCTYPE`、`<?`（如 `<div title="<!--">`）誤認為標記，後面的真實 `/releases/tag/` 連結不再遺失；多詞 `rel`（`canonical alternate`、`alternate canonical` 等）與 HTML5 數字字元參照（無效碼位轉為 `U+FFFD`，C1 依 windows-1252 對應）比照瀏覽器處理。備份卡片的「上次 JSON 備份」一行會附上與匯出內容（PC、晶片、設定）比較的「與現在相同 / 之後有變更」提示 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.5 變更：應用更新器像 HTML5 分詞器一樣讀取標籤與屬性，其他屬性值或 `<script>`/`<style>`/`<title>`/`<textarea>` 字串裡的假 `rel='canonical'`、註解/屬性值/指令碼裡的假 `</head>` 不再壓過真正的 canonical 連結（任意分塊切點結果一致）。已緩衝首位元組的管線請求從請求開始就計 5 秒期限；工作執行緒啟動失敗時不會把其他連線的並行槽位重複釋放。連線診斷與標籤/晶片/歷史截斷不會把 emoji（代理對）切成兩半，Android 與 PWA 的 `✓ 已複製` 按鈕在背景、旋轉、隱藏分頁時立即復原，備份卡片顯示 `上次 JSON 備份：12月26日 16:05（剛剛） · 已儲存 PC 2 台` 一行 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.4 變更：PC 伺服器 slowloris 防護（從請求首位元起 5 秒整請求期限）與 64 個並行連線上限（超出立即 503 `server_busy` 非阻塞拒絕）、`config.json` 符號連結防護與獨占暫存檔原子寫入、Win32 點擊/剪貼簿/睡眠例外安全復原、更新器拒絕連結的 `updates` 目錄·6 小時以上孤立 `.part` 清理·0 位元組串流防護·SHA-256 行嚴格檢查、複製按鈕 `✓ 已複製` 回饋（Android·PWA·PC `/setup`）— [CHANGELOG.md](CHANGELOG.md)
- v0.1.3 變更：強化 PC 伺服器請求走私邊界（重複 Content-Length、空值 Transfer-Encoding 標頭、重複 Host/Origin 一律拒絕，連線關閉時排空殘留位元組），損壞 `config.json` 復原（容忍 BOM、過大/二進位檔案與 URL 不安全代碼重新簽發），0 位元組串流不再讓更新器無窮迴圈，`cleanupStaleApks` 不再保留與 keepName 同名的符號連結，診斷區塊整理 Unicode 行分隔字元（U+2028/U+2029），`Lang.format` 改為單次掃描替換，「上次成功」列顯示 PC 伺服器版本與 ping 延遲 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.2 變更： 更新器 HTML5 空註解（`<!-->`、`<!--->`）與 `--!>`、CDATA 跳過修正，SharedPreferences 型別安全讀取（`SafePrefs`），PC 代碼檔更穩健（非物件 JSON 或數字代碼重新簽發、每行程暫存檔原子替換）與 IPv6 配對 URL 方括號，狀態徽章「請檢查代碼」並自動採用其他分頁儲存的新代碼，拖曳中旋轉螢幕不再讓游標跳飛 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.1 變更：滾動整刻度攜帶（低速滾動不再被 PC 的四捨五入吞掉，Android 與 PWA）、連線中斷時拖曳鎖定釋放失敗會在重新連線後自動放開 PC 左鍵、阻止 4 重以上百分比編碼的開啟網址繞過（伺服器與 PWA 最多解碼 8 層後判為不安全）、未讀取請求主體的回應關閉連線（防請求走私）且 Host 連接埠只接受 ASCII 數字、Win32 修飾鍵釋放在任何例外下都放開、更新器的 .part 清理範圍與符號連結保護 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.0 變更：連線 · 設定最下方的 `應用程式資訊` 卡片（版本 v0.1.0、4 項請求權限晶片、最低相容 PC 伺服器 v0.0.6 以上、已儲存 PC 數徽章），備份匯出結果提示顯示實際儲存的 PC 設定/晶片數量，最終回歸稽核（`readHtmlTag` 跳過 HTML 註解·DOCTYPE·處理指令、保護引號內的 `>`、非線性掃描線性化、截斷預算不返回碎片標籤、`\u` 僅 ASCII 4 位十六進位、`RemoteBackup`·PWA `app.js` 守衛、PC 伺服器邊界再確認）— [CHANGELOG.md](CHANGELOG.md)
- 授權：GPL-3.0-only

## 組成

| 元件 | 位置 | 說明 |
|---|---|---|
| Windows PC 伺服器 | `pc-server/` | 僅使用 Python 3.9+ 標準函式庫（零第三方套件）。透過 Win32 `ctypes` 實際控制滑鼠移動/點擊/捲動、鍵盤、音量與媒體鍵、剪貼簿讀寫、開啟 URL、螢幕鎖定/關閉/睡眠/重新啟動/關機。在主控台與設定頁面顯示 QR 碼與區網 IP。提供 `start-windows.bat` / `setup-windows.ps1` 一鍵啟動。 |
| iPhone 網頁應用程式（PWA） | `pc-server/web/` | 直接由 PC 伺服器提供。含 `manifest.webmanifest`、iOS 加入主畫面、三個分頁（觸控板 · 媒體/傳送 · 連線/設定）、純中性淺色/深色。 |
| Android 平板應用程式 | `src/` → `PadRemote-0.1.15.apk` | PadFont/PadCTS v1.2.2+ 液態玻璃框架（三分頁浮動底座、5 種應用程式圖示、應用程式內更新）。 |

## 功能（三個分頁，區塊分明）

### 1. 觸控板
- 大型觸控畫布：單指移動、輕點=左鍵、雙擊=連按兩下、雙指拖曳=捲動、雙指輕點=右鍵
- 專用按鈕列：**左鍵 / 捲動（模式）/ 右鍵**
- **拖曳鎖定**（保持左鍵按住）、連線狀態徽章、可收合的**靈敏度調整**
- **雙指縮放**：兩指張開或捏合即向 PC 傳送 **Ctrl+滾輪** 縮放
- **延遲（RTT）徽章 · 自動重連**：狀態徽章顯示往返延遲（ms），Wi‑Fi 中斷後每隔幾秒自動重連

### 2. 媒體 · 傳送
- **媒體控制**：上一首 / 播放·暫停 / 下一首 + **4 個播放操作鍵**：後退 5 秒（`←`）· 播放/暫停（`Space`）· 前進 5 秒（`→`）· M 靜音（`M`）（YouTube·Netflix）
- **音量**：靜音 / − / + / 滑桿
- **剪貼簿 · 連結傳送**：傳送文字/連結到 PC、在 PC 直接開啟 URL、取得 PC 剪貼簿、最近傳送項目
- **快速 URL 晶片（v0.0.4）**：可儲存最多 8 個 http(s) 位址，點按即在 PC 瀏覽器中開啟（沿用同一 URL 白名單與伺服器驗證）
- **鍵盤 · 快速鍵**：傳送文字，Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 方向鍵 / **顯示桌面 · F11 全螢幕 · Ctrl+W 關閉分頁 · Ctrl+Shift+T 還原分頁 · Alt+F4 關閉視窗**
- **修飾鍵鎖定 · 快速鍵晶片（v0.0.4）**：開啟 Ctrl / Shift / Alt / Win 後按下一個鍵（A–Z · 0–9 · 方向鍵 · Tab…），會以一次組合請求送出（Ctrl+A、Shift+Tab…）。送出一次後自動解除，`解除鎖定` 會釋放 PC 上卡住的修飾鍵；長按任意鍵可固定為快速鍵晶片
- **PC 電源**：螢幕鎖定 / 關閉螢幕 / 睡眠 / 重新啟動 / 關機 — 重新啟動與關機一律先顯示不透明確認對話框

### 3. 連線 · 設定
- **儲存的 PC 設定檔**：最多儲存 12 台 PC，點按晶片一鍵切換名稱·主機·連接埠·代碼·MAC；`儲存目前 PC`、刪除、v0.0.2 單 PC 設定自動遷移
- **PC 連線**：IP · 連接埠 · 代碼（可整段貼上配對 URL）、連線 / 中斷 / 測試連線、複製 PC 伺服器啟動命令
- **Wake-on-LAN（選用）**：輸入 MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）後點按 **喚醒 PC（WOL）** — 純 Java UDP 魔術封包（102 位元組，UDP 9），不新增權限
- **Wake-on-LAN 提示改良（v0.0.4）**：每個目標送出 3 次魔術封包，並依結果提供原因提示（未連同一 Wi‑Fi / 通訊端失敗 / 已送出——請檢查 BIOS WOL、有線網路、快速啟動）
- **JSON 備份 · 還原（v0.0.5）**：在 PC 連線卡片中，`匯出備份` / `匯入備份` 將已儲存的 PC 設定檔（最多 12 個）、快速 URL 晶片、快速鍵晶片與觸控板設定（游標/捲動靈敏度、點按點擊、自然捲動、觸覺回饋）存成或還原自一個 JSON 檔案。`備份中包含代碼` 預設關閉（不會把配對代碼寫入檔案），不帶代碼匯入時同一 PC 的現有代碼會保留。Android 使用系統檔案選擇器（不新增儲存權限），PWA 透過檔案下載/選擇操作，兩者格式互通。
- **還原結果摘要 · PC 伺服器相容提示（v0.0.6）**：匯入備份後，卡片顯示 PC 設定檔、URL 晶片、快速鍵晶片的新增/更新/略過數量及略過原因（無效項、重複、超出上限）。連線時讀取 `GET /api/ping` 的版本與功能旗標，PC 伺服器低於 v0.0.6 時顯示更新提示。
- **設定檔編輯 · 複製 · 伺服器版本/RTT（v0.0.7）**：用目前設定檔的 `編輯` 在同一個視窗修改名稱、IP、連接埠（與其他設定檔相同的位址·連接埠會被拒絕），`複製` 產生新名稱的副本並可存成另一台 PC 的位址。設定檔狀態說明也會顯示從 `GET /api/ping` 取得的 PC 伺服器版本與往返延遲（ms）（例："• 家裡 PC — 剛剛已連線 · v0.0.7 · 12 ms"）。
- **複製連線診斷 · 已儲存 PC 摘要（v0.0.8）**：按下 PC 連線卡片的 `複製連線診斷` 會一次複製應用程式版本、PC 位址:連接埠、連線狀態、PC 伺服器版本與相容性（最低 v0.0.6）、狀態/ ping RTT（ms）以及上次成功·上次失敗時間——**配對代碼連產生器參數都不是，因此絕不會包含在文字中**。已儲存 PC 晶片上方顯示一行摘要，例如"已儲存 3 個 · 最近連線：家裡 PC（剛剛）"。
- **PWA 複製連線診斷 · 備份中繼欄位（v0.0.9）**：PWA（PC 伺服器 `web/`）的連線 · 設定 → PC 連線卡片也加入 `연결 진단 복사` 按鈕，複製與 Android 相同的 8 行診斷區塊（應用程式版本 v0.0.9 (PWA)、PC 標籤/位址:連接埠、連線狀態、PC 伺服器版本與相容性、狀態 RTT、上次成功/上次嘗試）。產生器只接受一般值，代碼連參數都不是，並把標籤與錯誤標籤中的控制字元/換行整理為一行，防止偽造行。Android `RemoteBackup` 與 PWA 備份 JSON 寫入 `schema: "PadRemote.backup.v1"` 和 `exportedAt`（ms），沒有 `schema` 的舊 v1 備份仍可匯入，其他 `schema` 值被拒絕。
- **應用程式資訊卡片 · 備份匯出結果（v0.1.0）**：連線 · 設定最下方新增 `應用程式資訊` 卡片，一覽應用程式版本（v0.1.0）、4 項請求權限（`INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`）換行晶片、最低相容 PC 伺服器（v0.0.6 以上）和已儲存 PC 數徽章（`已儲存 PC N/12`）。匯出備份 JSON 時，提示列與結果說明會顯示實際寫入的 PC 設定與晶片數（如「已儲存 PC 設定 2 個、晶片 3 個。」）；PWA 匯出提示也顯示相同數量。
- **滾動攜帶 · 斷線安全（v0.1.1）**：滾輪增量以整刻度傳送並把餘數帶到下一次移動，低滾動靈敏度下慢慢拖也不再被 PC 四捨五入成 0（Android 的 `TrackpadMath.carryWheel`、PWA 的 `takeWheel`）。拖曳鎖定期間因連線中斷導致左鍵放開失敗時，重新連線成功的一刻會自動放開 PC 的左鍵。
- **檢查代碼徽章 · 旋轉安全（v0.1.2）**：PC 伺服器代碼變更後請求回傳 401 時，狀態徽章直接顯示**請檢查代碼**而不是籠統的斷線；其他分頁或新配對連結儲存的新代碼會在回到該分頁時自動採用。旋轉螢幕或從背景返回時不會再讓游標大幅跳動（PWA）。
- **複製 ✓ 回饋（v0.1.4）**：連線 · 設定的 `複製 PC 伺服器執行命令`·`複製連線診斷` 按鈕（Android·PWA）與 PC `/setup` 頁面的 `複製配對 URL`·`複製代碼` 按鈕在複製成功後變為 `✓ 已複製` 並維持 1.8 秒；失敗時絕不假裝成功，只提示失敗。
- **備份時間戳一行（v0.1.5）**：PC 連線卡片的備份區顯示一行 `上次 JSON 備份：… · 已儲存 PC N 台`。匯出真正成功後記住時間（Android `SafePrefs` 的 `long`，PWA `localStorage`）；從未備份顯示「尚未備份」。
- **備份變更提示（v0.1.6）**：PC 連線卡片的「上次 JSON 備份」一行比較上次匯出內容的指紋（PC 設定、URL/快捷鍵晶片、觸控板設定，不含代碼）與目前設定，相同則顯示 ` · 與現在相同`，有變化則顯示 ` · 之後有變更`（Android · PWA）。
- **按鈕與對話框字級稽核（v0.1.11）**：40dp 按鈕、17/14sp 對話框、20dp 內距、1.25/1.2 倍字體縮放上限（UiScale）、依螢幕截斷的更新摘要、420dp 平板按鈕列、兩行設定標題、PWA 40px 按鈕 / 85dvh 捲動確認窗、精簡 PC /setup。
- **延遲範圍·抖動 · 固定快捷鍵晶片管理（v0.1.15）**：連線品質行附帶最近樣本的 `8~19ms` 範圍、`흔들림 3ms` 抖動與 `표본 5개`（`ConnectionQuality.minMs`·`maxMs`·`jitterMs`·`sampleCount`），已固定的快捷鍵晶片新增數量·順序狀態行與 `칩 편집 (원탭 해제)`、`전체 초기화`（確認視窗）按鈕（Android·PWA）。
- **連線品質一行摘要 · 快速重連（v0.1.14）**：在觸控板狀態徽章下方與 PC 連線卡片顯示 `12ms · 양호` / `85ms · 보통` / `210ms · 느림`，並與最近 5 次成功的中位數比較（`평소 12ms` / `평소보다 느림`，`ConnectionQuality`）。失敗時顯示原因提示（代碼、PC 睡眠、防火牆、同一 Wi‑Fi）與 `빠른 재연결` 按鈕（Android · PWA）。
- **快捷鍵預設 · 多螢幕（v0.1.13）**：鍵盤卡片頂端的一列精簡預設（`Alt+Tab` · `Win+Shift+S` 截圖 · `Ctrl+C`/`V` · 顯示桌面 · 上一首/播放/下一首）與多螢幕預設（`Win+Shift+←/→` 移動視窗 · `Win+P` 顯示模式）。預設列可橫向捲動，360dp 下不換行、不截斷，長按可固定為我的快捷鍵晶片（Android + PWA）。
- **交叉稽核與即時重排（v0.1.12）**：更新器 JSON 解析器拒絕原始控制字元（RFC 8259），PEM 私鑰區塊遮罩（`[REDACTED]`，含截斷區塊與 PGP）並先移除未配對代理項，修正 `AppUpdater.progressPercent` 的 `done*100` Long 溢位，丟棄不可見 projection 欄名（NBSP · U+3000 · BOM · 零寬），平板直向按鈕改為 WRAP_CONTENT 膠囊（`UiScale.verticalButtonWidthSpec`），開啟中的對話框即時重算字體縮放/密度並在旋轉時重設寬度（`refitActiveDialogText` · `resizeActiveDialog` · `dialogWidthPx`），`GlassDock` 無障礙查詢空值安全，PWA 同步 PEM 遮罩、與 Android 一致的 MAC 遮罩以及寬螢幕 `.btn.full` 膠囊。
- **權杖遮蔽 · 最近連線 · 一鍵復原 · 診斷報告 · 更新進度（v0.1.10）**：連線卡片的權杖輸入框預設遮蔽，附 `보기`/`숨기기` 與 `토큰 복사`（✓ 복사됨）按鈕；貼上配對 URL 時權杖移至遮蔽輸入框，已儲存 PC 設定摘要的權杖也會遮蔽（`ab••••yz`/`a••••`/`••••`）。顯示 `마지막 연결 · 오늘 01:20` / 昨天 / 日期 / `연결 기록 없음`；失敗時**一鍵復原**清除舊錯誤與退避、檢查 `/api/ping` 與 `/api/status`，給出 `토큰 확인 필요`、`같은 Wi‑Fi · 방화벽 확인`、`PC 깨우기(WOL)`（已儲存 MAC 時）或重試（Android·PWA）。`진단 로그 내보내기` 只保留應用/伺服器版本、RTT、最後錯誤代碼、Wi‑Fi 狀態、已儲存 PC/晶片數，權杖·認證標頭·配對 URL 機密為 `[REDACTED]`，MAC 為 `AA:BB:CC:••:••:••`，IP 為 `192.168.•.•`。JSON 備份在套用前檢查 schema、版本、型別、大小、巢狀，顯示問題欄位與原因且失敗時不做部分套用。Android 更新以 `.part` 串流寫入並顯示進度，驗證大小、SHA-256 與 APK 結構後才替換舊 APK，失敗時提供 `다시 시도`。 設定分頁改為 Android 8 個、PWA 5 個可折疊群組：預設全部收起，標題右側顯示即時狀態，一次只展開一個（功能不減，旋轉後保留已展開群組）。鎖定修飾鍵時按下不支援組合的鍵會提示已解除鎖定，不再悄悄解除。
- **實際使用畫面·鍵盤·Windows 啟動修正（v0.1.9）**：對話框本文可捲動、底部按鈕固定（最高為螢幕 85%），全面屏頁面依 IME 內距收縮使輸入框升到鍵盤上方，介面重繪後仍保留正在編輯的輸入框焦點與鍵盤（Android）。Windows PowerShell 啟動腳本在只裝了 python 的電腦上也能正確傳遞引數、更新防火牆規則連接埠、找不到 LAN IP 時顯示警告，PC /setup 頁增加了無法連線時的檢查清單（同一 Wi‑Fi、防火牆、Android 貼上配對 URL、iPhone 加入主畫面）。PWA 在橫向時遵守瀏海 Safe Area，手動淺色/深色主題會同步到 theme-color meta。
- **選取狀態無障礙（v0.1.8）**：已儲存 PC 設定檔、主題/語言選項、底部分頁與已開啟的修飾鍵鎖定按鈕同時帶上 `setSelected`，TalkBack 除了「已選擇」文字也會讀取選取狀態；PWA 的深色/淺色/自動主題按鈕公開 `aria-pressed`，URL/快捷鍵晶片列是具名稱的 `role="group"` 容器。
- **還原差異摘要（v0.1.7）**：還原備份後，結果卡片下方會顯示「還原前本機：PC 1 台 · URL 晶片 2 個 · 快捷鍵晶片 0 個」「變化：PC 1 → 2 台（+1） · URL 晶片 2 → 3 個（+1）」「本次還原的備份：2026-12-26 15:40 · PC 2 台 · …」（Android · PWA）。數量相同時以內容指紋比較，備份時刻在 UTC+14 也保持 9999 年 16 字元。
- **上次成功列顯示伺服器版本 · 延遲（v0.1.3）**：連線 · 設定的「上次成功」列與已儲存 PC 狀態說明會一併顯示目前 PC 伺服器的版本與 ping 往返延遲（例：「上次成功：剛剛 · v0.1.3 · 4ms」，PWA 為「上次成功：剛剛 (14:50) · v0.1.3」）。
- **觸控板行為**：游標與捲動靈敏度（20–300%）、輕點點擊、自然捲動、觸覺回饋
- **顯示 · 主題**：自動 / 淺色 / 深色
- **液態玻璃**：底部列（`dock_glass_pct`）與卡片（`card_glass_pct`）兩個獨立的 0–100% 滑桿，100% 完全透明，**所有對話框一律不透明（`DIALOG_PERCENT=0`）**
- **語言**：한국어 · English · 简体中文 · 日本語 · Русский · ไทย + 跟隨裝置語言
- **5 種應用程式圖示**：經典遙控（預設）/ 單色深色 / 極簡白 / 游標指標 / 媒體控制 — 桌面圖示與應用程式內標誌同步切換
- **應用程式更新**：檢查 GitHub `WaraGe/PadRemote`，啟動時彈窗 ON/OFF，SHA-256 驗證，403→302 退回機制

## 快速開始

### 1) Windows PC
1. 解壓縮 `PadRemote-pc-server.zip`，執行 `start-windows.bat`（或 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. 主控台顯示 **Pairing URL** 與 **QR 碼**，PC 瀏覽器開啟設定頁面（`/setup`）。
3. 使用期間保持視窗開啟。（需要 Python 3.9+，不需安裝任何額外套件。）

### 2) iPhone
在 Safari 開啟 QR/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 加入主畫面**。

### 3) Android（OPD2515 等）
安裝 `PadRemote-0.1.15.apk` → **連線 · 設定 → PC 連線**：整段貼上配對 URL，或輸入 IP · 連接埠 · 代碼 → **連線**。

## 安全性

- 所有 `/api/*` 都需要 **配對代碼**（每次安裝隨機產生一次，存於 `%APPDATA%\PadRemote\config.json`），以 `X-PadRemote-Token` 標頭傳送並用**定時比較**驗證。缺少或錯誤回傳 401。
- 預設只綁定區網（`0.0.0.0:8765`）。**僅在可信任的家用 Wi‑Fi 使用**，切勿用路由器連接埠轉送開放到網際網路。
- 顯示 QR 碼與代碼的 `/setup` 頁面**僅限本機（回送位址）存取**（IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 對應 `::ffff:127.0.0.1`，以 `ipaddress` 判定）。
- **CSRF / Origin / DNS 重新綁定防護**：`/api/*` 拒絕其他來源的 `Origin`（403 `forbidden_origin`）、`Sec-Fetch-Site: cross-site` 以及公網網域 `Host`（403 `forbidden_host`）；絕不傳送 `Access-Control-Allow-Origin`，`OPTIONS` 回傳 405。
- **驗證暴力破解防護（v0.0.4）**：同一裝置 60 秒內輸錯代碼 10 次即鎖定 30 秒（重複最多 5 分鐘），回傳 HTTP 429 `too_many_attempts` 與 `Retry-After`；代碼正確即清除紀錄。拒絕分塊請求主體（`Transfer-Encoding`）並關閉連線，閒置 keep-alive 連線 30 秒逾時。
- **安全複審（v0.0.5）**：用戶端位址依 IPv6 正規化（`::ffff:127.0.0.1`、`::ffff:7f00:1`、`0:0:0:0:0:0:0:1` → 同一鍵），切換位址族無法讓嘗試額度加倍；限流表以不重複用戶端數封頂，滿表時仍保留鎖定加倍等級。重複/非數字 `Content-Length`（正負號、底線、非 ASCII 數字）回傳 400；`/api/openurl` 拒絕 `%0a`、`%250a` 等編碼/雙重編碼控制字元與反斜線、含百分號的主機與全形連接埠；`/api/clipboard` 的非字串文字回傳 400 `bad_text`。Win32 的 `release_modifiers` 即使某一鍵釋放失敗仍會重試全部四個修飾鍵，`SendInput` 失敗會附上 Win32 錯誤碼。
- **相容與訊框處理稽核（v0.0.6）**：`GET /api/ping`（需代碼）回傳 `serverVersion`、`apiVersion`、`capabilities`，`/api/status` 也包含相同欄位。`HEAD` 回應只送標頭不送正文；31 位以上（含 4,300 位以上）的 `Content-Length` 立即回傳 413 `payload_too_large`。接受無 charset 的 UTF-8 `Content-Type` 正文與 UTF-8 BOM；Win32 輸入序列（combo、`release_modifiers`、點擊、打字、音量）在執行緒間序列化；`AuthThrottle` 在並行請求下仍遵守嘗試上限，並先清理過期失敗記錄再驅逐有效鎖定。非 UTF-8 主控台也不再因橫幅崩潰。
- **收尾稽核（v0.0.7）**：時鐘倒退（如 NTP 校時）時，`AuthThrottle` 以最高水位繼續計算經過時間，舊失敗紀錄不會永久殘留、鎖定時間也不會被拉長，長時間後會正常過期。`--port`、`PADREMOTE_PORT` 只接受 ASCII 數字（`８０`、`8_765`、`+80` 被拒絕，不會綁定到別的連接埠），錯誤訊息在 cp1252/ASCII stderr 下也不會崩潰。Win32 `_input_lock` 仍是唯一可重入的鎖，長文字輸入、音量改為依 SendInput 批次/按鍵加鎖。Android JSON 解析器限制巢狀 64 層（更深的輸入被忽略、不會堆疊溢位），`readHtmlTag` 在 1~N 位元組任意切分與重疊前綴下都回傳與整體掃描相同的標籤且為線性時間；最大備份（43,463 位元組）在 256 KiB 上限內往返完整。
- **收尾回歸稽核（v0.0.8）**：200 發佈 HTML 現在優先讀取 `<link rel="canonical">` → `og:url` → `twitter:url`，不會被內文裡的其他發佈連結誤導（1 位元組切分、大小寫、單引號、實體與 `&amp;` 下結果一致）。`.sha256` 只接受真正的 sha256sum / BSD / `sha256:` 行，拒絕埋在 URL、JSON 或單字裡的 64 位十六進位串。損壞或過期的待安裝 APK 由 `apkFileIntact`/`pendingState` 偵測並刪除，`cleanupStaleApks` 清理舊 APK、`.part` 殘留與孤立 `.idsig`。備份安全拒絕 64 層與 10 萬層巢狀，孤立代理項以 `\uXXXX` 匯出使 UTF-8 往返逐位元組一致，256 KiB 上限按 UTF-8 位元組而非字元數檢查。系統深色/淺色切換時，已開啟對話框的背景、文字、輸入框與按鈕配色即時刷新，重建後未儲存的連線輸入仍保留。`onDestroy` 釋放進行中的更新回呼，避免活動洩漏。
- **最終稽核（v0.0.9）**：Android 與 PWA 備份只讀取文件的頂層成員，`{"meta":{"app":"OtherApp","profiles":[…]}}` 這類巢狀文件不會被誤讀為備份（巢狀的 profiles/晶片/設定不會匯入），超過 64 層（含 65 層與 10 萬層）的巢狀被安全拒絕（PWA 在 `JSON.parse` 前用略過字串與逸出的原文掃描檢查）。孤立代理項在 Android 以 `\uXXXX` 逸出、在 PWA 由 `JSON.stringify` 逸出，UTF-8 往返逐位元組一致。`AppUpdater` JSON 解析器在 `\u` 逸出只接受正好 4 位十六進位（拒絕 `\u+123`），`cleanupStaleApks` 把 `.part`/`.idsig` 清理限定為 `PadRemote-` 前綴檔案，不會刪除其他應用程式檔案。Win32 `volume` 以呼叫為單位加鎖（`_volume_lock`，順序 `_volume_lock` → `_input_lock`），防止並行相反目標（90↔10）的按鍵交錯，`SendInput` 中途失敗時只把實際送出的按鍵計入 `_volume`。`ConnectionDiagnostics` 透過反射、靜態與 6 語言動態測試再次確認沒有代碼參數、認證標頭或代碼文字；`GET /api/ping`、HEAD 無正文、`AuthThrottle` 高水位時鐘、`parse_port_arg`、cp1252 主控台、`_input_lock`、`readHtmlTag` canonical 優先、`parseSha256File`、prerelease/draft 拒絕都以回歸測試再次固定。
- **深度稽核（v0.1.1）**：開啟網址的百分比解碼最多 8 層，若達到上限仍在變化則判為不安全，堵住了 4 重編碼換行（`%252525250a`）繞過（伺服器與 PWA 一致）。PC 伺服器在未讀取請求主體的回應（POST 非 `/api` 的 404、帶主體的 OPTIONS/GET/HEAD）上關閉連線以防請求走私，Host 連接埠只接受 ASCII 數字；Win32 修飾鍵釋放在 OSError 等非 BackendError 例外下也會放開所有按鍵。更新器 `storeVerifiedApk` 的 `.part` 清理只限 `PadRemote-` 前綴，不把符號連結當成待安裝 APK，刪除時也只刪連結本身。重新確認了開啟對話框的主題重繪（`restyleActiveDialog`）與 6 種語言 README。
- **最終稽核（v0.1.2）**：更新器 HTML 掃描器立即結束 HTML5 空註解 `<!-->`、`<!--->`，也辨識 `--!>`，CDATA 跳到 `]]>`，DOCTYPE 只在引號外的 `>` 結束，其餘 `<!…` / `<?…` 依第一個 `>` 處理，註解/宣告中的假 `/releases/tag/` 連結或孤立引號不再遮住 canonical 連結（1 位元組切分結果一致，線性時間）。更新器狀態、折疊區、連線設定不再直接呼叫 `getInt/getString/getBoolean/getLong`（型別不符會拋 `ClassCastException`），改由 `getAll()` 快照經 `SafePrefs` 讀取並回退預設值。PC 伺服器在 `config.json` 為非物件 JSON 或數字代碼時不再崩潰而重新簽發代碼，以每行程暫存檔原子替換，並在 `/setup` 與橫幅中為 IPv6 位址加方括號；IPv6 `Host`/`Origin` 防護與缺少 CORS 標頭再次以 HTTP 測試固定。
- **安全·驗證稽核（v0.1.10）**：以 JVM 測試固定權杖遮蔽規則（8 字元以上 `ab••••yz`、4–7 `a••••`、更短 `••••`）、最近連線的今天/昨天/日期與時區邊界（`ConnectionRecovery`，KST/UTC）、一鍵復原狀態機（`/api/ping` → `/api/status` → 權杖/網路/重試/成功）。`RemoteBackup.validate` 以欄位名與原因拒絕錯誤的 app、version（字串·小數·0·更高版本）、schema、exportedAt、includeTokens、profiles/urlChips/keyChips、settings.* 型別、超過 256 KiB 與巢狀過深，並確認拒絕時 `backup == null`（無部分套用）。`DiagnosticReport` 以六種語言確認會清除 URL `token=`、認證標頭、Bearer、長 hex/權杖字串、MAC 與 IPv4 且只保留遮蔽值。更新進度文字（百分比·MB，無 Content-Length 回退）、`.part` 串流→大小·SHA-256·APK 結構驗證→原子替換，以及失敗·截斷·404·0 位元組·超大·SHA 不一致時保留舊 APK 並重試成功皆由回環 HTTP 伺服器驗證。也固定了 Android·PWA 原始碼不變量（預設遮蔽權杖、復原按鈕與 WOL 條件、驗證後才套用、診斷報告不傳權杖、66 個新鍵 6 種語言與佔位符一致）。 以 JVM 檢查與 quickjs 沙盒固定了精簡群組（預設收起、單項展開、即時副標題、無障礙狀態）、錯誤權限/簽章文案的移除以及靜默忽略的移除（更新中切換主題、無組合按鍵）。
- **實際使用稽核（v0.1.9）**：以 JVM 測試固定了 85% 對話框上限（ScreenFit）、鍵盤可用高度預算、捲動本文上限與 IME 底部內距（含 360 dp 橫向、鍵盤開啟、平板三種情境）；原始碼不變式確認三個對話框都經過 startDialogFrame/showDialogFrame、只有一處原始 new Dialog(this)、按鈕列固定在捲動區外、ime() 內距、焦點輸入框捲動、render() 還原焦點/鍵盤、setAccessibilityPaneTitle 與 SOFT_INPUT_ADJUST_RESIZE。Python 測試檢查 Windows 腳本（Select-Object -Skip 1、防火牆連接埠篩選、批次區塊內括號跳脫含陽性對照）、無 LAN 警告的有無、/setup 清單與 PWA 安全區/theme-color/快取。更新器、備份、RestoreDelta、AuthThrottle、Host/Origin 防護由既有回歸測試重新確認。
- **深度稽核（v0.1.8）**：應用程式更新器依 HTML5 分詞規則開啟標籤——`<` 後不是 ASCII 字母即文字（`<3 <link …>`），`</` 後不是字母的 `</3 …>` 是到第一個 `>` 的偽註解，`</>` 不產生任何內容——並比較到空白/`/`/`>` 的完整標籤名稱，阻止 `<link<link …>`、`<link2 <link …>`、`</link <link …>` 中的假連結以及對 `<script<x>` 的原始文字誤判。`rel` 只按 ASCII 空白分詞並以 `asciiEqualsIgnoreCase` 比較（不折疊 U+0131 `ı`、U+0130 `İ`、U+212A 克耳文 `K`，不修剪控制位元組），垂直定位字元 U+000B 不再是 HTML5 空白；自 1 位元組起的任意分塊切點與一次讀取結果相同。PC 伺服器只把 SP/HTAB 當 OWS 修剪 `Host`/`Origin`/`Sec-Fetch-Site`（拒絕 U+00A0、U+0085、U+000B），`Host` 連接埠僅接受 1~5 位 ASCII 數字 1~65535（拒絕全形數字、0、20 位長串），允許的主機名稱只含 ASCII 且最多一個結尾句點（拒絕 `localhost..`、全形字母、克耳文）；`parse_port_arg` 拒絕 Unicode 空白，`AuthThrottle` 將 NaN/±inf 讀數替換為最後的正常時間（不會繞過鎖定，`until - now` 不再是 NaN；64 個並行執行緒仍不超過嘗試上限）。並複查 `RestoreDelta`、`MAX_AT_MS`（253402250399999，UTC+14 的 `9999-12-31 23:59`）、不含代碼的 `backupSignature`、C1 清理、`quote` 跳脫、旋轉保存、0.25 秒排空期限與非阻塞 503。
- **深度稽核（v0.1.7）**：`UpdateProvider.openFile` 以 `O_NOFOLLOW` 只開啟一次，確認 `fstat` `S_ISREG` 後才回傳 `ParcelFileDescriptor.dup`（消除重新開啟路徑的 TOCTOU）；`storeVerifiedApk` 先刪除殘留的 `.part`（包含與其他檔案硬連結的）並複查，開啟後仍是連結或非普通檔案則拒絕寫入；`apkFileIntact` 以一次 `NOFOLLOW_LINKS` `FileChannel` 開啟，在同一通道以定位讀取讀大小、頭部與 EOCD。1400 字（4,200 位元組）·4200 字韓文標題頁面在所有切塊下都能讀出。備份 `exportedAt` 只接受不大於 `MAX_AT_MS`（253402250399999 — UTC+14 的 9999-12-31 23:59），16 位時刻被忽略；C1 控制字元（U+0080–U+009F）在標籤中清理為空白，在 JSON 中寫成 `\uXXXX`。伺服器排空共用 0.25 秒期限，超過 64 個連線以非阻塞 503 拒絕，並複查 C1 日誌路徑、`config.json` 符號連結·原子寫入與 Win32 `BaseException` 恢復。
- **深度稽核（v0.1.6）**：更新器的後備標記掃描器以能辨識引號的 mode 5 跳過一般標籤，引號屬性值裡的註解/CDATA/DOCTYPE/PI 開頭（`<div title="<!--">`）不再吞掉後面的真實 `/releases/tag/` 連結（屬性值內 `href` 的標記照常讀取；從 1 位元組起的每個分塊切分結果一致）。重新固定了多詞 `rel`（`canonical alternate`、`alternate canonical`、實體分隔符、大小寫）與 HTML5 數字字元參照（U+0000、代理項與越界轉為 `U+FFFD`，C1 依 windows-1252）、`.part` 6 小時邊界與只刪除植入的 `.part` 連結（目標不變）。PC 伺服器以真實 HTTP 重查：`Transfer-Encoding` 與重複 `Content-Length` 400，重複 `Host`/`Origin` 與 `cross-site` 403，帶主體的 GET 回傳 `Connection: close` 並排空殘餘位元組，U+2028/U+2029 日誌平展，`config.json` 符號連結防護；`SafePrefs` 之外原始 getter 為 0。
- **深度稽核（v0.1.5）**：更新器的 canonical 擷取以能辨識引號的 HTML5 屬性解析器跳過非 `<link>`/`<meta>` 元素標頭，並跳過 `script`/`style`/`title`/`textarea` 等原始文字內容；標頭結束掃描是跨分塊續跑的 HTML5 分詞器（註解、DOCTYPE、CDATA、處理指令、引號屬性、原始文字）——其他屬性值或指令碼字串裡的假 `rel='canonical'`、假 `</head>` 不再生效，任意分塊切點結果一致。`updatesDirSafe` 也拒絕父目錄為符號連結的 updates 目錄；6 小時孤兒 `.part` 邊界恰好 6 小時保留、超過 1ms 刪除。PC 伺服器讀取器對緩衝中已有位元組的管線請求從請求開始計 5 秒；連線槽位只在 `shutdown_request` 歸還（執行緒啟動失敗不再重複遞減）；`sanitize_log_path` 把 U+2028/U+2029 變成 `?`；Win32 清理助手捕捉 `BaseException`，`clipboard_set` 把 `GlobalAlloc`/`GlobalLock` 例外映射為 `BackendError`。連線診斷與標籤/晶片/歷史截斷不拆開 emoji 代理對；Android 在暫停/恢復/重建時立即恢復複製回饋，PWA 在分頁隱藏/`pagehide` 時恢復。
- **最終稽核（v0.1.4）**：PC 伺服器在請求首位元起 5 秒內未收齊整個請求（請求列、標頭、主體）就關閉連線（`_RequestDeadlineReader`，slowloris），超過 64 個並行連線時不建立執行緒而立即以 503 `server_busy` 拒絕。`config.json` 不跟隨符號連結讀取，而以獨占暫存檔（`O_EXCL`、0600、fsync）經 `os.replace` 原子替換；Win32 點擊在按鈕抬起失敗時也會放下按鈕，剪貼簿存取序列化，睡眠/電源例外對應為 `BackendError`。更新器拒絕連結的 `updates` 目錄，只清理超過 6 小時的孤立 `.part`，對永遠回傳 0 的串流以 `IOException("empty read")` 失敗，並嚴格拒絕 SHA-256 行中的控制字元與 BOM。`SafePrefs` 之外的原生 SharedPreferences getter 為 0 處，分頁隱藏/恢復時卡住的 ping、移動迴圈與失敗的修飾鍵釋放會自動恢復。
- **最終稽核（v0.1.3）**：不讀取請求主體的回应路徑現在會拒絕重複的 `Content-Length`（即使第一列為 0）、空值的 `Transfer-Encoding` 標頭以及重複的 `Host`/`Origin`（403 / 關閉連線），關閉連線時只排空已到達的位元組（最多 64 KiB），避免 TCP RST 丟棄回應或讓走私資料留在重複使用的通訊端上。損壞的 `config.json` 最多讀取 64 KiB，容忍開頭 BOM，控制字元、空格、`&`、`#`、非 ASCII、超過 128 字的代碼都會重新簽發。更新器 `readHtmlTag` 在只回傳 0 位元組的串流上以 `IOException` 結束（不再無窮迴圈），`cleanupStaleApks` 不再保留與 `keepName` 同名的符號連結，DOCTYPE 內部子集（含引號、`>`、`-->`）在 1 位元組切分下仍為線性。連線診斷也會把 U+2028/U+2029 換成空格，`Lang.format` 單次替換讓 PC 名稱中的 `{2}` 保持原樣。PWA 備份上限按 UTF-8 位元組計算，旋轉/隱藏分頁時丟棄未送出的捲動刻度。
- **最終稽核（v0.1.0）**：200 發佈頁 HTML 掃描不再把 HTML 註解（`<!-- … -->`）、`<!DOCTYPE>` 與處理指令（`<?…?>`）當作元素，被註解的 canonical 連結或 DOCTYPE 中的發佈 URL 不再獲勝；引號屬性內的 `>` 不再提前結束元素。在 40 萬字元屬性、未閉合的 `</head`、2 萬則註解下仍保持線性，2 MB 掃描預算在標籤中間截斷時不返回碎片標籤，而以 "response too large" 結束（預算內的完整標籤仍會採用）。`\u` 轉義只接受 4 位 ASCII 十六進位（拒絕全形/阿拉伯數字），`parseSha256File` 保持嚴格行格式，`cleanupStaleApks` 只清理 `PadRemote-` 前綴的 APK·`.part`·`.idsig`。備份守衛（schema/exportedAt、僅頂層成員、拒絕深度 64 以上、孤立代理 UTF-8）、`ConnectionDiagnostics` 代碼排除與 PC 伺服器邊界（`_volume_lock`、`_input_lock`、`GET /api/ping`、HEAD 無正文、`AuthThrottle` 高水位時鐘、`parse_port_arg`、cp1252 主控台）均以回歸測試再次固定。
- 「在 PC 開啟 URL」**只允許 `http://` 與 `https://`** — `file://`、`cmd://`、`javascript:`、`data:` 等都會被應用程式與伺服器雙方拒絕。反斜線（`http://host\@evil`）、零寬/雙向等不可見 Unicode 格式字元、C1 控制字元和超出範圍的連接埠同樣拒絕。
- 重新啟動與關機在 API 層必須帶 JSON 布林值 `"confirm": true`（`"true"`、`1` 均無效），否則回傳 400；應用程式/PWA 一律先顯示不透明確認對話框。
- Android 權限恰好四個：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。無 root、無 hook、無前景服務。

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

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0，不使用 Gradle）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 測試（JVM 6,215 項檢查 + Python 274 個測試）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# 單獨執行 PC 伺服器（開發用；非 Windows 主機上輸入控制回傳 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 驗證狀態（據實記錄）

- **自動化測試通過**：JVM 6,215 項檢查（協定序列化、URL 白名單、靈敏度/手勢計算、中性背景/不透明對話框不變量、5 圖示一致性、`AppUpdater` 403→302 退回、SHA-256、6 語言鍵值；v0.0.3 `PcProfiles` MAC 驗證、102 位元組魔術封包、序列化/遷移、`WakeOnLan.broadcastTargets`、`onConfigurationChanged` 手勢取消/焦點還原、新增 31 個鍵 × 6 語言、PWA 退避/SW/播放列）· Python 274 個測試（401/200、定時比較代碼、URL 協定、模擬剪貼簿、命令分派、PWA 靜態資源、manifest、純中性 CSS、QR 編碼器，v0.0.2 雙指縮放/快速鍵/40 位元組 Win32 `INPUT` 模擬，v0.0.3 Origin · Sec-Fetch-Site · Host 防護 403、無 CORS 標頭、回送位址格式、負 Content-Length 400、深層巢狀 JSON 400、嚴格布林 `confirm`、URL 強化、M/Space/方向鍵對應；v0.0.5 IPv6 限流正規化、滿表鎖定加倍、重複 Content-Length 400、雙重編碼 URL 400、`RemoteBackup` 預設不含代碼/上限/合併、`QuickChips` 分隔字元逸出、4 種 MAC 寫法、WOL 失敗容錯、WCAG 對比、6 語言佔位符一致）。 v0.0.6：相容提示、還原摘要、HEAD 無正文、31 位 Content-Length 413、UTF-8 正文、Win32 輸入序列化、限流並行/過期、`readHtmlTag` 超 512KB HTML、`parseSha256File` 嚴格 64 位、拒絕 prerelease/draft、PWA 備份往返（quickjs）、WCAG 對比度。 v0.0.7：設定檔編輯/複製輔助與狀態說明版本/RTT、`readHtmlTag` 1~48 位元組切分/重疊前綴/300k 線性、JSON 巢狀 64 限制（10 萬深安全）、最大備份 43,463 B 往返與超限拒絕、`PcProfiles` 衝突/複製、6 語言鍵、WCAG 對比維持；Python：`AuthThrottle` 時鐘倒退與長期過期、`/api/ping` Origin/Host/Sec-Fetch-Site/代碼 HTTP 邊界、嚴格連接埠與 cp1252 錯誤主控台、`_input_lock` 混合負載與批次/按鍵加鎖、PWA 接受 0.0.7 伺服器。 v0.0.8：連線診斷 6 語言·不含代碼·防換行注入，PC 設定摘要，`readHtmlTag` canonical/og:url/twitter:url 優先（8 種切分），嚴格 sha256sum 行，`apkFileIntact`/`cleanupStaleApks`，備份巢狀 64/10 萬安全·孤立代理項 `\uXXXX`·UTF-8 位元組上限，對話框配色鉤子·輸入狀態保留·`onDestroy` 回呼釋放，WCAG 對比維持；Python：HEAD 401/403/404/429 無正文、`/api/ping` 查詢與代碼位置、`AuthThrottle` 反覆時鐘回撥、ASCII 流主控台、Win32 12 執行緒混合負載、PWA `padremote-v0.0.8` 與 Unicode/代理項備份往返。 v0.0.9：PWA 複製連線診斷（不含代碼·防換行注入）、備份 schema/exportedAt·僅頂層成員·拒絕 64/65/10 萬層巢狀·代理項 `\uXXXX` 有效 UTF-8、AppUpdater `\u` 4 位十六進位與 PadRemote 範圍清理、Win32 並行音量一致性與部分失敗狀態；Python：`GET /api/ping`·HEAD 無正文·`AuthThrottle` 高水位·`parse_port_arg`·cp1252 主控台、PWA quickjs 診斷/備份/360px、WCAG 對比維持。 v0.1.0：應用程式資訊卡片（4 項權限晶片、最低伺服器、已儲存 PC 徽章）與匯出數量、`readHtmlTag` 註解/DOCTYPE/PI、引號內 `>`、線性掃描（40 萬屬性、未閉合 `</head`、2 萬註解）、預算 1..60 無碎片、全形/阿拉伯 `\u` 拒絕、`RemoteBackup`/PWA 守衛、PC 伺服器邊界、Win32 鎖、WCAG 對比再確認。 v0.1.1：整刻度攜帶（12×0.1 → 1 刻度，總和不變）、`storeVerifiedApk` 只清理 PadRemote 前綴、符號連結（不當成待安裝 APK，只刪連結，目標不變）、`onConfigurationChanged` 重繪；Python：8 輪 fail-closed 解碼（1~12 重編碼 `%0a` 全拒絕）、Host 全形連接埠 403、非 `/api` 的 POST 與帶主體的 OPTIONS·GET 關閉連線（只有一個回應）、20 萬重巢狀 JSON 400、Win32 OSError 下修飾鍵全部放開（組合鍵·縮放·`release_modifiers`·單鍵）、PWA 8 輪 fail-closed URL 守衛、斷線時釋放拖曳鎖定與重連重試、整刻度滾動。 v0.1.3：0 位元組串流 `IOException`·`MAX_ZERO_READS` 16，keepName 符號連結刪除（目標不變），DOCTYPE 內部子集 1~24 位元組切分與約 37 萬字元 7 位元組讀取線性（<2 秒），診斷 U+2028/U+2029 防偽造列，`Lang.format` 單次替換，`ProfileStatus.withServerInfo`；Python：config BOM 復原、11 種 URL 不安全代碼重新簽發、超過 64 KiB/二進位/空檔案重新簽發，重複 CL（GET/HEAD/OPTIONS）單一回應後關閉，空 TE 400/關閉，重複 Host/Origin 403，40 KB 主體排空後回應完整送達，PWA 診斷分隔字元與 NaN 時間戳、UTF-8 備份上限（9 萬韓文字元拒絕）、`connLast` 版本、旋轉/隱藏時丟棄待送出捲動。 v0.1.4：請求首位元起 5 秒（標頭、請求列、主體滴流）關閉，超過 64 個連線時 503 非阻塞且釋放槽位後恢復 200，keep-alive 閒置 5.6 秒後重用與管線 200，`config.json` 符號連結目標不變·連結被替換·0600·無暫存檔，Win32 點擊按鈕抬起恢復·6 執行緒剪貼簿序列化（同時開啟最多 1）·電源例外 `backend_error`，PWA 複製按鈕 `✓ 已複製` 切換·1.8 秒恢復·失敗時保留標籤，隱藏中卡住的 ping/移動在恢復後重新開始；JVM：拒絕連結的 updates 目錄、6 小時孤立 `.part` 邊界、`readText`/`readDownloadBody` 0 位元組串流 `empty read`、`parseSha256File` BOM/控制字元拒絕、原生 prefs getter 0 處掃描、`copy_done_label` 6 種語言、MainActivity/PWA 原始碼不變量。 v0.1.5：攔截假 canonical（其他屬性值/script/style/title/textarea 內）與假 `</head>`（註解/屬性/指令碼），HTML5 混合矩陣全部切點（1..1,046 B）一致，`isCanonicalElement` 屬性解析器，`updatesDirSafe` 拒絕符號連結父目錄，`.part` 精確 6 小時邊界，`TextLimits`/`oneLine` 代理對安全，`Lang.format` 單遍複核，備份 `lastBackupLine` 六種語言，複製回饋 pause/resume/render 與隱藏分頁復原，`cutUnits`/`diagOneLine` 保留 emoji，PWA 備份卡片一行，`/setup` 隱藏復原；Python：緩衝區首位元組管線請求在 5 秒期限關閉，`begin_request` 緩衝判定，執行緒啟動失敗只歸還一次槽位（上限 2 實際請求 200），70k URL 414/標頭 431，非 UTF-8 路徑 404/方法 501/標頭 200，U+2028/U+2029 日誌平坦化，Win32 `BaseException` 與 `GlobalAlloc`/`GlobalLock` → `BackendError`，PWA emoji 截斷/隱藏復原/備份一行（quickjs）。 v0.1.6：修正屬性值裡 `<!--`/`<![CDATA[` 的誤判、多詞 `rel`、HTML5 數字字元參照（`U+FFFD`/windows-1252）、後備掃描器全部分塊一致、`.part` 6 小時邊界、伺服器分段/防護以真實 HTTP 重查、PWA 備份變更提示（與現在相同/之後有變更，代碼無關，舊匯出無提示）、`SafePrefs` 外原始 getter 0 件。 v0.1.7：openFile O_NOFOLLOW+fstat S_ISREG+dup、硬連結 .part 目標不變、單次 NOFOLLOW 的 apkFileIntact、韓文標題 1400 字、MAX_AT_MS 5 個時區 16 字元、C1 清理/跳脫、RestoreDelta（增加/相同/內容變化/時間戳）、6 種語言、360dp 詞元、0.25 秒排空期限、非阻塞 503、32 種 C1 日誌字元。
- **未在實機驗證**：真實 Windows PC 上的滑鼠/鍵盤/剪貼簿注入、真實路由器/WOL 電腦上的 Wake-on-LAN 魔術封包接收（僅封包位元組與廣播位址由 JVM 測試涵蓋）、真實 iPhone Safari PWA 觸控手勢/退避 ping/網路優先 SW、實體 OPD2515 上的設定檔切換·MAC 輸入·焦點還原·播放操作列，以及 v0.0.5 的 Android SAF 備份檔案選擇、PWA 備份檔案下載/匯入、360px 窄螢幕版面與實機色彩對比。此建置環境沒有 Windows、iPhone 或實體裝置。 v0.0.6：與真實舊版（0.0.5）PC 伺服器的相容提示、真實 Windows 上並行輸入序列化與非 UTF-8 主控台、實機 SAF 旋轉狀態保留、還原結果卡片與對話框去重。 v0.0.7：實機上的設定檔編輯對話框、複製流程與狀態說明的版本/RTT 顯示，真實 Windows PC 上長文字輸入時的滑鼠反應與 cp1252 stderr，真實環境中時鐘校正時的限流行為。 v0.0.8：實機上的複製連線診斷與摘要列顯示、系統主題切換時已開啟對話框配色刷新與旋轉/重建後輸入框保留、真實 Windows PC 上 12 執行緒並行輸入與損壞待安裝 APK 清理。 v0.0.9：實機 iPhone Safari 上的 PWA 複製連線診斷剪貼簿與 360px 版面、真實 Windows PC 上並行音量變化與 `SendInput` 中途失敗、實體 Android 裝置上帶 schema 的備份匯出/匯入。 v0.1.0：實体裝置上 360dp 的 `應用程式資訊` 卡片晶片排版與匯出結果提示、真實 iPhone Safari 的 PWA 匯出提示數量。 v0.1.1：實機上的整刻度滾動手感和拖曳鎖定中斷線重連後放開 PC 左鍵、真實 Windows 上 OSError 時的修飾鍵釋放，以及關閉連線的請求走私邊界。 v0.1.2：重新簽發代碼後的「請檢查代碼」徽章與其他分頁代碼自動採用、旋轉時重新錨定與背景返回手勢重置、真實 IPv6 區域網路上的 `/setup` QR/URL 配對。 v0.1.3：在真實 Windows PC 上體驗重複 Content-Length / 空 Transfer-Encoding 走私防護與殘留位元組排空，以及真實 iPhone Safari 旋轉/隱藏時丟棄待送出的捲動刻度。 v0.1.4：真實 Windows PC 上的 5 秒 slowloris 關閉與 503 感受、真實應用·PWA·`/setup` 的 `✓ 已複製` 顯示與 1.8 秒後恢復、真實 iPhone Safari 長時間背景分頁恢復後的 ping/移動恢復。 v0.1.5：在充滿誘餌連結的真實網頁上選擇 canonical；實機上旋轉/背景返回時複製回饋復原與備份卡片時間顯示；真實 iPhone Safari 切換分頁後複製按鈕復原。 v0.1.6：真實網頁上的後備連結選擇（屬性值含 `<!--` 的頁面）以及實機備份後更動 PC/晶片/設定時「與現在相同」→「之後有變更」的顯示。 v0.1.9：實體 360 dp 手機/平板上的對話框捲動與鍵盤避讓、真實 Windows CMD/PowerShell 中 start-windows.bat 傳參與 -Firewall 規則更換、真實 iPhone Safari 橫向瀏海 Safe Area 與狀態列主題色。 v0.1.10：實機上令牌 보기/숨기기 切換與密碼輸入法/自動填入表現、真實 PC·Wi‑Fi 環境的一鍵復原與 WOL 確認、實機上 .part 下載進度與中斷後 다시 시도、iOS Safari 密碼欄位行為。

## 致謝 · 授權

- GPL-3.0-only。UI 設計系統經由 PadFont/PadCTS 改編自 [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）——見 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
