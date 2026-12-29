<div align="center">

# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

같은 Wi-Fi에 연결된 Android 기기나 iPhone을 Windows PC의 트랙패드와 미디어 리모컨으로 사용합니다. 텍스트와 링크도 주고받을 수 있습니다.

<div align="left">

- 최신 버전: **v0.1.21** (`versionCode 31`) · 패키지 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 다운로드: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.21.apk`, `PadRemote-0.1.21.apk.sha256`, `PadRemote-pc-server.zip`
- 서명 지문 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3-only)
- v0.1.21 변경점: **업데이트 다운로드 경로·HTML 태그 검증 강화**(`isAllowedDownloadUrl` 저장소 경로 한정·`hasSafePath`·2,048자 상한·`..`/`%2e`/`\\`/공백 거부, `downloadBytes` 5홉 단계별 차단, 릴리스 페이지 본문의 다른 저장소·다른 호스트 링크 거부) · **업데이트 카드 긴 릴리스 노트 접기/펼치기(`notesCollapsible`/`notesFull`)·서명 키 지문 요약(`shortFingerprint`)·십진 용량 `999,999 B → 1.00 MB` 경계 승격·[릴리스 페이지 열기]** · **하단바 드래그 시작 이중 햅틱 제거(`wasDragging`)·무한대 좌표 방어** · **숫자 초안 `draftText` 공백 trim 후 길이 상한·`-0`/`-000` 거부 확인** · **위젯 대상 변경/만료 상태 무효화(`targetIdentity`·저장 시각)·미디어 위젯 중복 탭 방어·위젯 탭 `SINGLE_TOP`+전용 action** · **PC 서버 `--host "[::1]"` 대괄호 IPv6 바인드 수정** — [CHANGELOG.md](CHANGELOG.md)

</div>

[변경 이력](CHANGELOG.md) · [이전 README 전문](https://github.com/WaraGe/PadRemote/blob/435cab04e333520ad3fbe33a018543fab139c739/README.md)

> 신뢰하는 네트워크에서만 사용하세요. 페어링 URL과 QR 코드에는 PC를 제어할 수 있는 토큰이 포함됩니다.

## 빠른 시작

### 1) Windows PC
<div align="left">

1. `PadRemote-pc-server.zip`을 풀고 `start-windows.bat` 실행 (또는 `powershell -ExecutionPolicy Bypass -File setup-windows.ps1`).
2. 콘솔에 **Pairing URL**과 **QR 코드**가 나오고, PC 브라우저에 설정 페이지(`/setup`)가 열립니다.
3. 창을 켜 둔 채로 사용합니다. (Python 3.9+ 필요, 추가 패키지 설치 없음)

</div>

### 2) iPhone
Safari로 QR/URL(`http://<PC IP>:8765/?token=...`)을 열고 **공유 → 홈 화면에 추가**.

### 3) Android (OPD2515 등)
`PadRemote-0.1.21.apk` 설치 → **연결 · 설정 → PC 연결**에 페어링 URL을 통째로 붙여넣거나 IP·포트·토큰을 입력 → **연결**.

## 주요 기능

| 탭 | 사용 방법 |
| --- | --- |
| 트랙패드 | 한 손가락으로 이동하고 탭하면 좌클릭합니다. 두 손가락으로 탭하면 우클릭, 드래그하면 스크롤, 벌리거나 오므리면 확대·축소합니다. |
| 미디어 · 전송 | 재생과 볼륨을 조절하고 클립보드, 링크, 키보드 단축키를 전송합니다. 화면 잠금과 전원 제어도 지원합니다. |
| 연결 · 설정 | PC를 최대 12대까지 저장하고 연결 지연과 최근 상태를 확인합니다. 감도와 제스처를 조절하거나 Wake-on-LAN을 설정합니다. |

PC 프로필과 단축키, 트랙패드 설정은 JSON으로 백업해 Android와 웹 앱 사이에서 옮길 수 있습니다. **페어링 토큰은 기본적으로 백업에서 제외됩니다.**

## 보안

<div align="left">

- 모든 `/api/*`는 **페어링 토큰**(설치당 1회 랜덤 생성, `%APPDATA%\PadRemote\config.json`)을 `X-PadRemote-Token` 헤더로 요구하고 **상수 시간 비교**로 검증합니다. 없거나 틀리면 401.
- 기본 바인딩은 LAN(`0.0.0.0:8765`). **신뢰하는 집 Wi‑Fi에서만 사용**하고 공유기 포트 포워딩으로 인터넷에 열지 마세요.
- QR·토큰을 보여 주는 `/setup` 페이지는 **이 PC에서만** 열립니다(루프백 IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1` — `ipaddress` 판정, 그리고 이 PC 자신의 바인딩·어댑터 주소 `AccessPlan.is_same_pc`).
- **CSRF·Origin·DNS 리바인딩 가드**: `/api/*`는 다른 오리진의 `Origin`(403 `forbidden_origin`), `Sec-Fetch-Site: cross-site`, LAN이 아닌 공용 도메인 `Host`(403 `forbidden_host`)를 거부하고 `Access-Control-Allow-Origin`을 절대 보내지 않으며 `OPTIONS`는 405입니다.
- **인증 브루트포스 방어 (v0.0.4)**: 같은 기기에서 토큰을 60초에 10번 틀리면 30초(반복 시 최대 5분) 동안 429 `too_many_attempts` + `Retry-After`로 차단하고, 성공하면 기록을 지워요. 청크 본문(`Transfer-Encoding`)은 400으로 거부하고 연결을 닫으며, 유휴 keep-alive 연결은 30초에 정리해요.

</div>

<div align="left">

- PC에서 URL 열기는 **`http://`·`https://`만 허용** — `file://`, `cmd://`, `javascript:`, `data:` 등은 앱과 서버 양쪽에서 거부합니다. 백슬래시(`http://host\@evil`), 제로폭·양방향 같은 유니코드 포맷 문자, C1 제어문자, 포트 범위 밖도 거부합니다.
- 재시작·종료는 API에서도 JSON 불리언 `"confirm": true`(`"true"`, `1` 불가)가 없으면 400으로 거부하고, 앱/PWA는 항상 불투명 확인 창을 먼저 띄웁니다.
- Android 권한은 정확히 4개: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. 루팅·훅·포그라운드 서비스 없음.

</div>

<details>
<summary>구성, 서버 API 및 빌드 방법</summary>

## 구성

| 구성요소 | 위치 | 설명 |
|---|---|---|
| Windows PC 서버 | `pc-server/` | Python 3.9+ 표준 라이브러리만 사용(서드파티 패키지 0). Win32 `ctypes`로 실제 마우스 이동/클릭/스크롤, 키보드, 볼륨·미디어 키, 클립보드 읽기/쓰기, URL 열기, 화면 잠금/끄기/절전/재시작/종료. 콘솔과 설정 페이지에 QR 코드·LAN IP 표시. `start-windows.bat` / `setup-windows.ps1` 원클릭 실행. |
| iPhone 웹 앱 (PWA) | `pc-server/web/` | PC 서버가 그대로 서빙. `manifest.webmanifest`, 홈 화면 추가(iOS), 트랙패드·미디어·전송·설정 3탭, 순수 뉴트럴 라이트/다크. |
| Android 태블릿 앱 | `src/` → `PadRemote-0.1.21.apk` | PadFont·PadCTS v1.2.2+ 리퀴드 글래스 프레임(3탭 플로팅 도크, 앱 아이콘 5종, 앱 내 업데이트). |

## PC 서버 API (모두 `X-PadRemote-Token` 헤더 필요)

| 메서드 · 경로 | 본문 | 설명 |
|---|---|---|
| `GET /api/status` | – | PC 이름·버전·플랫폼 |
| `GET /api/ping` | – | v0.0.6: `serverVersion`·`apiVersion`·`capabilities`·`pong` (구버전 서버는 405) |
| `POST /api/mouse/move` | `{"dx":12.5,"dy":-3}` | 상대 커서 이동(px) |
| `POST /api/mouse/click` | `{"button":"left\|right","count":1}` | 클릭 |
| `POST /api/mouse/button` | `{"button":"left","state":"down\|up"}` | 버튼 누름/뗌(드래그 잠금) |
| `POST /api/mouse/scroll` | `{"dx":0,"dy":120}` | 휠 스크롤 |
| `POST /api/mouse/zoom` | `{"delta":2}` | 핀치 확대·축소 — Ctrl+휠 한 칸당 1(±10 제한) |
| `POST /api/key` | `{"action":"ctrl_c"}` 또는 `{"action":"type","text":"..."}` | 허용 목록 키·단축키, 텍스트 입력 · v0.0.4: `combo:ctrl+shift+t` / `release_modifiers` |
| `POST /api/media` | `{"action":"play_pause"}` | 미디어 키 |
| `POST /api/volume` | `{"value":40}` | 볼륨(키 단계) |
| `POST /api/clipboard` | `{"op":"set","text":"..."}` / `{"op":"get"}` | PC 클립보드 읽기/쓰기 |
| `POST /api/openurl` | `{"url":"https://..."}` | PC 기본 브라우저로 열기(http/https만) |
| `POST /api/power` | `{"action":"lock","confirm":false}` | 잠금/화면 끄기/절전(재시작·종료는 confirm=true 필수) |

## 소스에서 빌드

<div align="left">

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, Gradle 없음)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 테스트 (JVM 6,215체크 + Python 274테스트)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC 서버 단독 실행 (개발용, 비 Windows에서는 입력 제어가 501로 응답)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

</div>

</details>

## 테스트 범위

JVM과 Python 자동 테스트로 제어 명령과 서버 응답을 확인했습니다. 실제 Windows 입력과 클립보드 제어, Wake-on-LAN, iOS Safari와 Android 기기에서의 동작은 추가 확인이 필요합니다.

## 크레딧 · 라이선스

<div align="left">

- GPL-3.0-only. UI 디자인 시스템은 PadFont/PadCTS를 거쳐 [wolfdate25/ember](https://github.com/wolfdate25/ember)(GPL-3.0-only)에서 적응했습니다 — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

</div>

</div>
