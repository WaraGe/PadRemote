# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**Wi‑Fi 하나로 PC를 트랙패드·리모컨·클립보드/링크 전송으로 다루는 세트** — Windows PC 동반 서버(Python 표준 라이브러리만), PC가 직접 서빙하는 iPhone 웹 앱(PWA), 그리고 PadFont·PadCTS와 같은 리퀴드 글래스 프레임의 Android 태블릿 앱.

- 최신 버전: **v0.0.2** (`versionCode 2`) · 패키지 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 다운로드: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.0.2.apk`, `PadRemote-0.0.2.apk.sha256`, `PadRemote-pc-server.zip`
- 서명 지문 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3-only)
- v0.0.2 변경점: 핀치 확대·축소(Ctrl+휠), 빠른 PC 단축키(F11 · Ctrl+W · Ctrl+Shift+T · Alt+F4 · 바탕 화면), RTT 배지·자동 재연결, Win32 64비트 구조체·클립보드 메모리 누수 수정 — [CHANGELOG.md](CHANGELOG.md)
- 라이선스: GPL-3.0-only

## 구성

| 구성요소 | 위치 | 설명 |
|---|---|---|
| Windows PC 서버 | `pc-server/` | Python 3.9+ 표준 라이브러리만 사용(서드파티 패키지 0). Win32 `ctypes`로 실제 마우스 이동/클릭/스크롤, 키보드, 볼륨·미디어 키, 클립보드 읽기/쓰기, URL 열기, 화면 잠금/끄기/절전/재시작/종료. 콘솔과 설정 페이지에 QR 코드·LAN IP 표시. `start-windows.bat` / `setup-windows.ps1` 원클릭 실행. |
| iPhone 웹 앱 (PWA) | `pc-server/web/` | PC 서버가 그대로 서빙. `manifest.webmanifest`, 홈 화면 추가(iOS), 트랙패드·미디어·전송·설정 3탭, 순수 뉴트럴 라이트/다크. |
| Android 태블릿 앱 | `src/` → `PadRemote-0.0.2.apk` | PadFont·PadCTS v1.2.2+ 리퀴드 글래스 프레임(3탭 플로팅 도크, 앱 아이콘 5종, 앱 내 업데이트). |

## 기능 (3개 탭, 섹션 분리)

### 1. 트랙패드
- 큰 터치 캔버스: 한 손가락 이동, 한 번 탭=좌클릭, 두 번 탭=더블클릭, 두 손가락 드래그=스크롤, 두 손가락 탭=우클릭
- 전용 버튼 바: **좌클릭 / 스크롤(모드) / 우클릭**
- **드래그 잠금**(왼쪽 버튼을 누른 채 유지), 연결 상태 배지, 접었다 펴는 **감도 조절**
- **핀치 확대·축소**: 두 손가락을 벌리거나 오므리면 PC에서 **Ctrl+휠**(확대/축소)로 보내요
- **연결 지연(RTT) 배지 · 자동 재연결**: 연결 배지에 왕복 지연(ms)을 표시하고, Wi‑Fi가 끊기면 몇 초마다 스스로 다시 연결해요

### 2. 미디어 · 전송
- **미디어 제어**: 이전 / 재생·일시정지 / 다음
- **볼륨**: 음소거 / − / + / 슬라이더
- **클립보드 · 링크 전송**: PC로 텍스트·링크 보내기, PC에서 바로 열기(URL), PC 클립보드 가져오기, 최근 보낸 항목
- **키보드 · 단축키**: 텍스트 입력 전송, Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 방향키 / **바탕 화면 · F11 전체화면 · Ctrl+W 탭 닫기 · Ctrl+Shift+T 탭 복구 · Alt+F4 창 닫기**
- **PC 전원**: 화면 잠금 / 화면 끄기 / 절전 / 재시작 / 종료 — 재시작·종료는 항상 불투명 확인 창을 거침

### 3. 연결 · 설정
- **PC 연결**: IP·포트·토큰(페어링 URL 통째로 붙여넣기 가능), 연결 / 해제 / 연결 테스트, PC 서버 실행 명령 복사
- **트랙패드 동작**: 커서·스크롤 감도(20~300%), 탭 클릭, 자연 스크롤, 햅틱 피드백
- **화면 · 테마**: 자동 / 라이트 / 다크
- **리퀴드 글래스**: 하단 바(`dock_glass_pct`)·카드(`card_glass_pct`) 0~100% 슬라이더 2개 분리, 100% 완전 투명, **모든 확인 창은 항상 불투명(`DIALOG_PERCENT=0`)**
- **언어**: 한국어·English·简体中文·日本語·Русский·ไทย + 기기 언어 자동
- **앱 아이콘 5종**: 클래식 리모트(기본) / 모노 다크 / 미니멀 화이트 / 커서 포인트 / 미디어 컨트롤 — 홈 화면 아이콘과 앱 안 로고가 함께 바뀜
- **앱 업데이트**: GitHub `WaraGe/PadRemote` 확인, 실행 시 팝업 ON/OFF, SHA-256 검증, 403→302 폴백

## 빠른 시작

### 1) Windows PC
1. `PadRemote-pc-server.zip`을 풀고 `start-windows.bat` 실행 (또는 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
2. 콘솔에 **Pairing URL**과 **QR 코드**가 나오고, PC 브라우저에 설정 페이지(`/setup`)가 열립니다.
3. 창을 켜 둔 채로 사용합니다. (Python 3.9+ 필요, 추가 패키지 설치 없음)

### 2) iPhone
Safari로 QR/URL(`http://<PC IP>:8765/?token=...`)을 열고 **공유 → 홈 화면에 추가**.

### 3) Android (OPD2515 등)
`PadRemote-0.0.2.apk` 설치 → **연결 · 설정 → PC 연결**에 페어링 URL을 통째로 붙여넣거나 IP·포트·토큰을 입력 → **연결**.

## 보안

- 모든 `/api/*`는 **페어링 토큰**(설치당 1회 랜덤 생성, `%APPDATA%\PadRemote\config.json`)을 `X-PadRemote-Token` 헤더로 요구하고 **상수 시간 비교**로 검증합니다. 없거나 틀리면 401.
- 기본 바인딩은 LAN(`0.0.0.0:8765`). **신뢰하는 집 Wi‑Fi에서만 사용**하고 공유기 포트 포워딩으로 인터넷에 열지 마세요.
- QR·토큰을 보여 주는 `/setup` 페이지는 **PC 자신(루프백)에서만** 열립니다.
- PC에서 URL 열기는 **`http://`·`https://`만 허용** — `file://`, `cmd://`, `javascript:`, `data:` 등은 앱과 서버 양쪽에서 거부합니다.
- 재시작·종료는 API에서도 `"confirm": true`가 없으면 400으로 거부하고, 앱/PWA는 항상 불투명 확인 창을 먼저 띄웁니다.
- Android 권한은 정확히 4개: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. 루팅·훅·포그라운드 서비스 없음.

## PC 서버 API (모두 `X-PadRemote-Token` 헤더 필요)

| 메서드 · 경로 | 본문 | 설명 |
|---|---|---|
| `GET /api/status` | – | PC 이름·버전·플랫폼 |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | 상대 커서 이동(px) |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | 클릭 |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | 버튼 누름/뗌(드래그 잠금) |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | 휠 스크롤 |
| `POST /api/mouse/zoom` | `{"delta":2}` | 핀치 확대·축소 — Ctrl+휠 한 칸당 1(±10 제한) |
| `POST /api/key` | `{"action":"ctrl_c"}` 또는 `{"action":"type","text":"..."}` | 허용 목록 키·단축키, 텍스트 입력 |
| `POST /api/media` | `{"action":"play_pause"}` | 미디어 키 |
| `POST /api/volume` | `{"value":40}` | 볼륨(키 단계) |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | PC 클립보드 읽기/쓰기 |
| `POST /api/openurl` | `{"url":"https://..."}` | PC 기본 브라우저로 열기(http/https만) |
| `POST /api/power` | `{"action":"lock","confirm":false}` | 잠금/화면 끄기/절전(재시작·종료는 confirm=true 필수) |

## 소스에서 빌드

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, Gradle 없음)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 테스트 (JVM 783체크 + Python 42테스트)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC 서버 단독 실행 (개발용, 비 Windows에서는 입력 제어가 501로 응답)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 검증 상태 (정직한 기록)

- **자동 테스트 통과**: JVM 783체크(프로토콜 직렬화·URL 화이트리스트·감도/제스처 수식·뉴트럴 배경/불투명 다이얼로그 불변식·아이콘 5종 일관성·`AppUpdater` 403→302 폴백·SHA-256·6개 언어 키) · Python 42테스트(401/200·상수 시간 토큰·URL 스킴·클립보드 모의·명령 디스패치·PWA 정적 자산·매니페스트·순수 뉴트럴 CSS·QR 인코더, v0.0.2 핀치 줌 수식·빠른 단축키 허용 목록·Win32 `INPUT` 40바이트 레이아웃과 가짜 DLL 대상 마샬링·PWA 클립보드 폴백/세이프 에어리어·서버 요청 큐).
- **실기기 미검증**: 실제 Windows PC에서의 마우스/키보드/클립보드 주입, 실제 iPhone Safari PWA 터치 제스처, 물리 OPD2515에서의 앱 실행. 이 빌드 환경에는 Windows·iPhone·실기기가 없습니다. (v0.0.2에서 64비트 Win32 `INPUT` 구조체·키 조합·유니코드·클립보드 소유권·절전 인자를 Linux의 기록용 가짜 Win32 DLL로 자동 검증했지만, 실제 Windows 호출은 여전히 실행하지 않았습니다.)

## 크레딧 · 라이선스

- GPL-3.0-only. UI 디자인 시스템은 PadFont/PadCTS를 거쳐 [wolfdate25/ember](https://github.com/wolfdate25/ember)(GPL-3.0-only)에서 적응했습니다 — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
