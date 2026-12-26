# PadRemote

[한국어](README.md) | [English](README.en.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [ไทย](README.th.md)

**Wi‑Fi 하나로 PC를 트랙패드·리모컨·클립보드/링크 전송으로 다루는 세트** — Windows PC 동반 서버(Python 표준 라이브러리만), PC가 직접 서빙하는 iPhone 웹 앱(PWA), 그리고 PadFont·PadCTS와 같은 리퀴드 글래스 프레임의 Android 태블릿 앱.

- 최신 버전: **v0.1.8** (`versionCode 18`) · 패키지 `dev.warage.padremote` · minSdk 28 · targetSdk 35
- 다운로드: [Releases](https://github.com/WaraGe/PadRemote/releases/latest) — `PadRemote-0.1.8.apk`, `PadRemote-0.1.8.apk.sha256`, `PadRemote-pc-server.zip`
- 서명 지문 (SHA-256): `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2` (CN=PadRemote Release, RSA 2048, v3-only)
- v0.1.8 변경점: 앱 업데이터가 HTML5처럼 `<` 뒤 ASCII 영문자만 태그로 열어(`<3 <link …>`의 `<3`은 글자) `</3 …>`는 첫 `>`까지 주석으로 건너뛰고 `</>`는 무시해요. 태그 이름은 공백·`/`·`>`까지 전체를 비교해 `<link<link …>`·`<link2 <link …>`·`</link <link …>` 속의 가짜 `<link>`가 canonical을 가로채지 못하며, `rel` 토큰은 ASCII 대소문자만 접어(`ı`·`İ`·Kelvin `K` 차단) 세로 탭(U+000B)을 HTML5 공백으로 치지 않아요. PC 서버의 `Host`/`Origin`은 SP·HTAB만 다듬고 `Host` 포트는 1~5자리 ASCII 숫자(1~65535)만 받으며 허용 호스트는 ASCII만·점 하나까지만 허용하고, `AuthThrottle`은 NaN/무한대 시계에도 잠금이 유지돼요. 저장된 PC·테마·탭·수정 키 버튼과 PWA 테마 선택에 선택 상태 접근성(`setSelected`·`aria-pressed`)을 보강했어요 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.7 변경점: 업데이트 APK 제공자가 경로를 다시 열지 않고 `O_NOFOLLOW`로 한 번 열어 `fstat` `S_ISREG`를 확인한 뒤에만 넘기며(`ParcelFileDescriptor.dup`), `storeVerifiedApk`는 하드 링크된 `.part`도 먼저 지우고 다시 확인해요. `apkFileIntact`는 `NOFOLLOW_LINKS` `FileChannel` 한 번 열기로 읽고, 백업 시각은 `MAX_AT_MS`(UTC+14에서도 9999년·16자) 이하만 받으며 C1 제어문자(U+0080–U+009F)를 정리·이스케이프해요. PC 서버의 잔여 바이트 드레인은 0.25초 한 기한을 쓰고 64개 초과 연결은 논블로킹 503으로 거절해요. 백업을 불러오면 `복원 전 이 기기`와 달라진 점 요약이 결과 카드에 붙어요 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.6 변경점: 앱 업데이터의 폴백 링크 스캐너가 태그 안 따옴표 속성 값에 적힌 `<!--`·`<![CDATA[`·`<!DOCTYPE`·`<?`를 마크업으로 오인하지 않아(예: `<div title="<!--">`) 뒤따르는 진짜 `/releases/tag/` 링크를 잃지 않고, 다중 토큰 `rel`(`canonical alternate`·`alternate canonical` 등)과 HTML5 숫자 문자 참조(잘못된 코드포인트는 `U+FFFD`, C1은 windows-1252)를 HTML5처럼 처리해요. 백업 카드의 `마지막 JSON 백업` 한 줄에는 마지막 내보내기 내용(PC·칩·설정)과 지금을 비교한 `지금과 같음` / `이후 변경됨` 힌트가 붙어요 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.5 변경점: 앱 업데이터가 HTML5처럼 태그·속성을 읽어 다른 속성 값이나 `<script>`·`<style>`·`<title>`·`<textarea>` 문자열 안의 가짜 `rel='canonical'`과, 주석·속성 값·스크립트 문자열 안의 가짜 `</head>`에 속지 않고 진짜 canonical 링크를 찾아요(어떤 청크 경계에서 읽어도 동일). 파이프라인으로 버퍼에 이미 들어온 요청도 요청 시작부터 5초 기한을 지키고, 동시 연결 상한 계산이 스레드 시작 실패 때 다른 연결의 슬롯을 두 번 놓지 않아요. 연결 진단·라벨·칩·히스토리 자르기가 이모지(서로게이트 쌍)를 반으로 자르지 않고, Android·PWA의 `✓ 복사됨` 버튼은 백그라운드·회전·탭 숨김에서 즉시 원래대로 돌아오며, 백업 카드에 `마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 2대` 한 줄이 표시돼요 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.4 변경점: PC 서버 slowloris 방어(요청 첫 바이트부터 5초 전체 요청 기한)와 동시 연결 상한 64·초과 시 503 `server_busy` 비차단 거절, `config.json` 심볼릭 링크 방어·배타적 임시 파일 원자적 쓰기, Win32 클릭/클립보드/절전 예외 안전 복구, 업데이터의 링크된 `updates` 디렉터리 거부·6시간 초과 고아 `.part` 정리·0바이트 스트림 방어·SHA-256 줄 엄격 검사, 복사 버튼의 `✓ 복사됨` 피드백(Android·PWA·PC `/setup`) — [CHANGELOG.md](CHANGELOG.md)
- v0.1.3 변경점: PC 서버 요청 밀수 경계 보강(중복 Content-Length·값이 빈 Transfer-Encoding 헤더·중복 Host/Origin 차단과 연결 종료 시 잔여 바이트 드레인), 손상된 `config.json` 복구(BOM 허용·과대/바이너리 파일·URL에 안전하지 않은 토큰 재발급), 0바이트 스트림 무한루프 차단과 업데이터 심볼릭 링크 keepName 보호, 진단 블록의 유니코드 줄 바꿈(U+2028/U+2029) 정리와 단일 패스 `Lang.format`, "마지막 성공" 줄에 PC 서버 버전·핑 지연 표시 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.2 변경점: HTML5 빈 주석(`<!-->`·`<!--->`)·`--!>`·CDATA 건너뛰기 보강과 SharedPreferences 타입 안전 읽기(`SafePrefs`), PC 서버 토큰 파일 재발급 견고성(비객체 JSON·숫자 토큰 재발급, 프로세스별 임시 파일→원자적 교체)과 IPv6 페어링 URL 대괄호, 상태 배지의 '토큰 확인 필요' 표시·다른 탭에서 갱신된 토큰 자동 반영·화면 회전 중 커서 점프 방지 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.1 변경점: 스크롤 정수 노치 캐리(느린 스크롤이 PC 반올림으로 사라지던 문제 수정, Android·PWA), 드래그 잠금 해제가 끊김 중 실패해도 재연결 때 PC 왼쪽 버튼을 자동으로 놓음, 원격 열기 URL의 4중 이상 인코딩 우회 차단(서버·PWA 8회 디코드 후 fail-closed), 서버가 본문을 읽지 않는 응답에서 연결 종료(요청 밀수 차단)·`Host` 포트 ASCII 숫자만, Win32 수정 키 해제 예외 안전(OSError 등), 업데이터 `.part` 정리 범위·심볼릭 링크 보호 — [CHANGELOG.md](CHANGELOG.md)
- v0.1.0 변경점: 연결 · 설정 맨 아래 `앱 정보` 카드(버전 v0.1.0 · 요청 권한 4개 칩 · PC 서버 최소 호환 v0.0.6 이상 · 저장 PC N/12대 배지), 백업 내보내기 결과 토스트/안내에 실제 저장된 PC 프로필·칩 수 표시, 최종 회귀 감사(`readHtmlTag` HTML 주석·DOCTYPE·PI 건너뛰기·인용 속성 안 `>` 보호·비선형 스캔 선형화·예산 중단 조각 태그 차단, `\u` 4자리 ASCII hex, `RemoteBackup`·PWA `app.js` 가드, PC 서버 경계 재확인) — [CHANGELOG.md](CHANGELOG.md)
- 라이선스: GPL-3.0-only

## 구성

| 구성요소 | 위치 | 설명 |
|---|---|---|
| Windows PC 서버 | `pc-server/` | Python 3.9+ 표준 라이브러리만 사용(서드파티 패키지 0). Win32 `ctypes`로 실제 마우스 이동/클릭/스크롤, 키보드, 볼륨·미디어 키, 클립보드 읽기/쓰기, URL 열기, 화면 잠금/끄기/절전/재시작/종료. 콘솔과 설정 페이지에 QR 코드·LAN IP 표시. `start-windows.bat` / `setup-windows.ps1` 원클릭 실행. |
| iPhone 웹 앱 (PWA) | `pc-server/web/` | PC 서버가 그대로 서빙. `manifest.webmanifest`, 홈 화면 추가(iOS), 트랙패드·미디어·전송·설정 3탭, 순수 뉴트럴 라이트/다크. |
| Android 태블릿 앱 | `src/` → `PadRemote-0.1.8.apk` | PadFont·PadCTS v1.2.2+ 리퀴드 글래스 프레임(3탭 플로팅 도크, 앱 아이콘 5종, 앱 내 업데이트). |

## 기능 (3개 탭, 섹션 분리)

### 1. 트랙패드
- 큰 터치 캔버스: 한 손가락 이동, 한 번 탭=좌클릭, 두 번 탭=더블클릭, 두 손가락 드래그=스크롤, 두 손가락 탭=우클릭
- 전용 버튼 바: **좌클릭 / 스크롤(모드) / 우클릭**
- **드래그 잠금**(왼쪽 버튼을 누른 채 유지), 연결 상태 배지, 접었다 펴는 **감도 조절**
- **핀치 확대·축소**: 두 손가락을 벌리거나 오므리면 PC에서 **Ctrl+휠**(확대/축소)로 보내요
- **연결 지연(RTT) 배지 · 자동 재연결**: 연결 배지에 왕복 지연(ms)을 표시하고, Wi‑Fi가 끊기면 몇 초마다 스스로 다시 연결해요

### 2. 미디어 · 전송
- **미디어 제어**: 이전 / 재생·일시정지 / 다음 + **재생 조작 4키**: 5초 뒤로(`←`) · 재생·정지(`Space`) · 5초 앞으로(`→`) · M 음소거(`M`) (YouTube·넷플릭스)
- **볼륨**: 음소거 / − / + / 슬라이더
- **클립보드 · 링크 전송**: PC로 텍스트·링크 보내기, PC에서 바로 열기(URL), PC 클립보드 가져오기, 최근 보낸 항목
- **빠른 URL 칩 (v0.0.4)**: 자주 여는 http(s) 주소를 최대 8개 칩으로 저장해 한 번에 PC 브라우저에서 열어요 (기존 URL 화이트리스트·서버 검증 그대로)
- **키보드 · 단축키**: 텍스트 입력 전송, Enter / Esc / Backspace / Tab / Win / Alt+Tab / Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z / 방향키 / **바탕 화면 · F11 전체화면 · Ctrl+W 탭 닫기 · Ctrl+Shift+T 탭 복구 · Alt+F4 창 닫기**
- **수정 키 잠금 · 단축키 칩 (v0.0.4)**: Ctrl·Shift·Alt·Win을 켜고 다음 키(A–Z·0–9·방향키·Tab…)를 누르면 한 번의 조합 요청(Ctrl+A, Shift+Tab…)으로 보내요. 키 한 번으로 자동 해제되고 `잠금 해제`는 PC의 고착 키를 정리해요. 키를 길게 누르면 내 단축키 칩으로 고정
- **PC 전원**: 화면 잠금 / 화면 끄기 / 절전 / 재시작 / 종료 — 재시작·종료는 항상 불투명 확인 창을 거침

### 3. 연결 · 설정
- **저장된 PC 프로필**: 집 PC·매장 PC 등을 최대 12개 저장하고 칩을 탭해 1번에 전환(라벨·호스트·포트·토큰·MAC), `현재 PC 저장`·삭제, v0.0.2 단일 PC 설정 자동 마이그레이션
- **PC 연결**: IP·포트·토큰(페어링 URL 통째로 붙여넣기 가능), 연결 / 해제 / 연결 테스트, PC 서버 실행 명령 복사
- **프로필별 마지막 상태 (v0.0.4)**: 저장된 PC마다 마지막 성공·실패 시각("3분 전 연결됨")을 보여 주고, 현재 PC는 "마지막 성공: …"으로 표시해요
- **Wake-on-LAN (선택)**: MAC 주소(`AA:BB:CC:DD:EE:FF` / `AA-BB-CC-DD-EE-FF`) 입력 후 **PC 깨우기 (WOL)** — 순수 Java UDP 매직 패킷(102바이트, UDP 9), 새 권한 없음
- **Wake-on-LAN 안내 개선 (v0.0.4)**: 타깃마다 매직 패킷을 3번 보내고, 결과에 따라 원인별 안내(같은 Wi‑Fi 아님 / 소켓 실패 / 패킷은 보냄 — BIOS WOL·유선 랜·빠른 시작 확인)를 보여 줘요
- **JSON 백업 · 복원 (v0.0.5)**: PC 연결 카드에서 `백업 내보내기` / `백업 불러오기` — 저장된 PC 프로필(최대 12)·빠른 URL 칩·단축키 칩·트랙패드 설정(커서/스크롤 감도·탭 클릭·자연 스크롤·햅틱)을 JSON 파일 하나로 저장·복원해요. `백업에 토큰 포함`은 기본 꺼짐(페어링 토큰을 파일에 쓰지 않음)이고, 토큰 없이 불러오면 같은 PC의 기존 토큰은 유지됩니다. Android는 시스템 파일 선택 화면(저장소 권한 추가 없음), PWA는 파일 다운로드/선택으로 동작하며 서로 호환돼요.
- **복원 결과 요약 · PC 서버 호환 안내 (v0.0.6)**: 백업을 불러오면 PC 프로필·URL 칩·단축키 칩의 추가/갱신/건너뜀 수와 건너뜀 사유(잘못된 항목·중복·상한 초과)를 카드에 보여 줘요. PC 연결 시 `GET /api/ping`의 버전·기능 플래그를 확인해 PC 서버가 v0.0.6 미만이면 업데이트 안내를 표시해요.
- **프로필 편집 · 복제 · 서버 버전/RTT 표시 (v0.0.7)**: 활성 프로필의 `편집`으로 이름·IP·포트를 한 창에서 고치고(같은 주소·포트 중복은 거부), `복제`로 새 이름의 사본을 만들어 다른 PC 주소로 저장할 수 있어요. 프로필 상태 캡션에는 `GET /api/ping`으로 확인한 PC 서버 버전과 왕복 지연(ms)을 함께 표시해요(예: "• 집 PC — 방금 전 연결됨 · v0.0.7 · 12ms").
- **연결 진단 복사 · 저장된 PC 요약 (v0.0.8)**: PC 연결 카드의 `연결 진단 복사`를 누르면 앱 버전, PC 주소:포트, 연결 상태, PC 서버 버전과 호환 여부(최소 v0.0.6), 상태/핑 RTT(ms), 마지막 성공·마지막 실패 시각을 한 번에 복사해요 — **페어링 토큰은 생성기 파라미터에조차 없어 절대 포함되지 않아요**. 저장된 PC 칩 위에는 "저장됨 3개 · 최근 연결: 집 PC (방금 전)" 같은 한 줄 요약을 표시해요.
- **PWA 연결 진단 복사 · 백업 메타 (v0.0.9)**: PWA(PC 서버 `web/`)의 연결 · 설정 → PC 연결 카드에도 `연결 진단 복사` 버튼을 추가해 Android와 같은 8줄 진단 블록(앱 버전 v0.0.9 (PWA), PC 라벨/주소:포트, 연결 상태, PC 서버 버전과 호환 여부, 상태 RTT, 마지막 성공/마지막 시도)을 복사합니다. 생성기는 일반 값만 받고 토큰은 인자에조차 없으며, 라벨·오류 태그의 제어문자/개행은 한 줄로 정리해 줄을 위조할 수 없습니다. Android `RemoteBackup`과 PWA 백업 JSON에는 `schema: "PadRemote.backup.v1"`와 `exportedAt`(ms) 메타가 들어가고, `schema`가 없는 기존 v1 백업도 100% 호환되며 다른 `schema` 값은 거부합니다.
- **앱 정보 카드 · 백업 내보내기 결과 (v0.1.0)**: 연결 · 설정 맨 아래 `앱 정보` 카드에 앱 버전(v0.1.0), 요청 권한 4개(`INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`)를 줄바꿈 칩으로, PC 서버 최소 호환(v0.0.6 이상), 저장된 PC 수 배지(`저장 PC N/12대`)를 한눈에 정리했어요. 백업 JSON을 내보내면 토스트와 결과 안내에 실제 저장된 PC 프로필·칩 수(예: "PC 프로필 2개 · 칩 3개를 저장했어요.")가 함께 표시돼요. PWA 내보내기 토스트도 같은 수를 보여 줍니다.
- **스크롤 캐리 · 끊김 안전 (v0.1.1)**: 휠 델타를 정수 노치로 보내고 나머지를 다음 이동으로 넘겨, 낮은 스크롤 감도에서 천천히 밀어도 스크롤이 사라지지 않아요(Android `TrackpadMath.carryWheel`, PWA `takeWheel`). 드래그 잠금 중 연결이 끊겨 왼쪽 버튼 해제가 실패하면 다시 연결되는 순간 PC의 왼쪽 버튼을 자동으로 놓아요.
- **토큰 확인 필요 표시 · 회전 안전 (v0.1.2)**: PC 서버 토큰이 바뀌어 401이 오면 상태 배지가 '끊김' 대신 **토큰 확인 필요**로 원인을 알려 주고, 다른 탭/새 페어링 링크가 저장한 새 토큰을 탭으로 돌아올 때 자동 반영해요. 화면을 회전하거나 앱을 백그라운드로 보냈다 돌아와도 커서가 크게 튀지 않아요(PWA).
- **복사 ✓ 피드백 (v0.1.4)**: 연결 · 설정의 `PC 서버 실행 명령 복사`·`연결 진단 복사` 버튼(Android·PWA)과 PC `/setup` 페이지의 `페어링 URL 복사`·`토큰 복사` 버튼은 복사가 성공하면 1.8초 동안 `✓ 복사됨`으로 바뀌고, 실패하면 성공한 척하지 않고 실패만 알려 줘요.
- **백업 스탬프 한 줄 (v0.1.5)**: PC 연결 카드의 백업 영역에 `마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 2대` 한 줄을 표시해요. 내보내기가 실제로 성공하면 시각을 기억하고(Android는 `SafePrefs`의 `long`, PWA는 `localStorage`), 아직 백업한 적 없으면 `아직 없음`으로 보여 줘요.
- **백업 변경 감지 힌트 (v0.1.6)**: PC 연결 카드의 `마지막 JSON 백업` 줄이 마지막 내보내기 내용(PC 프로필·URL/단축키 칩·트랙패드 설정, 토큰 제외)의 지문과 지금을 비교해 같은 내용이면 `· 지금과 같음`, PC·칩·설정이 바뀌었으면 `· 이후 변경됨`을 덧붙여요(Android·PWA).
- **선택 상태 접근성 (v0.1.8)**: 저장된 PC 프로필·테마·언어 선택 칸과 하단 탭, 켜진 수정 키 잠금 버튼에 `setSelected`를 함께 실어 TalkBack이 `(선택됨)`을 상태로도 읽어요. PWA의 다크·라이트·자동 테마 버튼은 `aria-pressed`를 노출하고, URL·단축키 칩 줄은 이름 붙은 그룹(`role="group"`)이에요.
- **복원 차이 요약 (v0.1.7)**: 백업을 불러오면 결과 카드 아래에 `복원 전 이 기기: PC 1대 · URL 칩 2개 · 단축키 칩 0개` / `달라진 점: PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)` / `이번에 복원한 백업: 2026-12-26 15:40 · PC 2대 · …`을 붙여요(Android·PWA). 개수가 같으면 내용 지문으로 비교하고, 백업 시각은 UTC+14에서도 9999년 16자예요.
- **마지막 성공 줄 서버 버전·지연 표시 (v0.1.3)**: 연결 · 설정의 "마지막 성공" 줄과 저장된 PC 상태 캡션에 지금 연결된 PC 서버의 버전과 핑 왕복 지연(ms)을 함께 보여 줘요(예: "마지막 성공: 방금 전 · v0.1.3 · 4ms", PWA는 "마지막 성공: 방금 전 (14:50) · v0.1.3").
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
`PadRemote-0.1.8.apk` 설치 → **연결 · 설정 → PC 연결**에 페어링 URL을 통째로 붙여넣거나 IP·포트·토큰을 입력 → **연결**.

## 보안

- 모든 `/api/*`는 **페어링 토큰**(설치당 1회 랜덤 생성, `%APPDATA%\PadRemote\config.json`)을 `X-PadRemote-Token` 헤더로 요구하고 **상수 시간 비교**로 검증합니다. 없거나 틀리면 401.
- 기본 바인딩은 LAN(`0.0.0.0:8765`). **신뢰하는 집 Wi‑Fi에서만 사용**하고 공유기 포트 포워딩으로 인터넷에 열지 마세요.
- QR·토큰을 보여 주는 `/setup` 페이지는 **PC 자신(루프백)에서만** 열립니다(IPv4 `127.0.0.0/8`, IPv6 `::1`, IPv4-mapped `::ffff:127.0.0.1` — `ipaddress` 판정).
- **CSRF·Origin·DNS 리바인딩 가드**: `/api/*`는 다른 오리진의 `Origin`(403 `forbidden_origin`), `Sec-Fetch-Site: cross-site`, LAN이 아닌 공용 도메인 `Host`(403 `forbidden_host`)를 거부하고 `Access-Control-Allow-Origin`을 절대 보내지 않으며 `OPTIONS`는 405입니다.
- **인증 브루트포스 방어 (v0.0.4)**: 같은 기기에서 토큰을 60초에 10번 틀리면 30초(반복 시 최대 5분) 동안 429 `too_many_attempts` + `Retry-After`로 차단하고, 성공하면 기록을 지워요. 청크 본문(`Transfer-Encoding`)은 400으로 거부하고 연결을 닫으며, 유휴 keep-alive 연결은 30초에 정리해요.
- **보안 재감사 (v0.0.5)**: 클라이언트 주소를 IPv6 정규화(`::ffff:127.0.0.1`·`::ffff:7f00:1`·`0:0:0:0:0:0:0:1` → 같은 키)해 주소 계열을 바꿔 시도 한도를 우회하지 못하게 했고, 스로틀 표는 중복 없는 클라이언트 수 기준으로 상한을 지키며 만원일 때도 잠금 배증 단계가 유지돼요. 중복·비숫자 `Content-Length`(부호·밑줄·비ASCII 숫자 포함)는 400으로 거부하고, `/api/openurl`은 `%0a`·`%250a` 같은 인코딩/이중 인코딩 제어문자·백슬래시·퍼센트 호스트·전각 포트를 거부하며, `/api/clipboard`의 비문자열 텍스트는 400 `bad_text`입니다. Win32 `release_modifiers`는 한 키 해제가 실패해도 네 수정 키를 모두 시도(재시도)하고, `SendInput` 실패에는 Win32 오류 코드를 포함해요.
- **호환성·프레이밍 감사 (v0.0.6)**: `GET /api/ping`(토큰 필요)이 `serverVersion`·`apiVersion`·`capabilities`를 돌려주고 `/api/status`에도 같은 필드를 추가했어요. `HEAD` 요청은 헤더만 보내고 본문을 보내지 않으며, 31자리 이상(4,300자리 초과 포함) `Content-Length`는 413 `payload_too_large`로 즉시 거부해요. `Content-Type`에 charset이 없는 UTF-8 본문과 UTF-8 BOM도 받아들이고, Win32 입력 시퀀스(콤보·`release_modifiers`·클릭·타이핑·볼륨)는 스레드 간 직렬화되며, `AuthThrottle`은 동시 요청에서도 시도 한도를 지키고 만료된 실패 기록을 먼저 정리해 활성 잠금을 축출하지 않아요. 비UTF-8 콘솔에서도 배너가 깨지지 않아요.
- **마감 감사 (v0.0.7)**: `AuthThrottle`은 시계가 뒤로 가도(NTP 보정 등) 경과 시간을 고수위 기준으로 이어 계산해 오래된 실패가 영구히 남거나 잠금이 길어지지 않고 장시간 뒤 만료돼요. `--port`·`PADREMOTE_PORT`는 ASCII 숫자만 받아 `８０`·`8_765`·`+80`이 다른 포트로 열리지 않고, 오류 메시지는 cp1252/ASCII stderr에서도 깨지지 않아요. Win32 `_input_lock`은 재진입 가능한 유일한 잠금이고, 긴 타이핑·볼륨은 SendInput 배치/탭 단위로 잠금을 잡아요. Android JSON 파서는 중첩 64단계 제한(그 이상은 무시), `readHtmlTag`는 1~N바이트 임의 컷·겹치는 접두에서도 전체 본문과 같은 태그를 선형 시간으로 찾고, 최대 크기 백업(43,463바이트)도 256KiB 상한 안에서 왕복 무결성을 JVM 테스트로 고정했어요.
- **마감 회귀 감사 (v0.0.8)**: 200 릴리스 HTML은 이제 `<link rel="canonical">` → `og:url` → `twitter:url` 우선으로 태그를 읽어 본문의 다른 릴리스 링크에 속지 않으며, 1바이트 컷·대소문자·홑따옴표·엔티티(`&amp;`)도 같은 결과예요. `.sha256`은 sha256sum/BSD/`sha256:` 줄 형식만 엄격히 받고 URL·JSON·단어 속 64자리 hex는 거부해요. 손상되거나 구버전인 대기 APK는 `apkFileIntact`/`pendingState`가 감지해 지우고 `cleanupStaleApks`가 오래된 APK·`.part`·고아 `.idsig`를 정리해요. 백업은 64중첩·10만 중첩을 안전하게 거부하고, 짝 없는 서로게이트는 `\uXXXX`로 내보내 UTF-8 왕복이 바이트까지 같으며, 256 KiB 상한은 문자 수가 아닌 UTF-8 바이트로 검사해요. 시스템 다크/라이트가 바뀌면 열려 있는 다이얼로그의 배경·글자·입력칸·버튼 팔레트가 바로 갱신되고, 테마 전환·재생성 뒤에도 입력 중인 연결 필드는 유지돼요. `onDestroy`는 진행 중인 업데이트 콜백을 놓아 활동 누수를 막아요.
- **최종 감사 (v0.0.9)**: Android·PWA 백업은 문서의 최상위 멤버만 읽어 `{"meta":{"app":"OtherApp","profiles":[…]}}` 같은 중첩 문서를 백업으로 오독하지 않고(중첩된 profiles/칩/설정은 가져오지 않음), 깊이 64를 넘는 중첩(65·10만 중첩 포함)을 안전하게 거부합니다(PWA는 `JSON.parse` 전에 문자열/이스케이프를 건너뛰는 원문 스캔으로 검사). 짝 없는 서로게이트는 Android `\uXXXX` 이스케이프·PWA `JSON.stringify` 이스케이프로 UTF-8 왕복이 바이트까지 같습니다. `AppUpdater` JSON 파서는 `\u` 이스케이프에서 정확히 4자리 hex만 받아 `\u+123`을 거부하고, `cleanupStaleApks`는 `.part`/`.idsig`를 `PadRemote-` 접두 파일로 한정해 다른 앱 파일을 지우지 않습니다. Win32 `volume`은 호출 단위 잠금(`_volume_lock`, 락 순서 `_volume_lock`→`_input_lock`)으로 동시 반대 목표(90↔10)의 탭 교차를 막고 `SendInput` 중간 실패 시 실제 보낸 탭만 `_volume`에 반영합니다. `ConnectionDiagnostics`는 리플렉션·정적·6개 언어 동적 테스트로 토큰 파라미터·인증 헤더·토큰 문자열이 없음을 재확인했고, `GET /api/ping`·HEAD 무본문·`AuthThrottle` 고수위 시계·`parse_port_arg`·cp1252 콘솔·`_input_lock`·`readHtmlTag` canonical/`parseSha256File`/prerelease·draft 거부·JSON 64 제한을 회귀 테스트로 다시 고정했습니다.
- **심층 감사 (v0.1.1)**: 원격 열기 URL의 퍼센트 디코딩을 8회까지 풀고 상한에서도 계속 변하면 안전하지 않다고 판정해 4중 인코딩 개행(`%252525250a`) 우회를 막았어요(서버·PWA 동일). PC 서버는 본문을 읽지 않는 응답(POST 비 `/api` 404, 본문 있는 OPTIONS/GET/HEAD)에서 연결을 닫아 요청 밀수를 막고, `Host` 포트는 ASCII 숫자만 받으며, Win32 수정 키 해제는 `BackendError`가 아닌 예외(OSError 등)에도 모든 키를 놓습니다. 업데이터 `storeVerifiedApk`의 `.part` 정리도 `PadRemote-` 접두만 지우고, 심볼릭 링크는 대기 APK로 쓰지 않으며 링크 자체만 지웁니다. 열린 다이얼로그의 테마 재색칠(`restyleActiveDialog`)과 6개 언어 README를 재확인했습니다.
- **최종 감사 (v0.1.2)**: 앱 업데이터 HTML 스캐너가 HTML5의 빈 주석 `<!-->`·`<!--->`와 `--!>` 종료를 즉시 인식하고, CDATA 섹션은 `]]>`까지, DOCTYPE만 따옴표 밖 `>`까지, 그 밖의 `<!…`·`<?…`는 첫 `>`까지 건너뛰어 주석/선언 안의 가짜 `/releases/tag/` 링크나 따옴표 하나로 canonical을 잃지 않아요(1바이트 컷에서도 동일, 선형 시간). `SharedPreferences`의 `getInt/getString/getBoolean/getLong`은 잘못된 타입 값에서 `ClassCastException`을 던지므로 업데이터 상태·접기 섹션·연결 설정 읽기를 `getAll()` 기반 `SafePrefs`로 바꿔 기본값으로 안전하게 돌아가요. PC 서버는 토큰 파일이 비객체 JSON(`[]`·문자열·숫자)이거나 숫자 토큰이면 앱을 멈추지 않고 새 토큰을 재발급하고, 프로세스별 임시 파일→원자적 교체로 동시 시작 충돌을 막아요. `/setup`·콘솔 배너의 IPv6 LAN 주소는 `[fe80::1]`처럼 대괄호로 표시되고, IPv6 `Host`/`Origin` 가드와 CORS 헤더 부재를 HTTP 테스트로 다시 고정했어요.
- **심층 감사 (v0.1.8)**: 앱 업데이터가 HTML5 토크나이저처럼 태그를 열어 — `<` 뒤 ASCII 영문자가 아니면(`<3 <link …>`) 글자로 두고, `</` 뒤 영문자가 아닌 `</3 …>`는 첫 `>`까지 주석, `</>`는 아무것도 아닌 것으로 건너뛰며 — 태그 이름은 공백·`/`·`>`까지 전체를 비교해 `<link<link …>`·`<link2 <link …>`·`</link <link …>`·`<script<x>` 속 가짜 링크와 원시 텍스트 오인을 막았어요. `rel` 토큰은 ASCII 화이트스페이스로만 나누고 `asciiEqualsIgnoreCase`로 접어(U+0131 `ı`·U+0130 `İ`·U+212A Kelvin `K` 차단, 끝의 세로 탭·C0 제어문자 제거 없음) 세로 탭(U+000B)을 HTML5 공백에서 뺐고, 모든 청크 컷(1바이트부터)에서 한 번에 읽은 결과와 같아요. PC 서버는 `Host`/`Origin`/`Sec-Fetch-Site`에서 SP·HTAB만 OWS로 다듬고(U+00A0·U+0085·U+000B 거부), `Host` 포트는 1~5자리 ASCII 숫자 1~65535만 받으며(전각 숫자·`0`·20자리 거부), 허용 호스트 이름은 ASCII만 쓰고 점 하나까지만 허용해 `localhost..`·전각 문자·Kelvin을 거부해요. `parse_port_arg`는 유니코드 공백을 거부하고, `AuthThrottle`은 NaN/±inf 시계를 마지막 정상 시각으로 대체해 잠금 우회와 `until - now` NaN을 막았어요(동시 64스레드에서 시도 한도 5 유지 확인). `RestoreDelta`·`MAX_AT_MS`(253402250399999, UTC+14 `9999-12-31 23:59`)·`backupSignature`(토큰 제외)·C1 정리·`quote` 이스케이프·회전 보존과 드레인 0.25초·비차단 503을 재확인했어요.
- **심층 감사 (v0.1.7)**: 업데이트 APK를 내어 주는 `UpdateProvider.openFile`이 `O_NOFOLLOW`로 한 번 열고 `fstat` `S_ISREG`로 일반 파일을 확인한 뒤 `ParcelFileDescriptor.dup`만 넘겨(경로를 다시 여는 TOCTOU 제거) 하고, `storeVerifiedApk`는 하드 링크된 `.part`도 먼저 지우고 새 파일로 만든 뒤 다시 확인해요. `apkFileIntact`는 `NOFOLLOW_LINKS` `FileChannel` 한 번 열기로 같은 채널에서 읽고, 한글 제목 1400자(4,200바이트)·4200자 페이지도 전 컷에서 읽혀요. 백업 `exportedAt`은 `MAX_AT_MS`(253402250399999 — UTC+14 9999-12-31 23:59) 이하만 받고 16자리 시각은 무시하며, C1 제어문자(U+0080–U+009F)는 라벨에서 공백으로 정리하고 JSON에서는 `\uXXXX`로 써요. PC 서버 드레인은 0.25초 한 기한을 공유하고 64개 초과 연결은 논블로킹 503으로 거절하며, C1 로그 경로 치환·`config.json` 심링크·원자적 쓰기·Win32 `BaseException` 복구를 재확인했어요.
- **심층 감사 (v0.1.6)**: 앱 업데이터의 폴백 마커 스캐너가 일반 태그를 따옴표 인식 mode 5로 건너뛰어 `<div title="<!--">`처럼 속성 값 안의 주석·CDATA·DOCTYPE·PI 열기 뒤에도 진짜 `/releases/tag/` 링크를 찾아요(속성 값 안 `href`의 마커는 그대로 읽고, 1바이트 컷부터 전 구간 동일). 다중 토큰 `rel`(`canonical alternate`·`alternate canonical`·엔티티 구분자·대소문자)과 HTML5 숫자 문자 참조(`U+0000`·서로게이트·범위 초과는 `U+FFFD`, C1은 windows-1252)를 재확인하고, `.part` 6시간 경계와 링크된 `.part`만 삭제(대상 무변경)를 다시 고정했어요. PC 서버는 `Transfer-Encoding`·중복 `Content-Length` 400, 중복 `Host`/`Origin`·`cross-site` 403, 본문 있는 `GET`의 `Connection: close`와 잔여 바이트 드레인, U+2028/U+2029 로그 평탄화, `config.json` 심링크 방어를 HTTP 테스트로 재확인했고 `SafePrefs` 밖 원시 getter는 0건이에요.
- **심층 감사 (v0.1.5)**: 앱 업데이터의 canonical 추출은 `<div title="<link rel='canonical' …>">` 같은 다른 속성 값과 `<script>`·`<style>`·`<title>`·`<textarea>` 내용 안의 가짜 링크를, 헤드 종료 스캔은 주석·속성 값·스크립트 문자열 안의 가짜 `</head>`를 HTML5 토크나이저처럼 건너뛰어 진짜 canonical 링크가 이겨요(1바이트 컷부터 전 구간 동일). `updatesDirSafe`는 `updates`의 바로 위 부모가 심볼릭 링크여도 거부하고, 6시간 경계의 고아 `.part`는 정확히 6시간이면 남고 1ms 넘으면 지워요. PC 서버의 요청 기한 리더는 버퍼에 이미 들어온 파이프라인 요청도 요청 시작 시점부터 5초 시계를 돌리고, 연결 슬롯은 `shutdown_request` 한 곳에서만 반환해 스레드 시작 실패 때 두 번 감소하지 않아요. 로그 경로의 U+2028/U+2029도 `?`로 바꾸고, Win32 해제 도우미는 `BaseException`까지 삼키며 `clipboard_set`의 `GlobalAlloc`·`GlobalLock` 예외를 `BackendError`로 보고해요. 연결 진단(`oneLine`·`diagOneLine`)과 라벨·칩·히스토리 자르기는 이모지를 반으로 자르지 않고, Android 복사 버튼 피드백은 `onPause`·`onResume`·`render`에서 즉시 복원되며 PWA는 탭 숨김·`pagehide`에서 복원돼요.
- **최종 감사 (v0.1.4)**: PC 서버는 요청 첫 바이트부터 5초 안에 요청 전체(요청 줄·헤더·본문)를 받지 못하면 연결을 닫는 `_RequestDeadlineReader`로 한 바이트씩 흘리는 slowloris를 막고, 동시 연결 64개를 넘는 연결은 스레드를 만들지 않고 즉시 503 `server_busy`로 거절해요. `config.json`은 심볼릭 링크를 따라 읽지 않고 `O_EXCL`·0600·fsync 임시 파일을 `os.replace`로 원자적 교체하며, Win32 클릭은 버튼 업이 실패해도 버튼을 놓고 클립보드 접근은 직렬화되며 절전·전원 예외는 `BackendError`로 복구돼요. 앱 업데이터는 링크된 `updates` 디렉터리를 거부하고 6시간 넘은 고아 `.part`만 지우며 0바이트만 돌려주는 스트림에서 `IOException("empty read")`로 실패하고 SHA-256 줄의 제어문자·BOM을 엄격히 거부합니다. `SafePrefs` 밖의 원시 SharedPreferences getter는 0건이고, 탭 숨김/복귀 때 멈춘 핑·이동 루프와 실패한 수정 키 해제가 자동으로 복구돼요.
- **최종 감사 (v0.1.3)**: PC 서버는 본문을 읽지 않는 응답에서 중복 `Content-Length`(첫 줄이 0이어도)·값이 빈 `Transfer-Encoding` 헤더·중복 `Host`/`Origin`까지 막고(403/연결 종료), 연결을 닫을 때 이미 도착한 바이트만 최대 64 KiB 조용히 비워(드레인) 응답 유실(RST)과 재사용 소켓 밀수를 막아요. 손상된 `config.json`은 64 KiB까지만 읽고 선두 BOM을 허용하며, 제어문자·공백·`&`·`#`·비ASCII·128자 초과 토큰은 새 토큰을 발급해 복구합니다. 앱 업데이터 `readHtmlTag`는 0바이트만 돌려주는 스트림에서 `IOException`으로 끝나고(무한 루프 차단), `cleanupStaleApks`는 `keepName`과 같은 이름의 심볼릭 링크도 남기지 않으며, DOCTYPE 내부 서브셋(따옴표·`>`·`-->` 포함)은 1바이트 컷에서도 선형으로 건너뛰어요. 연결 진단은 유니코드 줄 바꿈 U+2028/U+2029도 공백으로 바꾸고, `Lang.format`은 단일 패스 치환으로 PC 이름의 `{2}` 같은 값이 다른 인자로 바뀌지 않아요. PWA 백업 상한은 UTF-8 바이트로 계산하고, 회전·탭 숨김 때 보내지 않은 스크롤 노치도 버립니다.
- **최종 감사 (v0.1.0)**: 200 릴리스 HTML 스캔은 HTML 주석(`<!-- … -->`)·`<!DOCTYPE>`·처리 명령어(`<?…?>`)를 요소로 보지 않아 주석 처리된 canonical 링크·DOCTYPE 안의 릴리스 URL에 속지 않고, 인용 속성 안의 `>`는 요소를 조기 종료하지 않아요. 400k 속성·끝나지 않은 `</head>`·2만 개 주석에서도 선형 시간이며, 2 MB 스캔 예산이 태그 한가운데서 잘려도 조각 태그를 반환하지 않고 "response too large"로 끝나요(완전한 태그가 예산 안에 있으면 그 태그를 씁니다). `\u` 이스케이프는 ASCII hex 4자리만 허용하고(전각·아랍 숫자 거부), `parseSha256File`은 줄 형식을 엄격히 지키며, `cleanupStaleApks`는 `PadRemote-` 접두 APK·`.part`·`.idsig`만 정리해요. 백업(schema/exportedAt·최상위 멤버만·깊이 64 초과 거부·짝 없는 서로게이트 UTF-8)과 `ConnectionDiagnostics` 토큰 원천 차단, PC 서버 `_volume_lock`·`_input_lock`·`GET /api/ping`·HEAD 무본문·`AuthThrottle` 고수위 시계·`parse_port_arg`·cp1252 콘솔을 회귀 테스트로 다시 고정했습니다.
- PC에서 URL 열기는 **`http://`·`https://`만 허용** — `file://`, `cmd://`, `javascript:`, `data:` 등은 앱과 서버 양쪽에서 거부합니다. 백슬래시(`http://host\@evil`), 제로폭·양방향 같은 유니코드 포맷 문자, C1 제어문자, 포트 범위 밖도 거부합니다.
- 재시작·종료는 API에서도 JSON 불리언 `"confirm": true`(`"true"`, `1` 불가)가 없으면 400으로 거부하고, 앱/PWA는 항상 불투명 확인 창을 먼저 띄웁니다.
- Android 권한은 정확히 4개: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. 루팅·훅·포그라운드 서비스 없음.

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

```bash
# Android (JDK 17 + Android SDK 35 build-tools 35.0.0, Gradle 없음)
ANDROID_HOME=/path/to/android-sdk ./build.sh      # → padremote-unsigned.apk

# 테스트 (JVM 4,531체크 + Python 262테스트)
JAVAC=/path/to/jdk/bin/javac JAVA=/path/to/jdk/bin/java sh tests/run-tests.sh

# PC 서버 단독 실행 (개발용, 비 Windows에서는 입력 제어가 501로 응답)
python3 pc-server/padremote_server.py --port 8765 --no-browser
```

## 검증 상태 (정직한 기록)

- **자동 테스트 통과**: JVM 4,531체크(프로토콜 직렬화·URL 화이트리스트·감도/제스처 수식·뉴트럴 배경/불투명 다이얼로그 불변식·아이콘 5종 일관성·`AppUpdater` 403→302 폴백·SHA-256·6개 언어 키, v0.0.3 `PcProfiles` MAC 검증·매직 패킷 102바이트·직렬화/마이그레이션·`WakeOnLan.broadcastTargets`·`onConfigurationChanged` 제스처 취소/포커스 복원·새 31키 × 6언어·PWA 백오프/SW/재생 줄) · Python 262테스트(401/200·상수 시간 토큰·URL 스킴·클립보드 모의·명령 디스패치·PWA 정적 자산·매니페스트·순수 뉴트럴 CSS·QR 인코더, v0.0.2 핀치 줌·단축키·Win32 `INPUT` 40바이트 마샬링, v0.0.3 Origin·Sec-Fetch-Site·Host 가드 403·CORS 헤더 부재·루프백 주소 형식·음수 Content-Length 400·깊은 중첩 JSON 400·`confirm` 엄격 불리언·URL 강화·M/Space/방향키 매핑, v0.0.5 IPv6 스로틀 정규화·표 만원 배증·중복 Content-Length 400·이중 인코딩 URL 400·`RemoteBackup` 토큰 기본 제외/손상 상한/병합·`QuickChips` 구분자 이스케이프·MAC 4표기·WOL 실패 무시·WCAG 대비·6개 언어 플레이스홀더). v0.0.6: 호환 안내·복원 요약·HEAD 무본문·31자리 Content-Length 413·UTF-8 본문·Win32 입력 직렬화·스로틀 동시성/만료·`readHtmlTag` 512KB 초과 200 HTML·`parseSha256File` 64자·prerelease/draft 거부·PWA 백업 왕복(quickjs)·WCAG 대비. v0.0.7: 프로필 편집/복제 헬퍼·상태 캡션 버전/RTT, `readHtmlTag` 1~48바이트 컷·겹치는 접두·300k 런 선형 시간, JSON 중첩 64 제한(10만 중첩 무해), 최대 백업 43,463B 왕복·초과 거부, `PcProfiles` 중복/충돌, 6개 언어 키, WCAG 대비 유지, Python: `AuthThrottle` 시계 역행·긴 만료, `/api/ping` Origin/Host/Sec-Fetch-Site/토큰 HTTP 경계, 엄격 포트·cp1252 오류 콘솔, `_input_lock` 혼합 부하·배치/탭 단위 잠금, 0.0.7 서버 PWA 호환. v0.0.8: 연결 진단 6개 언어·토큰 미포함·줄 주입 방지, PC 프로필 요약, `readHtmlTag` canonical/og:url/twitter:url 우선(8종 컷), 엄격 sha256sum 줄, `apkFileIntact`/`cleanupStaleApks`, 백업 중첩 64/10만 안전·짝 없는 서로게이트 `\uXXXX`·UTF-8 바이트 상한, 다이얼로그 팔레트 훅·입력 상태 보존·`onDestroy` 콜백 해제, WCAG 대비 유지; Python: HEAD 401/403/404/429 무본문·`/api/ping` 쿼리/토큰 위치, `AuthThrottle` 반복 시계 역행, ASCII 스트림 콘솔, Win32 12스레드 혼합 부하, PWA `padremote-v0.0.8`·유니코드/서로게이트 백업 왕복. v0.0.9: PWA 연결 진단 복사(토큰 미포함·줄 주입 방지), 백업 schema/exportedAt·최상위 멤버만·깊이 64/65/10만 거부·서로게이트 `\uXXXX` UTF-8, AppUpdater `\u` 4자리 hex·`cleanupStaleApks` PadRemote 한정, Win32 동시 볼륨 일관성·부분 실패 상태; Python: `GET /api/ping`·HEAD 무본문·`AuthThrottle` 고수위·`parse_port_arg`·cp1252 콘솔, PWA quickjs 진단/백업/360px, WCAG 대비 유지. v0.1.0: 앱 정보 카드(권한 4개 칩·최소 호환·저장 PC 배지)·내보내기 수치, `readHtmlTag` 주석/DOCTYPE/PI·인용 `>`·선형 스캔(400k 속성·끝나지 않은 `</head`·2만 주석)·예산 1..60 조각 0, `\u` 전각/아랍 숫자 거부, `RemoteBackup`/PWA 가드, PC 서버 경계·Win32 락·WCAG 대비 재확인. v0.1.1: 정수 노치 캐리(12×0.1 → 1노치, 합 불변)·`storeVerifiedApk` PadRemote 한정 정리·심볼릭 링크(대기 APK 아님, 링크만 삭제, 링크 대상 무변경)·`onConfigurationChanged` 재색칠·`carryWheel` 합 불변; Python: 8회 디코드 fail-closed(1~12중 인코딩 `%0a` 거부), Host 유니코드 포트 403, POST 비-`/api`/본문 있는 OPTIONS·GET 연결 종료·요청 밀수 1응답, 20만 중첩 JSON 400, Win32 OSError 중 수정 키 전수 해제(콤보·줌·`release_modifiers`·탭), PWA 8회 fail-closed URL 가드·끊김 중 drag 잠금 해제·재연결 재시도·정수 노치 스크롤. v0.1.3: 0바이트 스트림 `IOException`·`MAX_ZERO_READS` 16, keepName 심링크 삭제(대상 무변경), DOCTYPE 내부 서브셋 1~24바이트 컷·37만 자 7바이트 읽기 선형(<2초), 진단 U+2028/U+2029 줄 위조 차단, `Lang.format` 단일 패스(`{2}` 값 비치환), `ProfileStatus.withServerInfo` 버전·핑 표시; Python: config BOM 복구·URL 불안전 토큰 11종 재발급·64 KiB 초과/바이너리/빈 파일 재발급, 중복 CL(GET/HEAD/OPTIONS) 1응답 종료, 빈 TE 400/종료, 중복 Host/Origin 403, 40 KB 본문 드레인 뒤 응답 완전 수신, PWA 진단 줄 구분자·NaN 타임스탬프·UTF-8 백업 상한(한글 9만 자 거부)·`connLast` 버전·회전/숨김 시 대기 스크롤 폐기. v0.1.4: 요청 첫 바이트 5초 기한(헤더·요청 줄·본문 드리블) 종료, 64개 초과 연결 503 비차단·슬롯 반환 후 200, keep-alive 5.6초 유휴 후 재사용·파이프라인 200, `config.json` 심링크 대상 미변경·링크 교체·0600·임시 파일 없음, Win32 클릭 버튼 업 복구·클립보드 6스레드 직렬화(동시 열림 최대 1)·전원 예외 `backend_error`, PWA 복사 버튼 `✓ 복사됨` 전환·1.8초 복원·실패 시 라벨 유지, 숨김 중 멈춘 핑/이동 후 복귀 핑·이동 재개; JVM: 링크된 updates 디렉터리 거부·고아 `.part` 6시간 경계·`readText`/`readDownloadBody` 0바이트 스트림 `empty read`·`parseSha256File` BOM/제어문자 거부·원시 prefs getter 0건 스캔·`copy_done_label` 6개 언어·MainActivity/PWA 소스 불변식. v0.1.5: 가짜 canonical(다른 속성 값·script/style/title/textarea 안)과 가짜 `</head>`(주석·속성·스크립트) 차단·HTML5 혼합 매트릭스 전 컷(1..1,046B) 일치·`isCanonicalElement` 속성 파서·`updatesDirSafe` 부모 심링크 거부·`.part` 정확히 6시간 경계·`TextLimits`/`oneLine` 서로게이트 안전·`Lang.format` 단일 패스 재확인·백업 `lastBackupLine` 6개 언어·복사 피드백 pause/resume/render·탭 숨김 복원·`cutUnits`/`diagOneLine` 이모지 보존·PWA 백업 카드 한 줄·`/setup` 숨김 복원; Python: 파이프라인 버퍼 첫 바이트 5초 기한 종료·`begin_request` 버퍼 판정·스레드 시작 실패 슬롯 1회만 반환(상한 2 실요청 200)·70k URL 414/헤더 431·비UTF-8 경로 404/메서드 501/헤더 200·U+2028/U+2029 로그 평탄화·Win32 `BaseException`·`GlobalAlloc`/`GlobalLock` `BackendError`·PWA 이모지 컷/숨김 복원/백업 한 줄(quickjs). v0.1.6: 태그 속성 값 안의 `<!--`·`<![CDATA[` 오인 수정·다중 토큰 `rel`·HTML5 숫자 참조(`U+FFFD`/windows-1252)·폴백 스캐너 전 컷 일치·`.part` 6시간 경계·서버 프레이밍/가드 실제 HTTP 재확인·PWA 백업 변경 힌트(지금과 같음/이후 변경됨, 토큰 무관, 이전 버전 무힌트)·`SafePrefs` 원시 getter 0건. v0.1.7: openFile O_NOFOLLOW+fstat S_ISREG+dup TOCTOU·하드 링크 `.part` 대상 보존·apkFileIntact 단일 NOFOLLOW 채널·한글 제목 1400자·MAX_AT_MS 5개 시간대 16자·C1 정리/이스케이프·RestoreDelta(증가/동일/내용 변경/스탬프)·6개 언어·360dp 토큰·드레인 0.25초 기한·논블로킹 503·C1 로그 32종. v0.1.8: HTML5 태그 열기·전체 태그 이름·`asciiEqualsIgnoreCase`(ı/İ/Kelvin 차단)·세로 탭 비공백·`</3` 주석·`</>`·`Host`/`Origin` OWS·포트 1~65535·ASCII 호스트·`AuthThrottle` NaN/inf·64스레드 동시성·`parse_port_arg` 유니코드 공백·선택 상태 접근성·RestoreDelta/MAX_AT_MS/C1 재확인.
- **실기기 미검증**: 실제 Windows PC에서의 마우스/키보드/클립보드 주입, 실제 공유기·WOL 지원 PC에서의 Wake-on-LAN 매직 패킷 수신(패킷·대상 주소만 JVM 테스트로 검증), 실제 iPhone Safari PWA 터치 제스처·백오프 핑·네트워크 우선 SW, 물리 OPD2515에서의 프로필 전환·MAC 입력·포커스 복원·재생 조작, v0.0.5 Android SAF 백업 파일 선택/저장·PWA 파일 다운로드/불러오기·360px 좁은 화면·실기기 색 대비. 이 빌드 환경에는 Windows·iPhone·실기기가 없습니다. v0.0.6: 실제 구버전(0.0.5) PC 서버와의 호환 안내 표시, 실제 Windows PC에서의 동시 입력 직렬화·비UTF-8 콘솔, 물리 기기의 SAF 회전 상태 보존·복원 결과 카드·다이얼로그 중복 방지. v0.0.7: 물리 기기에서의 프로필 편집 다이얼로그·복제 흐름·상태 캡션 버전/RTT 표시, 실제 Windows PC에서의 긴 타이핑 중 마우스 반응·cp1252 stderr, 시간 보정이 일어나는 실환경의 스로틀 동작. v0.0.8: 물리 기기에서의 연결 진단 복사·요약 줄 표시, 시스템 테마 전환 중 열린 다이얼로그 팔레트 갱신·회전/재생성 후 입력 필드 유지, 실제 Windows PC에서의 12스레드 동시 입력·손상된 대기 APK 정리. v0.0.9: 물리 iPhone Safari에서의 PWA `연결 진단 복사` 클립보드 복사·360px 배치, 실제 Windows PC에서의 동시 볼륨 변경/중간 `SendInput` 실패, 실제 Android에서의 schema 포함 백업 내보내기/불러오기. v0.1.0: 물리 기기에서의 `앱 정보` 카드 칩 줄바꿈(360dp)·내보내기 결과 토스트/안내, 실제 iPhone Safari의 PWA 내보내기 토스트 수치. v0.1.1: 물리 기기에서의 정수 노치 스크롤 체감·드래그 잠금 중 끊김 후 재연결 시 PC 왼쪽 버튼 해제, 실제 Windows PC에서의 OSError 중 수정 키 해제·연결을 닫는 요청 밀수 경계. v0.1.2: 토큰 재발급 뒤 상태 배지 표시와 다른 탭 토큰 자동 반영, 회전 중 커서 재고정·백그라운드 복귀 시 제스처 초기화, 실제 IPv6 LAN에서 `/setup` QR/URL 페어링. v0.1.3: 실제 Windows PC에서의 중복 Content-Length·빈 Transfer-Encoding 밀수 경계와 잔여 바이트 드레인 체감, 실제 iPhone Safari에서의 회전·탭 숨김 중 대기 스크롤 노치 폐기. v0.1.4: 실제 Windows PC에서의 slowloris 5초 종료와 503 체감, 실제 앱·PWA·`/setup`의 `✓ 복사됨` 표시와 1.8초 뒤 복원, 실제 iPhone Safari에서 탭을 오래 숨겼다 돌아올 때의 핑·이동 재개. v0.1.5: 실제 웹 페이지에서의 canonical 선택(가짜 링크가 많은 페이지), 실제 Android 기기에서 회전·백그라운드 복귀 시 복사 피드백 복원과 백업 카드 시각 표시, 실제 iPhone Safari에서 탭 전환 후 복사 버튼 복원. v0.1.6: 실제 웹 페이지에서의 폴백 링크 선택(속성 값에 `<!--`가 있는 페이지)과 실제 기기에서 백업 후 PC·칩·설정을 바꿨을 때의 `지금과 같음`→`이후 변경됨` 표시. v0.1.7: Os.open(O_NOFOLLOW)·Os.fstat·ParcelFileDescriptor.dup으로 연 업데이트 APK 설치 화면, 하드 링크 `.part` 방어 체감, 실제 기기에서 복원 요약 문단의 360dp 줄바꿈·회전 보존. v0.1.8: TalkBack의 선택 상태(`setSelected`) 읽기와 PWA VoiceOver `aria-pressed` 안내, 실제 웹 페이지의 `<link<link …>`·`</3 …>` 같은 비표준 마크업 처리.

## 크레딧 · 라이선스

- GPL-3.0-only. UI 디자인 시스템은 PadFont/PadCTS를 거쳐 [wolfdate25/ember](https://github.com/wolfdate25/ember)(GPL-3.0-only)에서 적응했습니다 — [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
