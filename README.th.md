<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

ใช้ Android หรือ iPhone เป็นแทร็กแพดและรีโมตสื่อสำหรับพีซี Windows ใน Wi-Fi เดียวกัน ส่งข้อความจากคลิปบอร์ดและลิงก์ได้ ใช้เฉพาะเครือข่ายที่เชื่อถือได้ และอย่าเปิดเผย URL หรือคิวอาร์โค้ดสำหรับจับคู่

<div align="left">

- เวอร์ชันล่าสุด: **v0.1.41** (`versionCode 51`) · แพ็กเกจ `dev.warage.padremote` · minSdk 28 · targetSdk 35
- ดาวน์โหลด: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.41.apk`, `PadRemote-0.1.41.apk.sha256`, `PadRemote-pc-server.zip`
- ลายนิ้วมือใบรับรองที่ใช้ลงนาม (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3 เท่านั้น)
- การเปลี่ยนแปลง v0.1.41: **ล้างและย้ายค่าตัวกรองครั้งเดียวตอนเริ่มต้น (`cleanUpdateFilterPrefs` · `migrateStoredFilter` — คีย์ที่ถูกต้องมีช่องว่างหน้า/หลังจะย้ายให้ ค่าที่เสียหรือไม่รู้จักจะลบออก) · แตะชิปประเภทความล้มเหลวของประวัติการตรวจ/ดาวน์โหลดที่เลือกไว้อีกครั้งจะยกเลิกกลับเป็นทั้งหมด · หน้าต่างยืนยัน [ย้อนกลับ] คงอยู่หลังสร้างหน้าจอใหม่ (`undoDialogKind` · `canUndo` · `dialogDismissHook`) · ใช้ข้อมูลเมตาของ APK ที่รอติดตั้งมากขึ้น — แจ้งล่วงหน้าเมื่อ minSdk สูงกว่า API ของเครื่อง หรือ versionCode เท่ากับเวอร์ชันที่ติดตั้ง (`pendingCompatNotice`) · รายละเอียดสำเร็จมีบรรทัด `ข้อมูล APK รอติดตั้ง · versionCode 51 · minSdk 28` · ตรวจลึก (นับการยุบ TalkBack ของประวัติการตรวจให้ตรงหน้าต่าง 10 รายการล่าสุด · แคช versionCode ที่ติดตั้ง)** · สิทธิ์ 4 รายการ · คีย์ลงนาม v3-only เดิม · พื้นหลังขาว/ดำล้วน · ผ่านการตรวจ `Location` 302 จาก GitHub จริง · รหัสจับคู่ 6 หลัก — [CHANGELOG.md](CHANGELOG.md)

</div>

## เริ่มต้นอย่างรวดเร็ว

### 1) Windows PC
<div align="left">

1. แตกไฟล์ `PadRemote-pc-server.zip` แล้วรัน `start-windows.bat` (หรือ `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`)
2. คอนโซลจะแสดง **Pairing URL** และ **QR** และเบราว์เซอร์ของ PC จะเปิดหน้าตั้งค่า (`/setup`)
3. เปิดหน้าต่างนี้ค้างไว้ระหว่างใช้งาน (ต้องมี Python 3.9+ ไม่ต้องติดตั้งแพ็กเกจเพิ่ม)

</div>

### 2) iPhone
เปิด QR/URL (`http://<PC IP>:8765/?token=...`) ใน Safari → **แชร์ → เพิ่มไปยังหน้าจอโฮม**

### 3) Android (OPD2515 ฯลฯ)
ติดตั้ง `PadRemote-0.1.41.apk` → **เชื่อมต่อ · ตั้งค่า → เชื่อมต่อ PC**: วาง URL จับคู่ทั้งบรรทัด หรือพิมพ์ IP · พอร์ต · โทเคน → **เชื่อมต่อ**

### 1. แทร็กแพด
<div align="left">

- พื้นที่สัมผัสขนาดใหญ่: นิ้วเดียวเลื่อน, แตะ=คลิกซ้าย, แตะสองครั้ง=ดับเบิลคลิก, สองนิ้วลาก=เลื่อนจอ, สองนิ้วแตะ=คลิกขวา

</div>

<div align="left">

- **ซูมด้วยการบีบนิ้ว**: กางหรือบีบสองนิ้วเพื่อส่ง **Ctrl+ล้อเมาส์** ซูมเข้า/ออกบน PC

</div>

### 2. มีเดีย · ส่งต่อ
<div align="left">

- **ควบคุมมีเดีย**: ก่อนหน้า / เล่น-หยุด / ถัดไป + **ปุ่มควบคุมการเล่น 4 ปุ่ม**: ถอย 5 วิ (`←`) · เล่น/หยุด (`Space`) · เดิน 5 วิ (`→`) · M ปิดเสียง (`M`) (YouTube·Netflix)
- **ระดับเสียง**: ปิดเสียง / − / + / แถบเลื่อน
- **คลิปบอร์ด · แชร์ลิงก์**: ส่งข้อความ/ลิงก์ไปยัง PC, เปิด URL บน PC, ดึงคลิปบอร์ดจาก PC, รายการที่ส่งล่าสุด

</div>

<div align="left">

- **พลังงาน PC**: ล็อกหน้าจอ / ปิดหน้าจอ / สลีป / รีสตาร์ท / ปิดเครื่อง — รีสตาร์ทและปิดเครื่องมีกล่องยืนยันทึบแสงเสมอ

</div>

### 3. เชื่อมต่อ · ตั้งค่า
<div align="left">

- **โปรไฟล์ PC ที่บันทึกไว้**: บันทึกได้สูงสุด 12 เครื่อง แตะชิปเพื่อสลับชื่อ·โฮสต์·พอร์ต·โทเคน·MAC ในแตะเดียว, `บันทึก PC ปัจจุบัน`·ลบ, ย้ายการตั้งค่า PC เดี่ยวของ v0.0.2 อัตโนมัติ

</div>

<div align="left">

- **Wake-on-LAN (ไม่บังคับ)**: ป้อน MAC (`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`) แล้วแตะ **ปลุก PC (WOL)** — แพ็กเก็ตวิเศษ UDP 102 ไบต์ผ่าน UDP 9 ใน Java ล้วน ไม่ต้องขอสิทธิ์ใหม่

</div>

<div align="left">

- **สำรอง · กู้คืน JSON (v0.0.5)**: ในการ์ดเชื่อมต่อ PC ปุ่ม `ส่งออกไฟล์สำรอง` / `นำเข้าไฟล์สำรอง` บันทึกและกู้คืนโปรไฟล์ PC ที่บันทึกไว้ (สูงสุด 12), ชิป URL ด่วน, ชิปคีย์ลัด และการตั้งค่าแทร็กแพด (ความไวเคอร์เซอร์/สกรอลล์, แตะคลิก, สกรอลล์ธรรมชาติ, สั่นสะเทือน) เป็นไฟล์ JSON เดียว `รวมโทเค็นในไฟล์สำรอง` ปิดเป็นค่าเริ่มต้น (ไม่เขียนโทเค็นจับคู่ลงไฟล์) และเมื่อนำเข้าโดยไม่มีโทเคน โทเคนเดิมของ PC เดียวกันจะถูกเก็บไว้ Android ใช้หน้าจอเลือกไฟล์ของระบบ (ไม่เพิ่มสิทธิ์พื้นที่เก็บข้อมูล) PWA ใช้ดาวน์โหลด/เลือกไฟล์ และทั้งสองใช้รูปแบบเดียวกันได้

</div>

## ความปลอดภัย

<div align="left">

- ทุก `/api/*` ต้องใช้ **โทเคนจับคู่** (สุ่มครั้งเดียวต่อการติดตั้ง เก็บที่ `%APPDATA%\PadRemote\config.json`) ส่งผ่านเฮดเดอร์ `X-PadRemote-Token` และตรวจด้วย**การเทียบแบบเวลาคงที่** หากไม่มีหรือไม่ถูกต้อง → 401
- ผูกกับ LAN เป็นค่าเริ่มต้น (`0.0.0.0:8765`) **ใช้เฉพาะ Wi‑Fi บ้านที่เชื่อถือได้** และอย่าเปิดสู่อินเทอร์เน็ตด้วยการ forward พอร์ตเราเตอร์
- หน้า `/setup` ที่แสดง QR และโทเคน**เปิดได้เฉพาะเครื่องนี้เท่านั้น** (loopback IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1` ตรวจด้วย `ipaddress` และที่อยู่ที่ผูก/อะแดปเตอร์ของเครื่องนี้เอง `AccessPlan.is_same_pc`)

</div>

<div align="left">

- "เปิด URL บน PC" **อนุญาตเฉพาะ `http://` และ `https://`** — `file://`, `cmd://`, `javascript:`, `data:` ฯลฯ ถูกปฏิเสธทั้งในแอปและเซิร์ฟเวอร์ แบ็กสแลช (`http://host\@evil`), อักขระรูปแบบ Unicode ที่มองไม่เห็น (zero-width/ไบดิ), อักขระควบคุม C1 และพอร์ตนอกช่วงก็ถูกปฏิเสธเช่นกัน
- รีสตาร์ทและปิดเครื่องถูกปฏิเสธด้วย 400 หากไม่มีค่าบูลีน JSON `"confirm": true` (`"true"`, `1` ใช้ไม่ได้) และแอป/PWA แสดงกล่องยืนยันทึบแสงก่อนเสมอ
- สิทธิ์ Android มีสี่อย่างพอดี: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES` ไม่มี root ฮุก หรือ foreground service

</div>

<details>
<summary>การสร้างและทดสอบ</summary>

## องค์ประกอบ

| ส่วน | ตำแหน่ง | คำอธิบาย |
|---|---|---|
| เซิร์ฟเวอร์ Windows PC | `pc-server/` | ใช้เฉพาะไลบรารีมาตรฐาน Python 3.9+ (ไม่มีแพ็กเกจภายนอก) ควบคุมเมาส์เลื่อน/คลิก/เลื่อนจอ คีย์บอร์ด ปุ่มเสียงและมีเดีย อ่าน/เขียนคลิปบอร์ด เปิด URL ล็อก/ปิดหน้าจอ/สลีป/รีสตาร์ท/ปิดเครื่อง ด้วย Win32 `ctypes` จริง แสดง QR และ IP แลนในคอนโซลและหน้าตั้งค่า เปิดได้คลิกเดียวด้วย `start-windows.bat` / `setup-windows.ps1` |
| เว็บแอป iPhone (PWA) | `pc-server/web/` | เสิร์ฟโดยเซิร์ฟเวอร์ PC โดยตรง มี `manifest.webmanifest`, เพิ่มไปยังหน้าจอโฮมบน iOS, 3 แท็บ (แทร็กแพด · มีเดีย/ส่งต่อ · เชื่อมต่อ/ตั้งค่า), โทนสว่าง/มืดกลาง ๆ ล้วน |
| แอปแท็บเล็ต Android | `src/` → `PadRemote-0.1.10.apk` | กรอบ Liquid Glass ของ PadFont/PadCTS v1.2.2+ (ด็อกลอย 3 แท็บ, ไอคอน 5 แบบ, อัปเดตในแอป) |

## PC server API (ต้องใช้เฮดเดอร์ `X-PadRemote-Token` ทุกคำขอ)

| เมธอด · เส้นทาง | บอดี้ | คำอธิบาย |
|---|---|---|
| `GET /api/status` | – | ชื่อ PC, เวอร์ชัน, แพลตฟอร์ม |
| `GET /api/ping` | – | v0.0.6: `serverVersion`·`apiVersion`·`capabilities`·`pong` (เซิร์ฟเวอร์เก่าตอบ 405) |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | เลื่อนเคอร์เซอร์แบบสัมพัทธ์ (px) |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | คลิก |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | กด/ปล่อยปุ่ม (ล็อกการลาก) |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | เลื่อนล้อเมาส์ |
| `POST /api/mouse/zoom` | `{"delta":2}` | ซูมด้วยการบีบนิ้ว — Ctrl+ล้อเมาส์ ขั้นละ 1 นอตช์ (จำกัด ±10) |
| `POST /api/key` | `{"action":"ctrl_c"}` หรือ `{"action":"type","text":"..."}` | ปุ่ม/ทางลัดในรายการอนุญาต, พิมพ์ข้อความ · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | ปุ่มมีเดีย |
| `POST /api/volume` | `{"value":40}` | ระดับเสียง (กดปุ่มทีละขั้น) |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | อ่าน/เขียนคลิปบอร์ด PC |
| `POST /api/openurl` | `{"url":"https://..."}` | เปิดในเบราว์เซอร์เริ่มต้นของ PC (http/https เท่านั้น) |
| `POST /api/power` | `{"action":"lock","confirm":false}` | ล็อก/ปิดหน้าจอ/สลีป (รีสตาร์ท/ปิดเครื่องต้อง confirm=true) |

## สร้างจากซอร์ส

<div align="left">

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0 ไม่ใช้ Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# ทดสอบ (JVM 8,677 รายการ + Python 404 ชุดทดสอบ)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# รันเซิร์ฟเวอร์ PC อย่างเดียว (สำหรับพัฒนา; บนเครื่องที่ไม่ใช่ Windows การควบคุมจะตอบ 501)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## เครดิต · สัญญาอนุญาต

<div align="left">

- GPL-3.0-only ระบบดีไซน์ UI ปรับใช้ผ่าน PadFont/PadCTS จาก [wolfdate25/ember](https://github.com/wolfdate25/ember) (GPL-3.0-only) — ดู [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

</div>

[README ฉบับก่อนหน้า](https://github.com/WaraGe/PadRemote/blob/c66e30f822858588bdbea8b01ad0d7fad61e75f7/README.th.md)

<details>
<summary>ลิงก์เพิ่มเติม</summary>

[CHANGELOG.md](CHANGELOG.md)

</details>

</div>
