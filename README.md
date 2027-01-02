<div align="center">

# PadRemote

한국어 | [English](docs/README.en.md) | [简体中文](docs/README.zh-CN.md) | [繁體中文](docs/README.zh-TW.md) | [日本語](docs/README.ja.md) | [ไทย](docs/README.th.md)

같은 Wi-Fi에 있는 Android 기기나 iPhone을 Windows PC의 **트랙패드·미디어 리모컨**으로 쓰고, 텍스트·링크·클립보드를 주고받는 앱입니다.

**[⬇ PadRemote-1.0.0.apk 내려받기](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk)** · [PC 서버 ZIP](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-pc-server.zip) · [SHA-256](https://github.com/WaraGe/PadRemote/releases/download/v1.0.0/PadRemote-1.0.0.apk.sha256) · [릴리스 페이지](https://github.com/WaraGe/PadRemote/releases/latest)

</div>

## 주요 기능

| 탭 | 할 수 있는 일 |
|---|---|
| 트랙패드 | 한 손가락으로 커서 이동·탭하면 좌클릭, 두 손가락 탭은 우클릭, 드래그는 스크롤, 벌리거나 오므리면 확대·축소 |
| 미디어 · 전송 | 재생/일시정지·볼륨, PC 클립보드 읽기/쓰기, 링크 열기, 키보드 단축키·텍스트 입력, 화면 잠금·전원 제어 |
| 연결 · 설정 | PC를 최대 12대까지 저장, 연결 지연·최근 상태 확인, 감도·제스처 조정, Wake-on-LAN |

- iPhone은 Safari로 QR/URL을 열어 **공유 → 홈 화면에 추가**하면 같은 웹 앱(PWA)으로 씁니다.
- 홈 화면 위젯(미디어 · 연결 상태)과 설정 JSON 백업(페어링 토큰은 백업에서 제외)을 지원합니다.

## 지원 환경

| 항목 | 내용 |
|---|---|
| PC | Windows · Python 3.9+ (추가 패키지 설치 없음) |
| Android | 8.0 (API 28) 이상 · targetSdk 35 · v1.0.0 (versionCode 54) · `dev.warage.padremote` |
| iPhone | iOS Safari (홈 화면에 추가한 웹 앱) |
| 네트워크 | PC와 같은 Wi-Fi · PC 서버 기본 포트 TCP 8765 |

## 설치 및 사용법

1. **Windows PC** — 위의 `PadRemote-pc-server.zip`을 풀고 `start-windows.bat`을 실행합니다(또는 PowerShell에서 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`). 콘솔에 **Pairing URL**과 **QR 코드**가 나오고, PC 브라우저에 설정 페이지(`http://127.0.0.1:8765/setup`)가 열립니다. Windows 방화벽 창이 뜨면 **개인 네트워크**에서 허용하고, 콘솔 창은 켜 둔 채로 사용합니다.
2. **Android** — `PadRemote-1.0.0.apk`를 설치 → **연결 · 설정 → PC 연결**에 페어링 URL을 통째로 붙여넣거나 IP·포트·토큰을 입력 → **연결**.
3. **iPhone** — Safari로 QR/URL(`http://<PC IP>:8765/?token=...`)을 열고 **공유 → 홈 화면에 추가**.

## 변경 이력

이전 버전은 [GitHub Releases](https://github.com/WaraGe/PadRemote/releases)에서 받을 수 있으며, 버전별 변경 이력도 이 페이지에 있습니다.

<details>
<summary><b>권한 · 보안 · 주의사항</b></summary>

- **신뢰하는 집 Wi-Fi에서만** 사용하세요. 페어링 URL과 QR 코드에는 PC를 제어할 수 있는 토큰이 들어 있으니 남에게 보내거나 공유기 포트 포워딩으로 인터넷에 열지 마세요.
- QR과 토큰을 보여 주는 `/setup` 페이지는 그 PC에서만 열립니다.
- PC에서 여는 URL은 `http://`·`https://`만 허용합니다. 재시작·종료는 확인 창을 거쳐 실행합니다.
- Android 권한은 정확히 4개: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. 루팅·훅·포그라운드 서비스 없음.
- 연결이 안 되면 같은 Wi-Fi인지, 방화벽에서 Python과 TCP 8765(개인 네트워크)를 허용했는지 확인하세요.

</details>

<details>
<summary><b>백업 · 위젯 · 자주 묻는 질문</b></summary>

- PC 프로필·단축키·트랙패드 설정은 JSON으로 백업해 Android와 웹 앱 사이에서 옮길 수 있습니다. 페어링 토큰은 기본적으로 백업에서 제외됩니다.
- 홈 화면 위젯: **PadRemote 미디어**(이전 · 재생/일시정지 · 다음), **PadRemote 연결 상태**(고른 PC 한 대의 응답 시간).
- PC 서버가 구버전이라는 안내가 나오면 [릴리스 페이지](https://github.com/WaraGe/PadRemote/releases/latest)에서 새 `PadRemote-pc-server.zip`을 받아 서버를 바꿉니다.
- PC 서버는 Windows PC용입니다. 비 Windows에서는 입력 제어가 501로 응답합니다.

</details>

<details>
<summary><b>개발 · 빌드</b></summary>

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, Gradle 없음)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # -> padremote-unsigned.apk
sh tests/run-tests.sh                              # JVM + Python 테스트

# PC 서버 단독 실행 (개발용)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

- PC 서버: `pc-server/` (Python 3.9+ 표준 라이브러리만 사용) · iPhone 웹 앱(PWA): `pc-server/web/`
- 릴리스 노트: `docs/releases/` · 상세 이력: `CHANGELOG.md`

</details>

## 라이선스

GPL-3.0-only · [LICENSE](LICENSE) · [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
