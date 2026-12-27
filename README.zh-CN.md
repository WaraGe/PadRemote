# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**仅用一个 Wi‑Fi，把 PC 当作触控板、遥控器和剪贴板/链接传输工具** — Windows PC 配套服务器（仅用 Python 标准库）、由 PC 直接托管的 iPhone 网页应用（PWA），以及与 PadFont、PadCTS 同一套液态玻璃框架的 Android 平板应用。

- 最新版本：**v0.1.15**（`versionCode 25`）· 包名 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 下载：[Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.15.apk`、`PadRemote-0.1.15.apk.sha256`、`PadRemote-pc-server.zip`
- 签名证书指纹（SHA-256）：`f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`（CN=PadRemote Release，RSA 2048，仅 v3）
- v0.1.15 变更：连接质量一行现在附带最近成功样本的最小~最大延迟范围、抖动与样本数（`12ms · 양호 · 평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)`，不足 2 个样本时只显示摘要；Remotle Jitter 基准）。已固定的快捷键芯片新增一眼可见的数量·顺序行（`고정한 단축키 3/8 · 순서: …`）、点按即解除的编辑模式和带确认窗口的 `전체 초기화`（Android·PWA，360dp 换行安全）。交叉安全审计让诊断报告遮蔽 lowerCamelCase 秘密键（`accessToken=`、`refreshToken=`、`clientSecret=`、`idToken=`、`myPassword=`、`sessionId=`、`xApiKey=`、`privateKey=`）并保留 `mytoken=` / `privacy key`，`AppUpdater`·`RemoteProtocol` 通过 `isVersionToken` 拒绝无数字标签（`"v"`、`"vv"`、`"v-"`、`"v."`），并修复了 `ConnectionQuality.addSample`、PWA RTT 计时、`qualityValidSamples` 的额外缺陷 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.15 变更：PC 连接质量一行摘要 — 在连接徽章下方显示当前延迟（`12ms · 양호` / `85ms · 보통` / `210ms · 느림`），并与最近 5 次成功的中位数比较，附上 `평소 12ms`（平时 12ms）或 `평소보다 느림`（比平时慢）（`ConnectionQuality`，RustDesk 质量监视器 · Remotle 基准）。连接失败时用一行说明最可能的原因（令牌、PC 睡眠、防火墙、同一 Wi‑Fi、服务器错误），并在下方提供 `빠른 재연결`（快速重连）按钮执行一键恢复（Android · PWA，360dp 自动换行）。交叉安全与解析器审计：诊断报告现在会遮蔽带前缀的密钥（`access_token=`、`refresh_token=`、`client_secret=`、`id_token=`、`my_password=`、`x-api-key`、`x-session-id`，Android · PWA）；`AppUpdater` JSON 拒绝非字符串的 `tag_name`/资源字段、非布尔 `prerelease`/`draft` 和 `1e999`（Infinity）；`RemoteBackup`、`RemoteProtocol` 也会拒绝非有限数字与缺少/多余逗号。PWA 一键恢复的延迟现在只计算 `/api/status` 一次往返 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.13 变更：快捷键预设 — 键盘卡片顶部新增一行紧凑预设条（`Alt+Tab`、`Win+Shift+S` 截图、`Ctrl+C`/`V`、显示桌面、媒体上一首/播放/下一首）和多显示器预设（`Win+Shift+←/→` 移动当前窗口、`Win+P` 显示模式）。360dp 手机上横向滚动，平板横屏一行放满，所有组合只使用 PC 服务器已允许的按键表（`parse_combo_action`）。长按预设可将其固定为“我的快捷键芯片”（Unified Remote Quick Actions 基准，Android + PWA）。交叉安全审计：`AppUpdater`/`RemoteBackup` 的 JSON 解析器按 RFC 8259 拒绝 `01`、`1.`、`.5`、`+1` 等非标准数字，`RemoteProtocol` 服务器回复解析器采用同样的严格数字与转义规则；诊断报告会遮蔽 `"password":"…"` 这类带引号的键值以及 `cookie`、`session_id`、`Cookie:` 响应头。版本比较忽略阿拉伯文/全角数字、超长数字不溢出（`compareNumeric`），并修正了预发布顺序（`beta.2 < beta.10`） — [CHANGELOG.md](CHANGELOG.md)
- v0.1.12 变更：交叉审计与实时重排 — 更新器 JSON 解析器按 RFC 8259 拒绝字符串内的原始控制字符（U+0000–U+001F），诊断报告会把 PEM 私钥块（`-----BEGIN … PRIVATE KEY-----`，含截断块与 PGP）遮蔽为 `[REDACTED]`，并先剔除未配对的代理项。下载进度不再因 `done*100` 溢出 Long（改用 `AppUpdater.progressPercent`，显示 99%），APK 提供者的 projection 会丢弃 NBSP、全角空格、BOM、零宽等不可见列名。平板（≥600dp）上的纵向卡片/弹窗按钮改为内容宽度胶囊（WRAP_CONTENT）；弹窗打开时更改系统字体大小或屏幕密度，会按 1.25/1.2 倍上限重新计算弹窗文字并重新测量窗口（`refitActiveDialogText` · `resizeActiveDialog`），旋转/缩放时弹窗宽度跟随新屏幕。PWA 同步了 PEM 遮蔽、13 位以上 hex MAC 完全遮蔽与宽屏 `.btn.full` 胶囊 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.11 变更：按钮与弹窗字号全面审计 — 弹窗标题 20→17sp、正文 15→14sp、按钮 15sp/50dp→14sp/40dp、内边距 28→20dp，页面按钮 50→40dp、按键网格 48→40dp（12sp）、选择格 46→40dp；系统字体缩放仅在弹窗中按 1.25 倍、按钮/标题按 1.2 倍生效（UiScale · Views.cappedText · sizeDialogText）。更新弹窗摘要按当前屏幕截断（手机约 320 字、平板上限 480 字，取消固定 700 字），平板横向按钮行限制为 420dp（CappedRow），8 个设置分组标题改为 14sp 两行换行 + 11sp 状态。PWA 按钮 40px/14px、确认窗 85dvh 可滚动（内边距 20px、标题 17px/正文 14px）。修复：summarizeBody 清理 Markdown 分隔线、DiagnosticReport.maskMac 不再泄露 13 位以上 hex 的前 6 位、PWA 夏令时日期计算、连接测试后刷新徽章、下载进度最后 100% 不再丢失 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.10 变更：配对令牌默认以 `••••` 遮蔽，只能通过 `보기`/`숨기기` 查看原文，并提供 `토큰 복사` 按钮。连接卡片显示 `마지막 연결 · 오늘 01:20` / `연결 기록 없음`，连接失败时提供**一键恢复**按钮并给出最明确的下一步（检查令牌 · 同一 Wi‑Fi/防火墙 · 已保存 MAC 时唤醒 PC(WOL) · 重试）。备份文件在应用前严格校验 schema、version、类型、大小与嵌套深度，指出具体错误字段与原因，失败时不写入任何内容。`진단 로그 내보내기` 复制已去除令牌、认证头、配对 URL 机密并遮蔽 MAC 与 IP 末段的报告。Android 更新流式写入 `.part` 文件并显示进度（`42% · 0.4 / 1.0 MB`），在替换旧 APK 前校验大小与 SHA-256，失败时提供 `다시 시도` 设置标签页改为 8 个可折叠分组（连接 PC · 触控板 · 主题 · Liquid Glass · 语言 · 图标 · 更新 · 应用信息），默认全部收起，右侧显示实时状态（`연결됨 · 12ms`、`감도 100/100%`、`하단 50% · 카드 20%`、`v0.1.10 · 권한 4개`），一次只展开一个分组（PWA 同样改为 5 个分组）。修正了更新权限说明中错误的“3 个监视权限 / 共 5 个 / 钩子”、签名不一致说明中的 KernelSU 以及 PWA 设置简介中 Android 专属项目的文案。 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.9 变更：Android 所有对话框（名称、配置文件编辑、确认）改为标题 + 可滚动正文 + 固定底部按钮的结构，并以屏幕高度的 85% 为上限（ScreenFit），在 360 dp 手机横屏或键盘弹出时取消/保存/确认按钮也始终可见。全面屏（edge-to-edge）页面补上了键盘（IME）内边距，编辑中的输入框会滚动到键盘上方；"发送到 PC"、修饰键锁定等重绘后仍保留焦点和键盘。Windows setup-windows.ps1 修复了只安装 python 时参数被错误展开（逆序范围 1..0）的问题，start-windows.bat 改为逐个检查启动器版本并转义 echo 括号，-Firewall 会替换不同端口的规则，控制台与 /setup 在找不到 LAN IP 时给出警告，/setup 增加了"无法连接时请检查"清单。PWA 修复了横屏刘海 Safe Area 与主题色 meta — [CHANGELOG.md](CHANGELOG.md)
- v0.1.8 变更：应用更新器像 HTML5 一样只在 `<` 后是 ASCII 字母时打开标签（`<3 <link …>` 的 `<3` 是文本），`</3 …>` 作为到第一个 `>` 的伪注释跳过，`</>` 不产生任何内容；标签名比较到空白 / `/` / `>` 为止的完整范围，`<link<link …>`、`<link2 <link …>`、`</link <link …>` 里的假 `<link>` 无法再抢走 canonical。`rel` 只用 HTML5 空白分词并只折叠 ASCII 大小写（`ı`、`İ`、开尔文 `K` 不再等于 i/k，末尾垂直制表符不再被 trim 掉）。PC 服务器的 `Host`/`Origin` 只修剪 SP/HTAB，`Host` 端口只接受 1~5 位 ASCII 数字（1~65535），允许的主机名仅为 ASCII 且最多一个末尾点，`AuthThrottle` 在 NaN/无穷时钟下仍保持锁定。为已保存 PC、主题、标签页、修饰键按钮和 PWA 主题选择补强了选中状态无障碍（`setSelected`、`aria-pressed`）— [CHANGELOG.md](CHANGELOG.md)
- v0.1.7 变更：提供更新 APK 的 `UpdateProvider.openFile` 只用 `O_NOFOLLOW` 打开一次，确认 `fstat` 的 `S_ISREG` 后才交出 `ParcelFileDescriptor.dup`（去掉重新打开路径的 TOCTOU）；`storeVerifiedApk` 会先删除残留（包括与其他文件硬链接）的 `.part` 再复查；`apkFileIntact` 用一次 `NOFOLLOW_LINKS` `FileChannel` 打开并在同一通道读取。备份的 `exportedAt` 受 `MAX_AT_MS`（UTC+14 也是 9999 年、16 字符）限制，C1 控制字符（U+0080–U+009F）会被整理并转义。PC 服务器的残余字节排空共用 0.25 秒一个期限，超过 64 个连接以非阻塞 503 拒绝。恢复备份后结果卡片会附上 `还原前本机` 的差异摘要 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.6 变更：应用更新器的后备链接扫描器不再把标签引号属性值里的 `<!--`、`<![CDATA[`、`<!DOCTYPE`、`<?`（如 `<div title="<!--">`）误认为标记，后面的真实 `/releases/tag/` 链接不再丢失；多词 `rel`（`canonical alternate`、`alternate canonical` 等）和 HTML5 数字字符引用（无效码位转为 `U+FFFD`，C1 按 windows-1252 映射）按浏览器处理。备份卡片的“上次 JSON 备份”一行会附上与导出内容（PC、芯片、设置）比较的“与现在相同 / 之后有变更”提示 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.5 变更：应用更新器像 HTML5 分词器一样读取标签和属性，其他属性值或 `<script>`/`<style>`/`<title>`/`<textarea>` 字符串里的假 `rel='canonical'`、注释/属性值/脚本里的假 `</head>` 都不再压过真正的 canonical 链接（任意分块切点结果一致）。已缓冲首字节的流水线请求从请求开始就计时 5 秒期限；工作线程启动失败时不会把别的连接的并发槽位重复释放。连接诊断和标签/芯片/历史截断不会把一个 emoji（代理对）切成两半，Android 与 PWA 的 `✓ 已复制` 按钮在后台、旋转、隐藏标签页时立即复原，备份卡片显示 `上次 JSON 备份：12月26日 16:05（刚刚） · 已保存 PC 2 台` 一行 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.4 变更：PC 服务器 slowloris 防护（从请求首字节起 5 秒整请求期限）与 64 个并发连接上限（超出立即 503 `server_busy` 非阻塞拒绝）、`config.json` 符号链接防护与独占临时文件原子写入、Win32 点击/剪贴板/睡眠异常安全恢复、更新器拒绝链接的 `updates` 目录·6 小时以上孤立 `.part` 清理·0 字节流防护·SHA-256 行严格检查、复制按钮 `✓ 已复制` 反馈（Android·PWA·PC `/setup`）— [CHANGELOG.md](CHANGELOG.md)
- v0.1.3 变更：加强 PC 服务器请求走私边界（重复 Content-Length、空值 Transfer-Encoding 头、重复 Host/Origin 一律拒绝，连接关闭时排空残留字节），损坏 `config.json` 恢复（容忍 BOM、过大/二进制文件及 URL 不安全令牌重新签发），0 字节流不再让更新器死循环，`cleanupStaleApks` 不再保留与 keepName 同名的符号链接，诊断块清理 Unicode 行分隔符（U+2028/U+2029），`Lang.format` 改为单遍替换，"上次成功" 行显示 PC 服务器版本与 ping 延迟 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.2 变更： 更新器 HTML5 空注释（`<!-->`、`<!--->`）与 `--!>`、CDATA 跳过修正，SharedPreferences 类型安全读取（`SafePrefs`），PC 令牌文件更稳健（非对象 JSON 或数字令牌重新签发、按进程临时文件原子替换）与 IPv6 配对 URL 方括号，状态徽章“请检查令牌”并自动采用其他标签页保存的新令牌，拖动中旋转屏幕不再让光标跳飞 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.1 变更：滚动整刻度携带（低速滚动不再被 PC 的四舍五入吞掉，Android 与 PWA）、断开时拖动锁定释放失败会在重连后自动松开 PC 左键、阻止 4 重以上百分号编码的打开网址绕过（服务器与 PWA 最多解码 8 层后按不安全处理）、未读取请求体的响应关闭连接（防请求走私）且 Host 端口仅接受 ASCII 数字、Win32 修饰键释放在任意异常下都松开、更新器的 .part 清理范围与符号链接保护 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.0 变更：连接 · 设置最下方的 `应用信息` 卡片（版本 v0.1.0、4 项请求权限芯片、最低兼容 PC 服务器 v0.0.6 以上、已保存 PC 数徽章），备份导出结果提示显示实际保存的 PC 配置/芯片数量，最终回归审计（`readHtmlTag` 跳过 HTML 注释·DOCTYPE·处理指令、保护引号内的 `>`、非线性扫描线性化、截断预算不返回碎片标签、`\u` 仅 ASCII 4 位十六进制、`RemoteBackup`·PWA `app.js` 守卫、PC 服务器边界再确认）— [CHANGELOG.md](CHANGELOG.md)
- 许可证：GPL-3.0-only

## 组成

| 组件 | 位置 | 说明 |
|---|---|---|
| Windows PC 服务器 | `pc-server/` | 仅 Python 3.9+ 标准库（零第三方依赖）。通过 Win32 `ctypes` 实现真实的鼠标移动/点击/滚动、键盘、音量与媒体键、剪贴板读写、打开 URL、屏幕锁定/关闭/睡眠/重启/关机。在控制台与设置页面显示二维码和局域网 IP。提供 `start-windows.bat` / `setup-windows.ps1` 一键启动。 |
| iPhone 网页应用（PWA） | `pc-server/web/` | 直接由 PC 服务器托管。包含 `manifest.webmanifest`、iOS 添加到主屏幕、三个标签页（触控板 · 媒体/传输 · 连接/设置）、纯中性浅色/深色。 |
| Android 平板应用 | `src/` → `PadRemote-0.1.15.apk` | PadFont/PadCTS v1.2.2+ 液态玻璃框架（三标签浮动坞、5 种应用图标、应用内更新）。 |

## 功能（三个标签页，分区清晰）

### 1. 触控板
- 大尺寸触摸区域：单指移动、轻点=左键、双击=双击、双指拖动=滚动、双指轻点=右键
- 专用按钮栏：**左键 / 滚动（模式）/ 右键**
- **拖动锁定**（保持左键按下）、连接状态徽章、可折叠的**灵敏度调节**
- **双指缩放**：两指张开或捏合即向 PC 发送 **Ctrl+滚轮** 缩放
- **延迟（RTT）徽章 · 自动重连**：状态徽章显示往返延迟（ms），Wi‑Fi 断开后每隔几秒自动重连

### 2. 媒体 · 传输
- **媒体控制**：上一首 / 播放·暂停 / 下一首 + **4 个播放操作键**：后退 5 秒（`←`）· 播放/暂停（`Space`）· 前进 5 秒（`→`）· M 静音（`M`）（YouTube·Netflix）
- **音量**：静音 / − / + / 滑块
- **剪贴板 · 链接传输**：发送文本/链接到 PC、在 PC 上直接打开 URL、获取 PC 剪贴板、最近发送记录
- **快捷 URL 芯片（v0.0.4）**：可保存最多 8 个 http(s) 地址，点按即在 PC 浏览器中打开（沿用同一 URL 白名单与服务器校验）
- **键盘 · 快捷键**：发送文本，Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 方向键 / **显示桌面 · F11 全屏 · Ctrl+W 关闭标签页 · Ctrl+Shift+T 恢复标签页 · Alt+F4 关闭窗口**
- **修饰键锁定 · 快捷键芯片（v0.0.4）**：开启 Ctrl / Shift / Alt / Win 后按下一个键（A–Z · 0–9 · 方向键 · Tab…），会作为一次组合请求发送（Ctrl+A、Shift+Tab…）。发送一次后自动解除，`解除锁定` 会释放 PC 上卡住的修饰键；长按任意键可固定为快捷键芯片
- **PC 电源**：屏幕锁定 / 关闭屏幕 / 睡眠 / 重启 / 关机 — 重启和关机始终先弹出不透明确认对话框

### 3. 连接 · 设置
- **已保存的 PC 配置文件**：最多保存 12 台 PC，点按芯片一键切换名称·主机·端口·令牌·MAC；`保存当前 PC`、删除、v0.0.2 单 PC 设置自动迁移
- **PC 连接**：IP · 端口 · 令牌（可整段粘贴配对 URL）、连接 / 断开 / 测试连接、复制 PC 服务器运行命令
- **Wake-on-LAN（可选）**：输入 MAC（`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`）后点按 **唤醒 PC（WOL）** — 纯 Java UDP 魔术包（102 字节，UDP 9），不新增权限
- **Wake-on-LAN 提示改进（v0.0.4）**：每个目标发送 3 次魔术包，并按结果给出原因提示（未连同一 Wi‑Fi / 套接字失败 / 已发送——请检查 BIOS WOL、有线网卡、快速启动）
- **JSON 备份 · 恢复（v0.0.5）**：在 PC 连接卡片中，`导出备份` / `导入备份` 将已保存的 PC 配置（最多 12 个）、快捷 URL 芯片、快捷键芯片和触控板设置（光标/滚动灵敏度、点按点击、自然滚动、触觉反馈）保存或恢复为一个 JSON 文件。`备份中包含令牌` 默认关闭（不把配对令牌写入文件），不带令牌导入时同一 PC 的现有令牌会保留。Android 使用系统文件选择器（不新增存储权限），PWA 通过文件下载/选择操作，两者格式互通。
- **恢复结果摘要 · PC 服务器兼容提示（v0.0.6）**：导入备份后，卡片显示 PC 配置、URL 芯片、快捷键芯片的新增/更新/跳过数量及跳过原因（无效项、重复、超出上限）。连接时读取 `GET /api/ping` 的版本与功能标志，PC 服务器低于 v0.0.6 时显示更新提示。
- **配置文件编辑 · 复制 · 服务器版本/RTT（v0.0.7）**：用当前配置文件的 `编辑` 在一个窗口中修改名称、IP、端口（已与其他配置文件相同的地址·端口会被拒绝），`复制` 生成新名称的副本并可保存为另一个 PC 的地址。配置状态说明还会显示从 `GET /api/ping` 得到的 PC 服务器版本和往返延迟（ms）（例："• 家里 PC — 刚刚已连接 · v0.0.7 · 12 ms"）。
- **复制连接诊断 · 已保存 PC 摘要（v0.0.8）**：按 PC 连接卡片的 `复制连接诊断` 可一次复制应用版本、PC 地址:端口、连接状态、PC 服务器版本与兼容性（最低 v0.0.6）、状态/ ping RTT（ms）以及上次成功·上次失败时间——**配对令牌连生成器参数都不是，因此绝不会包含在文本中**。已保存 PC 芯片上方显示一行摘要，例如"已保存 3 个 · 最近连接：家里 PC（刚刚）"。
- **PWA 复制连接诊断 · 备份元字段（v0.0.9）**：PWA（PC 服务器 `web/`）的连接 · 设置 → PC 连接卡片也加入 `연결 진단 복사` 按钮，复制与 Android 相同的 8 行诊断块（应用版本 v0.0.9 (PWA)、PC 标签/地址:端口、连接状态、PC 服务器版本与兼容性、状态 RTT、上次成功/上次尝试）。生成器只接受普通值，令牌连参数都不是，并把标签与错误标签中的控制字符/换行整理为一行，防止伪造行。Android `RemoteBackup` 与 PWA 备份 JSON 写入 `schema: "PadRemote.backup.v1"` 和 `exportedAt`（ms），没有 `schema` 的旧 v1 备份仍可导入，其他 `schema` 值被拒绝。
- **应用信息卡片 · 备份导出结果（v0.1.0）**：连接 · 设置最下方新增 `应用信息` 卡片，一览应用版本（v0.1.0）、4 项请求权限（`INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`）换行芯片、最低兼容 PC 服务器（v0.0.6 以上）和已保存 PC 数徽章（`已保存 PC N/12`）。导出备份 JSON 时，提示条和结果说明会显示实际写入的 PC 配置与芯片数（如“已保存 PC 配置 2 个、芯片 3 个。”）；PWA 导出提示也显示相同数量。
- **滚动携带 · 断线安全（v0.1.1）**：滚轮增量以整刻度发送并把余数带到下一次移动，低滚动灵敏度下慢慢拖也不再被 PC 四舍五入成 0（Android 的 `TrackpadMath.carryWheel`、PWA 的 `takeWheel`）。拖动锁定期间因连接中断导致左键松开失败时，重连成功的一刻会自动松开 PC 的左键。
- **检查令牌徽章 · 旋转安全（v0.1.2）**：PC 服务器令牌变更后请求返回 401 时，状态徽章直接显示**请检查令牌**而不是笼统的断开；其他标签页或新配对链接保存的新令牌会在回到该标签页时自动采用。旋转屏幕或从后台返回时不会再让光标大幅跳动（PWA）。
- **复制 ✓ 反馈（v0.1.4）**：连接 · 设置的 `复制 PC 服务器运行命令`·`复制连接诊断` 按钮（Android·PWA）和 PC `/setup` 页面的 `复制配对 URL`·`复制令牌` 按钮在复制成功后变为 `✓ 已复制` 并保持 1.8 秒；失败时绝不假装成功，只提示失败。
- **备份时间戳一行（v0.1.5）**：PC 连接卡片的备份区显示一行 `上次 JSON 备份：… · 已保存 PC N 台`。导出真正成功后记住时间（Android `SafePrefs` 的 `long`，PWA `localStorage`）；从未备份显示“尚未备份”。
- **备份变更提示（v0.1.6）**：PC 连接卡片的“上次 JSON 备份”一行比较上次导出内容的指纹（PC 配置、URL/快捷键芯片、触控板设置，不含令牌）与当前设置，相同则显示 ` · 与现在相同`，有变化则显示 ` · 之后有变更`（Android · PWA）。
- **按钮与弹窗字号审计（v0.1.11）**：40dp 按钮、17/14sp 弹窗、20dp 内边距、1.25/1.2 倍字体缩放上限（UiScale）、按屏幕截断的更新摘要、420dp 平板按钮行、两行设置标题、PWA 40px 按钮 / 85dvh 滚动确认窗、紧凑 PC /setup。
- **延迟范围·抖动 · 固定快捷键芯片管理（v0.1.15）**：连接质量行附带最近样本的 `8~19ms` 范围、`흔들림 3ms` 抖动与 `표본 5개`（`ConnectionQuality.minMs`·`maxMs`·`jitterMs`·`sampleCount`），已固定的快捷键芯片新增数量·顺序状态行与 `칩 편집 (원탭 해제)`、`전체 초기화`（确认窗口）按钮（Android·PWA）。
- **连接质量一行摘要 · 快速重连（v0.1.14）**：在触控板状态徽章下方和 PC 连接卡片显示 `12ms · 양호` / `85ms · 보통` / `210ms · 느림`，并与最近 5 次成功的中位数比较（`평소 12ms` / `평소보다 느림`，`ConnectionQuality`）。失败时显示原因提示（令牌、PC 睡眠、防火墙、同一 Wi‑Fi）和 `빠른 재연결` 按钮（Android · PWA）。
- **快捷键预设 · 多显示器（v0.1.13）**：键盘卡片顶部的一行紧凑预设（`Alt+Tab` · `Win+Shift+S` 截图 · `Ctrl+C`/`V` · 显示桌面 · 上一首/播放/下一首）与多显示器预设（`Win+Shift+←/→` 移动窗口 · `Win+P` 显示模式）。预设条横向滚动，360dp 下不换行、不截断，长按可固定为我的快捷键芯片（Android + PWA）。
- **交叉审计与实时重排（v0.1.12）**：更新器 JSON 解析器拒绝原始控制字符（RFC 8259），PEM 私钥块遮蔽（`[REDACTED]`，含截断块与 PGP）并先剔除未配对代理项，修复 `AppUpdater.progressPercent` 的 `done*100` Long 溢出，丢弃不可见 projection 列名（NBSP · U+3000 · BOM · 零宽），平板纵向按钮改为 WRAP_CONTENT 胶囊（`UiScale.verticalButtonWidthSpec`），打开中的弹窗实时重算字体缩放/密度并在旋转时重设宽度（`refitActiveDialogText` · `resizeActiveDialog` · `dialogWidthPx`），`GlassDock` 无障碍查询空值安全，PWA 同步 PEM 遮蔽、与 Android 一致的 MAC 遮蔽以及宽屏 `.btn.full` 胶囊。
- **令牌遮蔽 · 最近连接 · 一键恢复 · 诊断报告 · 更新进度（v0.1.10）**：连接卡片的令牌输入框默认遮蔽，带 `보기`/`숨기기` 与 `토큰 복사`（✓ 복사됨）按钮；粘贴配对 URL 时令牌转入遮蔽输入框，已保存 PC 配置摘要中的令牌也会遮蔽（`ab••••yz`/`a••••`/`••••`）。显示 `마지막 연결 · 오늘 01:20` / 昨天 / 日期 / `연결 기록 없음`；失败时**一键恢复**清除旧错误与退避、检查 `/api/ping` 与 `/api/status`，给出 `토큰 확인 필요`、`같은 Wi‑Fi · 방화벽 확인`、`PC 깨우기(WOL)`（保存 MAC 时）或重试（Android·PWA）。`진단 로그 내보내기` 只保留应用/服务器版本、RTT、最后错误代码、Wi‑Fi 状态、已保存 PC/芯片数，令牌·认证头·配对 URL 机密为 `[REDACTED]`，MAC 为 `AA:BB:CC:••:••:••`，IP 为 `192.168.•.•`。JSON 备份在应用前校验 schema、版本、类型、大小、嵌套，显示问题字段与原因且失败时不做部分应用。Android 更新流式写入 `.part` 文件并显示进度，校验大小、SHA-256 与 APK 结构后才替换旧 APK，失败时提供 `다시 시도`。 设置标签页改为 Android 8 个、PWA 5 个可折叠分组：默认全部收起，标题右侧显示实时状态，一次只展开一个（功能不减，旋转后保留已展开分组）。锁定修饰键时按下不支持组合的键会提示已解除锁定，而不再悄悄解除。
- **实际使用画面·键盘·Windows 启动修复（v0.1.9）**：对话框正文可滚动、底部按钮固定（最高为屏幕 85%），全面屏页面按 IME 内边距收缩，使输入框升到键盘上方，界面重绘后仍保留正在编辑的输入框焦点与键盘（Android）。Windows PowerShell 启动脚本在只装了 python 的电脑上也能正确传参、更新防火墙规则端口、找不到 LAN IP 时给出警告，PC /setup 页增加了无法连接时的检查清单（同一 Wi‑Fi、防火墙、Android 粘贴配对 URL、iPhone 添加到主屏幕）。PWA 在横屏时遵守刘海 Safe Area，手动浅色/深色主题会同步到 theme-color meta。
- **选中状态无障碍（v0.1.8）**：已保存 PC 配置文件、主题/语言选项、底部标签页和已开启的修饰键锁定按钮同时带上 `setSelected`，TalkBack 除了「已选择」文案还会读出选中状态；PWA 的深色/浅色/自动主题按钮公开 `aria-pressed`，URL/快捷键芯片行是带名称的 `role="group"` 容器。
- **恢复差异摘要（v0.1.7）**：恢复备份后，结果卡片下方会显示「还原前本机：PC 1 台 · URL 芯片 2 个 · 快捷键芯片 0 个」「变化：PC 1 → 2 台（+1） · URL 芯片 2 → 3 个（+1）」「本次还原的备份：2026-12-26 15:40 · PC 2 台 · …」（Android · PWA）。数量相同时按内容指纹比较，备份时刻在 UTC+14 也保持 9999 年 16 字符。
- **上次成功行显示服务器版本 · 延迟（v0.1.3）**：连接 · 设置的 "上次成功" 行和已保存 PC 状态说明会一并显示当前 PC 服务器的版本与 ping 往返延迟（例："上次成功：刚刚 · v0.1.3 · 4ms"，PWA 为 "上次成功：刚刚 (14:50) · v0.1.3"）。
- **触控板行为**：光标与滚动灵敏度（20–300%）、轻点点击、自然滚动、触感反馈
- **显示 · 主题**：自动 / 浅色 / 深色
- **液态玻璃**：底部栏（`dock_glass_pct`）与卡片（`card_glass_pct`）两个独立的 0–100% 滑块，100% 完全透明，**所有对话框始终不透明（`DIALOG_PERCENT=0`）**
- **语言**：한국어 · English · 简体中文 · 日本語 · Русский · ไทย + 跟随设备语言
- **5 种应用图标**：经典遥控（默认）/ 单色深色 / 极简白 / 光标指针 / 媒体控制 — 桌面图标与应用内标志同步切换
- **应用更新**：检查 GitHub `WaraGe/PadRemote`，启动弹窗 ON/OFF，SHA-256 校验，403→302 回退

## 快速开始

### 1) Windows PC
1. 解压 `PadRemote-pc-server.zip`，运行 `start-windows.bat`（或 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。
2. 控制台显示 **Pairing URL** 和 **二维码**，PC 浏览器打开设置页面（`/setup`）。
3. 使用期间保持窗口开启。（需要 Python 3.9+，无需安装任何额外包。）

### 2) iPhone
在 Safari 打开二维码/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 添加到主屏幕**。

### 3) Android（OPD2515 等）
安装 `PadRemote-0.1.15.apk` → **连接 · 设置 → PC 连接**：粘贴整段配对 URL，或输入 IP · 端口 · 令牌 → **连接**。

## 安全

- 所有 `/api/*` 都要求 **配对令牌**（每次安装随机生成一次，保存在 `%APPDATA%\PadRemote\config.json`），通过 `X-PadRemote-Token` 请求头传递并以**常量时间比较**校验。缺失或错误返回 401。
- 默认绑定局域网（`0.0.0.0:8765`）。**仅在可信的家庭 Wi‑Fi 中使用**，切勿通过路由器端口转发暴露到互联网。
- 显示二维码与令牌的 `/setup` 页面**仅本机（回环）可访问**（IPv4 `127.0.0.0/8`、IPv6 `::1`、IPv4 映射 `::ffff:127.0.0.1`，以 `ipaddress` 判定）。
- **CSRF / Origin / DNS 重绑定防护**：`/api/*` 拒绝其他来源的 `Origin`（403 `forbidden_origin`）、`Sec-Fetch-Site: cross-site` 以及公网域名 `Host`（403 `forbidden_host`）；绝不发送 `Access-Control-Allow-Origin`，`OPTIONS` 返回 405。
- **认证暴力破解防护（v0.0.4）**：同一设备 60 秒内输错令牌 10 次即锁定 30 秒（重复最多 5 分钟），返回 HTTP 429 `too_many_attempts` 与 `Retry-After`；令牌正确即清除记录。拒绝分块请求体（`Transfer-Encoding`）并关闭连接，空闲 keep-alive 连接 30 秒超时。
- **安全复审（v0.0.5）**：客户端地址按 IPv6 归一化（`::ffff:127.0.0.1`、`::ffff:7f00:1`、`0:0:0:0:0:0:0:1` → 同一键），换地址族无法把尝试额度翻倍；限流表按不重复客户端数封顶，满表时仍保留锁定加倍等级。重复/非数字 `Content-Length`（正负号、下划线、非 ASCII 数字）返回 400；`/api/openurl` 拒绝 `%0a`、`%250a` 等编码/双重编码控制字符与反斜杠、含百分号的主机和非 ASCII 端口；`/api/clipboard` 的非字符串文本返回 400 `bad_text`。Win32 的 `release_modifiers` 在一个键释放失败时仍会重试全部四个修饰键，`SendInput` 失败会附带 Win32 错误码。
- **兼容与帧处理审计（v0.0.6）**：`GET /api/ping`（需令牌）返回 `serverVersion`、`apiVersion`、`capabilities`，`/api/status` 也包含相同字段。`HEAD` 响应只发头部不发正文；31 位以上（含 4,300 位以上）的 `Content-Length` 立即返回 413 `payload_too_large`。接受无 charset 的 UTF-8 `Content-Type` 正文与 UTF-8 BOM；Win32 输入序列（combo、`release_modifiers`、点击、打字、音量）在线程间串行化；`AuthThrottle` 在并发请求下仍遵守尝试上限，并先清理过期失败记录再驱逐有效锁定。非 UTF-8 控制台也不再因横幅崩溃。
- **收尾审计（v0.0.7）**：时钟回拨（如 NTP 校时）时，`AuthThrottle` 以最高水位继续计算经过时间，旧失败记录不会永久残留、锁定时间也不会被拉长，长时间后会正常过期。`--port`、`PADREMOTE_PORT` 只接受 ASCII 数字（`８０`、`8_765`、`+80` 被拒绝，不会绑定到别端口），错误信息在 cp1252/ASCII stderr 下也不会崩溃。Win32 `_input_lock` 仍是唯一的可重入锁，长文本输入、音量改为按 SendInput 批次/按键加锁。Android JSON 解析器限制嵌套 64 层（更深输入被忽略、不会栈溢出），`readHtmlTag` 在 1~N 字节任意切分与重叠前缀下都返回与整体扫描相同的标签且为线性时间；最大备份（43,463 字节）在 256 KiB 上限内往返完整。
- **收尾回归审计（v0.0.8）**：200 发布 HTML 现在优先读取 `<link rel="canonical">` → `og:url` → `twitter:url`，不会被正文里的其他发布链接误导（1 字节切分、大小写、单引号、实体与 `&amp;` 下结果一致）。`.sha256` 只接受真正的 sha256sum / BSD / `sha256:` 行，拒绝埋在 URL、JSON 或单词里的 64 位十六进制串。损坏或过期的待安装 APK 由 `apkFileIntact`/`pendingState` 检测并删除，`cleanupStaleApks` 清理旧 APK、`.part` 残留与孤立 `.idsig`。备份安全拒绝 64 层与 10 万层嵌套，孤立代理项以 `\uXXXX` 导出使 UTF-8 往返逐字节一致，256 KiB 上限按 UTF-8 字节而非字符数检查。系统深色/浅色切换时，已打开对话框的背景、文字、输入框与按钮配色即时刷新，重建后未保存的连接输入仍保留。`onDestroy` 释放进行中的更新回调，避免活动泄漏。
- **最终审计（v0.0.9）**：Android 与 PWA 备份只读取文档的顶层成员，`{"meta":{"app":"OtherApp","profiles":[…]}}` 这类嵌套文档不会被误读为备份（嵌套的 profiles/芯片/设置不会导入），超过 64 层（含 65 层与 10 万层）的嵌套被安全拒绝（PWA 在 `JSON.parse` 前用跳过字符串与转义的原文扫描检查）。孤立代理项在 Android 以 `\uXXXX` 转义、在 PWA 由 `JSON.stringify` 转义，UTF-8 往返逐字节一致。`AppUpdater` JSON 解析器在 `\u` 转义只接受正好 4 位十六进制（拒绝 `\u+123`），`cleanupStaleApks` 把 `.part`/`.idsig` 清理限定为 `PadRemote-` 前缀文件，不会删除其他应用文件。Win32 `volume` 以调用为单位加锁（`_volume_lock`，顺序 `_volume_lock` → `_input_lock`），防止并发相反目标（90↔10）的按键交错，`SendInput` 中途失败时只把实际发出的按键计入 `_volume`。`ConnectionDiagnostics` 通过反射、静态与 6 语言动态测试再次确认没有令牌参数、认证头或令牌文本；`GET /api/ping`、HEAD 无正文、`AuthThrottle` 高水位时钟、`parse_port_arg`、cp1252 控制台、`_input_lock`、`readHtmlTag` canonical 优先、`parseSha256File`、prerelease/draft 拒绝均以回归测试再次固定。
- **深度审计（v0.1.1）**：打开网址的百分号解码最多 8 层，若达到上限仍在变化则判为不安全，堵住了 4 重编码换行（`%252525250a`）绕过（服务器与 PWA 一致）。PC 服务器在不读取请求体的响应（POST 非 `/api` 的 404、带请求体的 OPTIONS/GET/HEAD）上关闭连接以防请求走私，Host 端口只接受 ASCII 数字；Win32 修饰键释放在 OSError 等非 BackendError 异常下也会松开所有按键。更新器 `storeVerifiedApk` 的 `.part` 清理只限 `PadRemote-` 前缀，不把符号链接当成待安装 APK，删除时也只删链接本身。重新确认了打开对话框的主题重绘（`restyleActiveDialog`）与 6 种语言 README。
- **最终审计（v0.1.2）**：更新器 HTML 扫描器立即结束 HTML5 空注释 `<!-->`、`<!--->`，也识别 `--!>`，CDATA 跳到 `]]>`，DOCTYPE 只在引号外的 `>` 结束，其余 `<!…` / `<?…` 按第一个 `>` 处理，注释/声明中的假 `/releases/tag/` 链接或孤立引号不再遮住 canonical 链接（1 字节切分结果一致，线性时间）。更新器状态、折叠区、连接设置不再直接调用 `getInt/getString/getBoolean/getLong`（值类型不符会抛 `ClassCastException`），改由 `getAll()` 快照经 `SafePrefs` 读取并回退默认值。PC 服务器在 `config.json` 为非对象 JSON 或数字令牌时不再崩溃而重新签发令牌，用每进程临时文件原子替换，并在 `/setup` 与横幅中为 IPv6 地址加方括号；IPv6 `Host`/`Origin` 防护和缺少 CORS 头再次用 HTTP 测试固定。
- **安全·验证审计（v0.1.10）**：用 JVM 测试固定令牌遮蔽规则（8 位以上 `ab••••yz`、4–7 位 `a••••`、更短 `••••`）、最近连接的今天/昨天/日期与时区边界（`ConnectionRecovery`，KST/UTC）、一键恢复状态机（`/api/ping` → `/api/status` → 令牌/网络/重试/成功）。`RemoteBackup.validate` 以字段名与原因拒绝错误的 app、version（字符串·小数·0·更高版本）、schema、exportedAt、includeTokens、profiles/urlChips/keyChips、settings.* 类型、超过 256 KiB 与嵌套过深，并确认拒绝时 `backup == null`（无部分应用）。`DiagnosticReport` 以六种语言确认会清除 URL `token=`、认证头、Bearer、长 hex/令牌串、MAC 与 IPv4 且只保留遮蔽值。更新进度文本（百分比·MB，无 Content-Length 回退）、`.part` 流式→大小·SHA-256·APK 结构校验→原子替换，以及失败·截断·404·0 字节·超大·SHA 不一致时保留旧 APK 并重试成功均由回环 HTTP 服务器验证。还固定了 Android·PWA 源码不变量（默认遮蔽令牌、恢复按钮与 WOL 条件、校验后再应用、诊断报告不传令牌、66 个新键 6 种语言与占位符一致）。 用 JVM 检查与 quickjs 沙盒固定了紧凑分组（默认收起、单项展开、实时副标题、无障碍状态）、错误权限/签名文案的移除以及静默忽略的移除（更新中切换主题、无组合按键）。
- **实际使用审计（v0.1.9）**：用 JVM 测试固定了 85% 对话框上限（ScreenFit）、键盘可用高度预算、滚动正文上限与 IME 底部内边距（含 360 dp 横屏、键盘打开、平板三种场景）；源码不变式确认三个对话框都经过 startDialogFrame/showDialogFrame、只有一处原始 new Dialog(this)、按钮行固定在滚动区外、ime() 内边距、焦点输入框滚动、render() 恢复焦点/键盘、setAccessibilityPaneTitle 与 SOFT_INPUT_ADJUST_RESIZE。Python 测试检查 Windows 脚本（Select-Object -Skip 1、防火墙端口过滤、批处理块内括号转义含阳性对照）、无 LAN 警告的有无、/setup 清单与 PWA 安全区/theme-color/缓存。更新器、备份、RestoreDelta、AuthThrottle、Host/Origin 守卫由既有回归测试重新确认。
- **深度审计（v0.1.8）**：应用更新器按 HTML5 分词规则打开标签——`<` 后不是 ASCII 字母即文本（`<3 <link …>`），`</` 后不是字母的 `</3 …>` 是到第一个 `>` 的伪注释，`</>` 什么也不产生——并比较到空白/`/`/`>` 的完整标签名，阻止 `<link<link …>`、`<link2 <link …>`、`</link <link …>` 中的假链接以及对 `<script<x>` 的原始文本误判。`rel` 只按 ASCII 空白分词并用 `asciiEqualsIgnoreCase` 比较（不折叠 U+0131 `ı`、U+0130 `İ`、U+212A 开尔文 `K`，不修剪控制字节），垂直制表符 U+000B 不再是 HTML5 空白；从 1 字节开始的任意分块切点与一次性读取结果相同。PC 服务器只把 SP/HTAB 当 OWS 修剪 `Host`/`Origin`/`Sec-Fetch-Site`（拒绝 U+00A0、U+0085、U+000B），`Host` 端口只接受 1~5 位 ASCII 数字 1~65535（拒绝全角数字、0、20 位长串），允许的主机名只含 ASCII 且最多一个末尾点（拒绝 `localhost..`、全角字母、开尔文）；`parse_port_arg` 拒绝 Unicode 空白，`AuthThrottle` 把 NaN/±inf 读数替换为最后的正常时间（不会绕过锁定，`until - now` 不再是 NaN；64 个并发线程仍不超尝试上限）。并复查了 `RestoreDelta`、`MAX_AT_MS`（253402250399999，UTC+14 的 `9999-12-31 23:59`）、不含令牌的 `backupSignature`、C1 清理、`quote` 转义、旋转保存、0.25 秒排空期限和非阻塞 503。
- **深度审计（v0.1.7）**：`UpdateProvider.openFile` 用 `O_NOFOLLOW` 只打开一次，确认 `fstat` `S_ISREG` 后才返回 `ParcelFileDescriptor.dup`（消除重新打开路径的 TOCTOU）；`storeVerifiedApk` 先删除残留的 `.part`（包括与其他文件硬链接的）并复查，打开后仍是链接或非普通文件则拒绝写入；`apkFileIntact` 以一次 `NOFOLLOW_LINKS` `FileChannel` 打开，在同一通道用定位读取读大小、头部和 EOCD。1400 字（4,200 字节）·4200 字韩文标题页面在所有切块下都能读出。备份 `exportedAt` 只接受不大于 `MAX_AT_MS`（253402250399999 — UTC+14 的 9999-12-31 23:59），16 位时刻被忽略；C1 控制字符（U+0080–U+009F）在标签中清理为空格，在 JSON 中写作 `\uXXXX`。服务器排空共用 0.25 秒期限，超过 64 个连接以非阻塞 503 拒绝，并复查了 C1 日志路径、`config.json` 符号链接·原子写入与 Win32 `BaseException` 恢复。
- **深度审计（v0.1.6）**：更新器的后备标记扫描器用能识别引号的 mode 5 跳过普通标签，引号属性值里的注释/CDATA/DOCTYPE/PI 开头（`<div title="<!--">`）不再吞掉后面的真实 `/releases/tag/` 链接（属性值内 `href` 的标记照常读取；从 1 字节起的每个分块切分结果一致）。重新固定了多词 `rel`（`canonical alternate`、`alternate canonical`、实体分隔符、大小写）与 HTML5 数字字符引用（U+0000、代理项和越界转为 `U+FFFD`，C1 按 windows-1252）、`.part` 6 小时边界和只删除植入的 `.part` 链接（目标不变）。PC 服务器用真实 HTTP 重查：`Transfer-Encoding` 与重复 `Content-Length` 400，重复 `Host`/`Origin` 与 `cross-site` 403，带正体的 GET 返回 `Connection: close` 并排空残余字节，U+2028/U+2029 日志平展，`config.json` 符号链接防护；`SafePrefs` 之外原始 getter 为 0。
- **深度审计（v0.1.5）**：更新器的 canonical 提取用能识别引号的 HTML5 属性解析器跳过非 `<link>`/`<meta>` 元素头部，并跳过 `script`/`style`/`title`/`textarea` 等原始文本内容；头部结束扫描是跨分块续跑的 HTML5 分词器（注释、DOCTYPE、CDATA、处理指令、引号属性、原始文本）——其他属性值或脚本字符串里的假 `rel='canonical'`、假 `</head>` 不再生效，任意分块切点结果一致。`updatesDirSafe` 还拒绝父目录为符号链接的 updates 目录；6 小时孤儿 `.part` 边界恰好 6 小时保留、超过 1ms 删除。PC 服务器读取器对缓冲中已有字节的流水线请求从请求开始计 5 秒；连接槽位只在 `shutdown_request` 归还（线程启动失败不再重复递减）；`sanitize_log_path` 把 U+2028/U+2029 变成 `?`；Win32 清理助手捕获 `BaseException`，`clipboard_set` 把 `GlobalAlloc`/`GlobalLock` 异常映射为 `BackendError`。连接诊断与标签/芯片/历史截断不拆开 emoji 代理对；Android 在暂停/恢复/重建时立即恢复复制反馈，PWA 在标签隐藏/`pagehide` 时恢复。
- **最终审计（v0.1.4）**：PC 服务器在请求首字节起 5 秒内未收齐整个请求（请求行、头、主体）就关闭连接（`_RequestDeadlineReader`，slowloris），超过 64 个并发连接时不创建线程而立即以 503 `server_busy` 拒绝。`config.json` 不跟随符号链接读取，而以独占临时文件（`O_EXCL`、0600、fsync）经 `os.replace` 原子替换；Win32 点击在按钮抬起失败时也会放下按钮，剪贴板访问串行化，睡眠/电源异常映射为 `BackendError`。更新器拒绝链接的 `updates` 目录，只清理超过 6 小时的孤立 `.part`，对永远返回 0 的流以 `IOException("empty read")` 失败，并严格拒绝 SHA-256 行中的控制字符与 BOM。`SafePrefs` 之外的原生 SharedPreferences getter 为 0 处，标签页隐藏/恢复时卡住的 ping、移动循环与失败的修饰键释放会自动恢复。
- **最终审计（v0.1.3）**：不读取请求体的响应路径现在会拒绝重复的 `Content-Length`（即使第一行为 0）、空值的 `Transfer-Encoding` 头以及重复的 `Host`/`Origin`（403 / 关闭连接），关闭连接时只排空已到达的字节（最多 64 KiB），防止 TCP RST 丢弃回复或让走私数据留在复用的套接字上。损坏的 `config.json` 最多读取 64 KiB，容忍开头 BOM，控制字符、空格、`&`、`#`、非 ASCII、超过 128 字的令牌都会重新签发。更新器 `readHtmlTag` 在只返回 0 字节的流上以 `IOException` 结束（不再死循环），`cleanupStaleApks` 不再保留与 `keepName` 同名的符号链接，DOCTYPE 内部子集（含引号、`>`、`-->`）在 1 字节切分下仍为线性。连接诊断也会把 U+2028/U+2029 换成空格，`Lang.format` 单遍替换使 PC 名中的 `{2}` 保持原样。PWA 备份上限按 UTF-8 字节计算，旋转/隐藏标签页时丢弃未发送的滚动刻度。
- **最终审计（v0.1.0）**：200 发布页 HTML 扫描不再把 HTML 注释（`<!-- … -->`）、`<!DOCTYPE>` 和处理指令（`<?…?>`）当作元素，注释掉的 canonical 链接或 DOCTYPE 中的发布 URL 不再获胜；引号属性内的 `>` 不再提前结束元素。在 40 万字符属性、未闭合的 `</head`、2 万条注释下仍保持线性，2 MB 扫描预算在标签中间截断时不返回碎片标签，而是以 "response too large" 结束（预算内的完整标签仍会采用）。`\u` 转义只接受 4 位 ASCII 十六进制（拒绝全角/阿拉伯数字），`parseSha256File` 保持严格行格式，`cleanupStaleApks` 只清理 `PadRemote-` 前缀的 APK·`.part`·`.idsig`。备份守卫（schema/exportedAt、仅顶层成员、拒绝深度 64 以上、孤立代理项 UTF-8）、`ConnectionDiagnostics` 令牌排除和 PC 服务器边界（`_volume_lock`、`_input_lock`、`GET /api/ping`、HEAD 无正文、`AuthThrottle` 高水位时钟、`parse_port_arg`、cp1252 控制台）均以回归测试再次固定。
- “在 PC 上打开 URL”**只允许 `http://` 与 `https://`** — `file://`、`cmd://`、`javascript:`、`data:` 等都会被应用与服务器双方拒绝。反斜杠（`http://host\@evil`）、零宽/双向等不可见 Unicode 格式字符、C1 控制字符和超出范围的端口同样拒绝。
- 重启与关机在 API 层必须带 JSON 布尔值 `"confirm": true`（`"true"`、`1` 均无效），否则返回 400；应用/PWA 始终先显示不透明确认对话框。
- Android 权限恰好四个：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。无 root、无钩子、无前台服务。

## PC 服务器 API（均需 `X-PadRemote-Token` 请求头）

| 方法 · 路径 | 请求体 | 说明 |
|---|---|---|
| `GET /api/status` | – | PC 名称、版本、平台 |
| `GET /api/ping` | – | v0.0.6：`serverVersion`·`apiVersion`·`capabilities`·`pong`（旧版服务器返回 405） |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | 相对移动光标（px） |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | 点击 |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | 按下/松开（拖动锁定） |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | 滚轮滚动 |
| `POST /api/mouse/zoom` | `{"delta":2}` | 双指缩放 — Ctrl+滚轮，每格 1 档（限 ±10） |
| `POST /api/key` | `{"action":"ctrl_c"}` 或 `{"action":"type","text":"..."}` | 白名单按键/快捷键、输入文本 · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | 媒体键 |
| `POST /api/volume` | `{"value":40}` | 音量（按步进按键） |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | 读写 PC 剪贴板 |
| `POST /api/openurl` | `{"url":"https://..."}` | 用 PC 默认浏览器打开（仅 http/https） |
| `POST /api/power` | `{"action":"lock","confirm":false}` | 锁定/关闭屏幕/睡眠（重启、关机需 confirm=true） |

## 从源码构建

```bash
# Android（JDK 17 + Android SDK 35 build-tools 35.0.0，不使用 Gradle）
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 测试（JVM 6,215 项检查 + Python 274 个测试）
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# 单独运行 PC 服务器（开发用；非 Windows 主机上输入控制返回 501）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 验证状态（如实记录）

- **自动化测试通过**：JVM 6,215 项检查（协议序列化、URL 白名单、灵敏度/手势计算、中性背景/不透明对话框不变量、5 图标一致性、`AppUpdater` 403→302 回退、SHA-256、6 语言键；v0.0.3 `PcProfiles` MAC 校验、102 字节魔术包、序列化/迁移、`WakeOnLan.broadcastTargets`、`onConfigurationChanged` 手势取消/焦点恢复、新增 31 个键 × 6 语言、PWA 退避/SW/播放行）· Python 274 个测试（401/200、常量时间令牌、URL 协议、模拟剪贴板、命令分发、PWA 静态资源、manifest、纯中性 CSS、二维码编码器，v0.0.2 双指缩放/快捷键/40 字节 Win32 `INPUT` 模拟，v0.0.3 Origin · Sec-Fetch-Site · Host 防护 403、无 CORS 头、回环地址格式、负 Content-Length 400、深层嵌套 JSON 400、严格布尔 `confirm`、URL 加固、M/Space/方向键映射；v0.0.5 IPv6 限流归一化、满表锁定加倍、重复 Content-Length 400、双重编码 URL 400、`RemoteBackup` 默认不含令牌/上限/合并、`QuickChips` 分隔符转义、4 种 MAC 写法、WOL 失败容错、WCAG 对比度、6 语言占位符一致）。 v0.0.6：兼容提示、恢复摘要、HEAD 无正文、31 位 Content-Length 413、UTF-8 正文、Win32 输入串行化、限流并发/过期、`readHtmlTag` 超 512KB HTML、`parseSha256File` 严格 64 位、拒绝 prerelease/draft、PWA 备份往返（quickjs）、WCAG 对比度。 v0.0.7：配置编辑/复制辅助与状态说明版本/RTT、`readHtmlTag` 1~48 字节切分/重叠前缀/300k 线性、JSON 嵌套 64 限制（10 万深安全）、最大备份 43,463 B 往返与超限拒绝、`PcProfiles` 冲突/复制、6 语言键、WCAG 对比维持；Python：`AuthThrottle` 时钟回拨与长期过期、`/api/ping` Origin/Host/Sec-Fetch-Site/令牌 HTTP 边界、严格端口与 cp1252 错误控制台、`_input_lock` 混合负载与批次/按键加锁、PWA 接受 0.0.7 服务器。 v0.0.8：连接诊断 6 语言·不含令牌·防换行注入，PC 配置摘要，`readHtmlTag` canonical/og:url/twitter:url 优先（8 种切分），严格 sha256sum 行，`apkFileIntact`/`cleanupStaleApks`，备份嵌套 64/10 万安全·孤立代理项 `\uXXXX`·UTF-8 字节上限，对话框配色钩子·输入状态保留·`onDestroy` 回调释放，WCAG 对比维持；Python：HEAD 401/403/404/429 无正文、`/api/ping` 查询与令牌位置、`AuthThrottle` 反复时钟回拨、ASCII 流控制台、Win32 12 线程混合负载、PWA `padremote-v0.0.8` 与 Unicode/代理项备份往返。 v0.0.9：PWA 复制连接诊断（不含令牌·防换行注入）、备份 schema/exportedAt·仅顶层成员·拒绝 64/65/10 万层嵌套·代理项 `\uXXXX` 有效 UTF-8、AppUpdater `\u` 4 位十六进制与 PadRemote 范围清理、Win32 并发音量一致性与部分失败状态；Python：`GET /api/ping`·HEAD 无正文·`AuthThrottle` 高水位·`parse_port_arg`·cp1252 控制台、PWA quickjs 诊断/备份/360px、WCAG 对比度维持。 v0.1.0：应用信息卡片（4 项权限芯片、最低服务器、已保存 PC 徽章）与导出数量、`readHtmlTag` 注释/DOCTYPE/PI、引号内 `>`、线性扫描（40 万属性、未闭合 `</head`、2 万注释）、预算 1..60 无碎片、全角/阿拉伯 `\u` 拒绝、`RemoteBackup`/PWA 守卫、PC 服务器边界、Win32 锁、WCAG 对比度再确认。 v0.1.1：整刻度携带（12×0.1 → 1 刻度，总和不变）、`storeVerifiedApk` 仅清理 PadRemote 前缀、符号链接（不作为待安装 APK，只删链接，目标不变）、`onConfigurationChanged` 重绘；Python：8 轮 fail-closed 解码（1~12 重编码 `%0a` 均拒绝）、Host 全角端口 403、非 `/api` 的 POST 与带请求体的 OPTIONS·GET 关闭连接（仅一个响应）、20 万重嵌套 JSON 400、Win32 OSError 下修饰键全部松开（组合键·缩放·`release_modifiers`·单键）、PWA 8 轮 fail-closed URL 守卫、断线时释放拖动锁定与重连重试、整刻度滚动。 v0.1.3：0 字节流 `IOException`·`MAX_ZERO_READS` 16，keepName 符号链接删除（目标不变），DOCTYPE 内部子集 1~24 字节切分与约 37 万字符 7 字节读取线性（<2 秒），诊断 U+2028/U+2029 防伪造行，`Lang.format` 单遍替换，`ProfileStatus.withServerInfo`；Python：config BOM 恢复、11 种 URL 不安全令牌重新签发、超过 64 KiB/二进制/空文件重新签发，重复 CL（GET/HEAD/OPTIONS）单响应后关闭，空 TE 400/关闭，重复 Host/Origin 403，40 KB 正文排空后回复完整送达，PWA 诊断分隔符与 NaN 时间戳、UTF-8 备份上限（9 万韩文字符拒绝）、`connLast` 版本、旋转/隐藏时丢弃待发送滚动。 v0.1.4：请求首字节起 5 秒（头、请求行、主体滴流）关闭，超过 64 个连接时 503 非阻塞且释放槽位后恢复 200，keep-alive 空闲 5.6 秒后复用与管道 200，`config.json` 符号链接目标不变·链接被替换·0600·无临时文件，Win32 点击按钮抬起恢复·6 线程剪贴板串行（同时打开最多 1）·电源异常 `backend_error`，PWA 复制按钮 `✓ 已复制` 切换·1.8 秒恢复·失败时保留标签，隐藏中卡住的 ping/移动在恢复后重新开始；JVM：拒绝链接的 updates 目录、6 小时孤立 `.part` 边界、`readText`/`readDownloadBody` 0 字节流 `empty read`、`parseSha256File` BOM/控制字符拒绝、原生 prefs getter 0 处扫描、`copy_done_label` 6 种语言、MainActivity/PWA 源码不变量。 v0.1.5：拦截假 canonical（其他属性值/script/style/title/textarea 内）与假 `</head>`（注释/属性/脚本），HTML5 混合矩阵全部切点（1..1,046 B）一致，`isCanonicalElement` 属性解析器，`updatesDirSafe` 拒绝符号链接父目录，`.part` 精确 6 小时边界，`TextLimits`/`oneLine` 代理对安全，`Lang.format` 单遍复核，备份 `lastBackupLine` 六种语言，复制反馈 pause/resume/render 与隐藏标签复原，`cutUnits`/`diagOneLine` 保留 emoji，PWA 备份卡片一行，`/setup` 隐藏复原；Python：缓冲区首字节流水线请求在 5 秒期限关闭，`begin_request` 缓冲判定，线程启动失败只归还一次槽位（上限 2 实际请求 200），70k URL 414/头 431，非 UTF-8 路径 404/方法 501/头 200，U+2028/U+2029 日志平坦化，Win32 `BaseException` 与 `GlobalAlloc`/`GlobalLock` → `BackendError`，PWA 表情截断/隐藏复原/备份一行（quickjs）。 v0.1.6：修复属性值里 `<!--`/`<![CDATA[` 的误判、多词 `rel`、HTML5 数字字符引用（`U+FFFD`/windows-1252）、后备扫描器全部分块一致、`.part` 6 小时边界、服务器分帧/防护真实 HTTP 重查、PWA 备份变更提示（与现在相同/之后有变更，令牌无关，旧导出无提示）、`SafePrefs` 外原始 getter 0 件。 v0.1.7：openFile O_NOFOLLOW+fstat S_ISREG+dup、硬链接 .part 目标不变、单次 NOFOLLOW 的 apkFileIntact、韩文标题 1400 字、MAX_AT_MS 5 个时区 16 字符、C1 清理/转义、RestoreDelta（增加/相同/内容变化/时间戳）、6 种语言、360dp 词元、0.25 秒排空期限、非阻塞 503、32 种 C1 日志字符。
- **未在真机验证**：真实 Windows PC 上的鼠标/键盘/剪贴板注入、真实路由器/WOL 电脑上的 Wake-on-LAN 魔术包接收（仅魔术包字节与广播地址由 JVM 测试覆盖）、真实 iPhone Safari PWA 触摸手势/退避 ping/网络优先 SW、实体 OPD2515 上的配置文件切换·MAC 输入·焦点恢复·播放操作行，以及 v0.0.5 的 Android SAF 备份文件选择、PWA 备份文件下载/导入、360px 窄屏布局和实机色彩对比度。本构建环境没有 Windows、iPhone 或实体设备。 v0.0.6：与真实旧版（0.0.5）PC 服务器的兼容提示、真实 Windows 上并发输入串行化与非 UTF-8 控制台、真机 SAF 旋转状态保留、恢复结果卡片与对话框去重。 v0.0.7：真机上的配置编辑对话框、复制流程与状态说明的版本/RTT 显示，真实 Windows PC 上长文本输入时的鼠标响应与 cp1252 stderr，真实环境中时钟校正时的限流行为。 v0.0.8：真机上的复制连接诊断与摘要行显示、系统主题切换时已打开对话框配色刷新与旋转/重建后输入框保留、真实 Windows PC 上 12 线程并发输入与损坏待安装 APK 清理。 v0.0.9：真机 iPhone Safari 上的 PWA 复制连接诊断剪贴板与 360px 布局、真实 Windows PC 上并发音量变化与 `SendInput` 中途失败、实体 Android 设备上带 schema 的备份导出/导入。 v0.1.0：实体设备上 360dp 的 `应用信息` 卡片芯片排版与导出结果提示、真实 iPhone Safari 的 PWA 导出提示数量。 v0.1.1：真机上的整刻度滚动手感、拖动锁定中断线重连后松开 PC 左键、真实 Windows 上 OSError 时的修饰键释放，以及关闭连接的请求走私边界。 v0.1.2：重新签发令牌后的“请检查令牌”徽章与其他标签页令牌自动采用、旋转时重新锚定与后台返回手势重置、真实 IPv6 局域网上的 `/setup` QR/URL 配对。 v0.1.3：在真实 Windows PC 上体验重复 Content-Length / 空 Transfer-Encoding 走私防护与残留字节排空，以及真实 iPhone Safari 旋转/隐藏时丢弃待发送的滚动刻度。 v0.1.4：真实 Windows PC 上的 5 秒 slowloris 关闭与 503 感受、真实应用·PWA·`/setup` 的 `✓ 已复制` 显示与 1.8 秒后恢复、真实 iPhone Safari 长时间后台标签页恢复后的 ping/移动恢复。 v0.1.5：在布满诱饵链接的真实网页上选择 canonical；真机上旋转/后台返回时复制反馈复原与备份卡片时间显示；真实 iPhone Safari 切换标签页后复制按钮复原。 v0.1.6：真实网页上的后备链接选择（属性值含 `<!--` 的页面）以及真机上备份后更改 PC/芯片/设置时“与现在相同”→“之后有变更”的显示。 v0.1.8：TalkBack 读取 `setSelected`、VoiceOver 读取 PWA `aria-pressed`，以及真实网页中 `<link<link …>`、`</3 …>` 等非标准标记的处理。 v0.1.9：实体 360 dp 手机/平板上的对话框滚动与键盘避让、真实 Windows CMD/PowerShell 中 start-windows.bat 传参与 -Firewall 规则替换、真实 iPhone Safari 横屏刘海 Safe Area 与状态栏主题色。 v0.1.10：真机上令牌 보기/숨기기 切换与密码输入法/自动填充表现、真实 PC·Wi‑Fi 环境的一键恢复与 WOL 确认、真机上 .part 下载进度与中断后 다시 시도、iOS Safari 密码输入框行为。

## 致谢 · 许可证

- GPL-3.0-only。UI 设计系统经由 PadFont/PadCTS 改编自 [wolfdate25/ember](https://github.com/wolfdate25/ember)（GPL-3.0-only）——见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
