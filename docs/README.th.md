<div align="center">

# PadRemote

[한국어](../README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | ไทย

ใช้อุปกรณ์ Android หรือ iPhone ใน Wi-Fi เดียวกันเป็น**แทร็กแพดและรีโมตสื่อ**สำหรับพีซี Windows และรับส่งข้อความ ลิงก์ และคลิปบอร์ดระหว่างกัน

**[⬇ ดาวน์โหลด PadRemote-1.0.0.apk](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC เซิร์ฟเวอร์ ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [หน้า Releases](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## ฟีเจอร์หลัก

| แท็บ | ทำอะไรได้ |
|---|---|
| แทร็กแพด | เลื่อนเคอร์เซอร์ด้วยนิ้วเดียว แตะเพื่อคลิกซ้าย แตะสองนิ้วเพื่อคลิกขวา ลากเพื่อเลื่อนหน้าจอ บีบหรือถ่างเพื่อซูม |
| สื่อ · ส่ง | เล่น/หยุด·เสียง อ่านและเขียนคลิปบอร์ดของ PC เปิดลิงก์ ปุ่มลัดคีย์บอร์ด·พิมพ์ข้อความ ล็อกหน้าจอ·ควบคุมพลังงาน |
| เชื่อมต่อ · ตั้งค่า | บันทึก PC ได้ถึง 12 เครื่อง ดูความหน่วง·สถานะล่าสุด ปรับความไว·ท่าทาง Wake-on-LAN |

- บน iPhone เปิด QR/URL ใน Safari แล้วเลือก **แชร์ → เพิ่มไปยังหน้าจอโฮม** จะใช้เป็นเว็บแอป(PWA)เดียวกัน
- มีวิดเจ็ตหน้าจอโฮม (สื่อ · สถานะการเชื่อมต่อ) และสำรองการตั้งค่าเป็น JSON (ไม่รวมโทเคนจับคู่เป็นค่าเริ่มต้น)

## ความต้องการของระบบ

| รายการ | รายละเอียด |
|---|---|
| PC | Windows · Python 3.9+ (ไม่ต้องติดตั้งแพ็กเกจเพิ่ม) |
| Android | 8.0 (API 28) ขึ้นไป · targetSdk 35 · v1.0.0 (versionCode 54) · `dev.warage.padremote` |
| iPhone | iOS Safari (เว็บแอปที่เพิ่มไปยังหน้าจอโฮม) |
| เครือข่าย | Wi-Fi เดียวกับ PC · พอร์ตเริ่มต้นของเซิร์ฟเวอร์ TCP 8765 |

## การติดตั้งและใช้งาน

1. **Windows PC** — แตกไฟล์ `PadRemote-pc-server.zip` แล้วรัน `start-windows.bat` (หรือใน PowerShell รัน `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`) คอนโซลจะแสดง **Pairing URL** และ **คิวอาร์โค้ด** พร้อมเปิดหน้าตั้งค่า (`http://127.0.0.1:8765/setup`) ในเบราว์เซอร์ของ PC หาก Windows Firewall ถาม ให้อนุญาตใน**เครือข่ายส่วนตัว** และเปิดหน้าต่างคอนโซลไว้
2. **Android** — ติดตั้ง `PadRemote-1.0.0.apk` → **เชื่อมต่อ · ตั้งค่า → เชื่อมต่อ PC** วาง URL จับคู่ทั้งหมด หรือกรอก IP·พอร์ต·โทเคน → **เชื่อมต่อ**
3. **iPhone** — เปิด QR/URL (`http://<PC IP>:8765/?token=...`) ใน Safari → **แชร์ → เพิ่มไปยังหน้าจอโฮม**

## ประวัติการเปลี่ยนแปลง

เวอร์ชันก่อนหน้าดาวน์โหลดได้ที่ [GitHub Releases](https://github.com/WaraGe/PadRemote/releases) และประวัติการเปลี่ยนแปลงแต่ละเวอร์ชันก็อยู่ในหน้านั้น

<details>
<summary><b>สิทธิ์ · ความปลอดภัย · ข้อควรระวัง</b></summary>

- ใช้เฉพาะใน **Wi-Fi ที่บ้านที่เชื่อถือได้** เท่านั้น URL จับคู่และคิวอาร์โค้ดมีโทเคนที่ควบคุม PC ได้ อย่าส่งให้ผู้อื่นหรือเปิดพอร์ตผ่านเราเตอร์สู่อินเทอร์เน็ต
- หน้า `/setup` ที่แสดงคิวอาร์และโทเคนเปิดได้เฉพาะบน PC เครื่องนั้น
- URL ที่เปิดบน PC อนุญาตเฉพาะ `http://`·`https://` การรีสตาร์ต·ปิดเครื่องจะผ่านหน้าต่างยืนยันก่อน
- สิทธิ์ Android มี 4 รายการพอดี: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES` ไม่มี root ฮุก หรือบริการเบื้องหน้า
- ถ้าต่อไม่ติด ให้ตรวจว่าใช้ Wi-Fi เดียวกันหรือไม่ และไฟร์วอลล์อนุญาต Python กับ TCP 8765 ในเครือข่ายส่วนตัวหรือไม่

</details>

<details>
<summary><b>สำรองข้อมูล · วิดเจ็ต · คำถามที่พบบ่อย</b></summary>

- โปรไฟล์ PC ปุ่มลัด และการตั้งค่าแทร็กแพดสำรองเป็น JSON เพื่อย้ายระหว่างแอป Android กับเว็บแอปได้ โทเคนจับคู่ไม่ถูกรวมในการสำรองเป็นค่าเริ่มต้น
- วิดเจ็ตหน้าจอโฮม: **PadRemote สื่อ** (ก่อนหน้า · เล่น/หยุด · ถัดไป), **PadRemote สถานะการเชื่อมต่อ** (เวลาตอบสนองของ PC หนึ่งเครื่องที่เลือก)
- ถ้ามีข้อความว่าเซิร์ฟเวอร์ PC เป็นเวอร์ชันเก่า ให้ดาวน์โหลด `PadRemote-pc-server.zip` ใหม่จาก [หน้า Releases](https://github.com/WaraGe/PadRemote/releases/latest) แล้วเปลี่ยนเซิร์ฟเวอร์
- เซิร์ฟเวอร์ PC ใช้สำหรับพีซี Windows บนระบบอื่นการควบคุมอินพุตจะตอบ 501

</details>

<details>
<summary><b>พัฒนา · บิลด์</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0 ไม่ใช้ Gradle)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # ทดสอบ JVM + Python

# รันเซิร์ฟเวอร์ PC อย่างเดียว (สำหรับพัฒนา)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- เซิร์ฟเวอร์ PC: `pc-server/` (ใช้เฉพาะไลบรารีมาตรฐาน Python 3.9+) · เว็บแอป iPhone (PWA): `pc-server/web/`
- บันทึกรีลีส: `docs/releases/` · ประวัติเต็ม: `CHANGELOG.md`

</details>

## สัญญาอนุญาต

GPL-3.0-only · [LICENSE](../LICENSE) · [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md)
