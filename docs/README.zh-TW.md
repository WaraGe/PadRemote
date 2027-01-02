<div align="center">

# PadRemote

[한국어](../README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | 繁體中文 | [日本語](README.ja.md) | [ไทย](README.th.md)

把同一 Wi-Fi 下的 Android 裝置或 iPhone 當作 Windows PC 的**觸控板與媒體遙控器**，並在兩者之間互傳文字、連結與剪貼簿。

**[⬇ 下載 PadRemote-1.0.0.apk](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC 伺服器 ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [發布頁面](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## 主要功能

| 分頁 | 可以做什麼 |
|---|---|
| 觸控板 | 單指移動游標、點按為左鍵、雙指點按為右鍵、拖曳捲動、張開或捏合縮放 |
| 媒體 · 傳送 | 播放/暫停·音量、讀寫 PC 剪貼簿、開啟連結、鍵盤快捷鍵·文字輸入、鎖定螢幕·電源控制 |
| 連線 · 設定 | 最多儲存 12 台 PC、查看連線延遲與最近狀態、調整靈敏度與手勢、Wake-on-LAN |

- iPhone 用 Safari 開啟 QR/URL 後選擇 **分享 → 加入主畫面**，即可作為同一個網頁應用程式（PWA）使用。
- 支援主畫面小工具（媒體 · 連線狀態）與設定 JSON 備份（預設不含配對權杖）。

## 支援環境

| 項目 | 內容 |
|---|---|
| PC | Windows · Python 3.9+（無需安裝額外套件） |
| Android | 8.0（API 28）以上 · targetSdk 35 · v1.0.0（versionCode 54） · `dev.warage.padremote` |
| iPhone | iOS Safari（加入主畫面的網頁應用程式） |
| 網路 | 與 PC 相同的 Wi-Fi · PC 伺服器預設連接埠 TCP 8765 |

## 安裝與使用

1. **Windows PC** — 解壓縮 `PadRemote-pc-server.zip` 並執行 `start-windows.bat`（或在 PowerShell 中執行 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`）。主控台會顯示 **Pairing URL** 與 **QR 碼**，PC 瀏覽器會開啟設定頁面（`http://127.0.0.1:8765/setup`）。出現 Windows 防火牆提示時在**私人網路**中允許，並保持主控台視窗開啟。
2. **Android** — 安裝 `PadRemote-1.0.0.apk` → **連線 · 設定 → PC 連線**：貼上完整配對 URL，或輸入 IP·連接埠·權杖 → **連線**。
3. **iPhone** — 用 Safari 開啟 QR/URL（`http://<PC IP>:8765/?token=...`）→ **分享 → 加入主畫面**。

## 變更記錄

舊版本可在 [GitHub Releases](https://github.com/WaraGe/PadRemote/releases) 下載，各版本的變更記錄也列在該頁面。

<details>
<summary><b>權限 · 安全 · 注意事項</b></summary>

- 請僅在**可信的家用 Wi-Fi**中使用。配對 URL 與 QR 碼含有可控制 PC 的權杖，請勿傳給他人，也不要用路由器連接埠轉送開放至網際網路。
- 顯示 QR 與權杖的 `/setup` 頁面只能在那台 PC 上開啟。
- PC 上開啟的 URL 只允許 `http://`·`https://`。重新啟動·關機都會先經過確認視窗。
- Android 權限共 4 個：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`REQUEST_INSTALL_PACKAGES`。無 root、掛鉤、前景服務。
- 連不上時，請確認是否在同一 Wi-Fi，以及防火牆是否在私人網路中允許 Python 與 TCP 8765。

</details>

<details>
<summary><b>備份 · 小工具 · 常見問題</b></summary>

- PC 設定檔、快捷鍵、觸控板設定可備份為 JSON，在 Android 與網頁應用程式之間搬移。配對權杖預設不包含在備份中。
- 主畫面小工具：**PadRemote 媒體**（上一個 · 播放/暫停 · 下一個）、**PadRemote 連線狀態**（所選一台 PC 的回應時間）。
- 若提示 PC 伺服器為舊版本，請到 [發布頁面](https://github.com/WaraGe/PadRemote/releases/latest) 下載新的 `PadRemote-pc-server.zip` 替換伺服器。
- PC 伺服器供 Windows PC 使用。非 Windows 系統上輸入控制會回應 501。

</details>

<details>
<summary><b>開發 · 建置</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0，免 Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # JVM + Python 測試

# 單獨執行 PC 伺服器（開發用）
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- PC 伺服器：`pc-server/`（僅用 Python 3.9+ 標準函式庫） · iPhone 網頁應用程式（PWA）：`pc-server/web/`
- 發佈說明：`docs/releases/` · 詳細記錄：`CHANGELOG.md`

</details>

## 授權條款

GPL-3.0-only · [LICENSE](../LICENSE) · [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
