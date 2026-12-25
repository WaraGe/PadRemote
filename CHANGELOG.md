# PadRemote CHANGELOG

PadRemote의 버전별 변경 기록입니다. 최신 변경점 요약은 [README.md](README.md)에 있고, 아래에는 `v0.0.1`부터 기록합니다.

## 변경점 (v0.0.1)

**첫 정식 릴리스 — Wi‑Fi PC 트랙패드 · 리모컨 · 클립보드/링크 전송 세트.**

### 1) Windows PC 동반 서버 (`pc-server/`)
- **Python 3.9+ 표준 라이브러리만 사용(서드파티 0)** — HTTP 서버(`padremote_server.py`), 프로토콜·인증·검증 코어(`padremote_core.py`), Win32 `ctypes` 입력 백엔드(`padremote_win.py`), 의존성 없는 QR 인코더(`padremote_qr.py`, 버전 1–10 byte 모드 ECC M).
- **실제 PC 제어**: 마우스 상대 이동(소수 누적)·좌/우 클릭·더블 클릭·버튼 누름/뗌(드래그 잠금)·휠/가로 휠 스크롤, 허용 목록 키·단축키(Enter·Esc·Backspace·Delete·Tab·Space·Win·Alt+Tab·Ctrl+C/V/A/Z/S·방향키·바탕화면 보기)·유니코드 텍스트 입력, 미디어 키(재생/일시정지·다음·이전·정지), 볼륨(음소거·±·0~100 슬라이더→키 단계), **PC 클립보드 읽기/쓰기**, **PC 기본 브라우저로 URL 열기**, **화면 잠금/화면 끄기/절전/재시작/종료**.
- **페어링 토큰**: 설치당 1회 `secrets.token_hex(16)`로 생성해 `%APPDATA%\PadRemote\config.json`(소유자 전용)에 저장. 모든 `/api/*`가 `X-PadRemote-Token` 헤더를 요구하고 `hmac.compare_digest` **상수 시간 비교**로 검증(없음/틀림 → 401).
- **보안 검증**: URL 열기는 `http://`·`https://`만 허용(`file://`, `cmd://`, `javascript:`, `data:`, `smb:`, `ftp:`, user-info URL, 공백/제어문자, 빈 호스트 모두 400 `invalid_url_scheme`), 스킴 없는 도메인은 `https://`로 정규화. 재시작·종료는 본문 `"confirm": true`(불리언)가 없으면 400 `confirmation_required`. 요청 본문 1 MiB 제한(413), 정적 파일 화이트리스트·경로 탈출 차단, 보안 헤더(nosniff·no-referrer·DENY·CSP), 로그에 쿼리스트링 미기록.
- **콘솔·설정 페이지**: 시작 시 PC 이름·LAN IP·Pairing URL·토큰·QR 코드를 출력하고, PC 로컬 전용(`127.0.0.1` 루프백만 허용) `/setup` 페이지에 QR SVG·주소·토큰·안내를 표시. 브라우저 자동 열기(`--no-browser`로 끔).
- **원클릭 런처**: `start-windows.bat`(Python 탐지·버전 확인·오류 시 일시정지), `setup-windows.ps1`(PowerShell 5.1 호환, Python 미설치 시 winget 설치 제안, `-Firewall`로 Private 프로파일 인바운드 규칙만 추가, `-Port`·`-NoBrowser`·`-NoQr`).
- 비 Windows 호스트에서는 `UnsupportedBackend`로 동작해 `/api/status`는 200, 입력 제어는 501(개발·테스트용).

### 2) iPhone 웹 앱 / PWA (`pc-server/web/`)
- PC 서버가 직접 서빙: `index.html`, `style.css`, `app.js`, `manifest.webmanifest`, `sw.js`, 아이콘(`icon-192`, `icon-512`, `icon-maskable-512`, `apple-touch-icon`), `/setup` 전용 `setup.css`.
- **순수 뉴트럴 배경만**: 라이트 `#F5F6F8`, 다크 `#0E1014` 고체 배경(색 그라데이션·앰비언트 오브 없음). 리퀴드 글래스 카드·하단 도크(투명도 2슬라이더, 0% 불투명~100% 완전 투명), **확인 창은 슬라이더와 무관하게 항상 불투명**.
- **3탭 + 플로팅 도크**: 트랙패드 / 미디어 · 전송 / 연결 · 설정. 트랙패드는 1지문 이동·탭 좌클릭·더블탭·2지문 스크롤·2지문 탭 우클릭·스크롤 모드·드래그 잠금·감도 조절, 그 밖에 미디어/볼륨/클립보드·링크(보내기·URL 열기·가져오기·최근 기록)/키보드·단축키/PC 전원(재시작·종료 확인 창), PC 연결(페어링 URL 붙여넣기 파싱)·트랙패드 동작·테마(자동/라이트/다크)·리퀴드 글래스·설치 안내.
- URL의 `?token=`을 읽어 저장한 뒤 주소창에서 제거, iOS **홈 화면에 추가** 메타·매니페스트 지원. `sw.js`는 정적 셸만 캐시(`/api/*` 제외)하며, 평문 HTTP LAN에서는 브라우저가 서비스 워커를 등록하지 않는다는 점을 UI에 정직하게 안내.

### 3) Android 태블릿 앱 (`PadRemote-0.0.1.apk`, `dev.warage.padremote`)
- **PadFont·PadCTS v1.2.2+ 리퀴드 글래스 프레임**: 3탭 플로팅 캡슐 도크(200 ms 슬라이딩 인디케이터), 순수 뉴트럴 화이트/다크 배경(`#F7F8FA→#F5F6F8`, `#101216→#0C0E12`), 카드·도크 투명도 슬라이더 2개(`dock_glass_pct`/`card_glass_pct`), **모든 다이얼로그 불투명(`DIALOG_PERCENT=0`, `DIALOG_GLOSS=0.30`)**, 도크 뒤 블러는 31+·투명도 비례·100%에서 생략, 6개 언어(ko/en/zh/ja/ru/th + 자동), 360 dp 좁은 창 레이아웃 규칙, 앱 내 업데이트(`AppUpdater`, SHA-256 검증, 403→302 폴백, 실행 시 팝업 ON/OFF, 서명 불일치 안내).
- **트랙패드 탭**: 연결 상태 배지(탭하면 설정으로), 큰 `TrackpadView`(1지문 이동·탭 좌클릭·더블탭·2지문 스크롤·2지문 탭 우클릭·스크롤 모드, 세로 드래그가 페이지 스크롤에 뺏기지 않도록 `requestDisallowInterceptTouchEvent`), 전용 **좌클릭 / 스크롤 / 우클릭** 바, **드래그 잠금** 스위치, 접이식 **감도 조절**(커서·스크롤 20~300%). 이동/스크롤 요청은 코얼레싱해 빠른 손가락에도 요청이 쌓이지 않음. 드래그 잠금이 켜진 채 화면이 닫히면 전용 스레드로 왼쪽 버튼을 즉시 떼어 PC에 버튼이 눌린 채 남지 않게 함.
- **미디어 · 전송 탭**: 미디어 제어 / 볼륨(음소거·−·+·슬라이더) / 클립보드 · 링크 전송(텍스트·링크 보내기, URL 바로 열기, PC 클립보드 가져오기+기기 클립보드 복사, 최근 12개 기록) / 키보드 · 단축키(텍스트 전송 + 14키 그리드) / PC 전원(잠금·화면 끄기·절전, 재시작·종료는 불투명 확인 다이얼로그 후 `confirm:true`).
- **연결 · 설정 탭**: PC 연결(IP·포트·토큰, 페어링 URL 통째 붙여넣기 파싱, 연결/해제/테스트, 서버 실행 명령 복사, 공용 IP 경고, 신뢰 Wi‑Fi 캡션) / 트랙패드 동작(감도·탭 클릭·자연 스크롤·햅틱) / 화면 · 테마 / 리퀴드 글래스 / 언어 / 앱 아이콘 / 앱 업데이트.
- **앱 아이콘 5종** (`activity-alias` + 앱 내 로고 동기화): 클래식 리모트(기본) · 모노 다크 · 미니멀 화이트 · 커서 포인트 · 미디어 컨트롤. 각각 레거시·원형·적응형 전경·모노크롬·미리보기 PNG와 `mipmap-anydpi-v26` XML을 생성(`tools/make_icons.py`).
- **권한 정확히 4개**: `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`. 루팅·훅·포그라운드 서비스 없음. LAN 평문 HTTP를 위해 `usesCleartextTraffic="true"`.
- **순수 Java + Android SDK만**: Gradle 없이 `build.sh`(aapt2·javac·d8·zipalign), minSdk 28·targetSdk 35.
- **프로토콜 코어(순수 Java)**: `RemoteProtocol`(요청 빌더·JSON 파서·허용 목록), `RemoteClient`(`HttpURLConnection`, 토큰 헤더, 타임아웃, 전송 오류 태그), `RemoteLink`(페어링 링크 파싱·호스트/포트/토큰 검증·LAN 판별·URL 스킴 화이트리스트), `TrackpadMath`(감도 커브·스크롤 방향·탭/더블탭 판정·볼륨 단계), `ClipHistory`.

### 4) 테스트
- **JVM 626체크** (`tests/dev/warage/padremote/PadRemoteTest.java`): 프로토콜 요청/JSON 이스케이프·파싱, URL 스킴 화이트리스트(정상 4+케이스·거부 17+케이스), 페어링 링크 파싱, 감도/스크롤/탭/볼륨 수식, 클립보드 기록, 로컬 HTTP 서버 대상 `RemoteClient` 401/200·전송 오류, `GlassOpacity`(두 채널 분리·`DIALOG_PERCENT=0`·다이얼로그 불투명·미리보기 제외), `AmbientBackground` 순수 뉴트럴 색 4개뿐·라디얼 그라데이션 없음, PWA CSS 뉴트럴/불투명 불변식, 5아이콘·매니페스트·리소스·문구 일관성, 458+145개 언어 키 6개 언어 누락 0·소스 참조 키 유효성, 매니페스트 권한 4개·버전, `AppUpdater`(403→302 폴백·SHA-256·reconcile·안전한 파일명·원자적 저장), `SingleFlight`·`UpdatePopup`, `GlassSliderTrack`, `NarrowLayout`.
- **Python 27테스트** (`tests/pc-server/test_padremote.py`): 토큰 401/200·상수 시간, 마우스/키/미디어/볼륨/클립보드/전원 검증, URL 스킴 화이트리스트, `BackendError` 500·미지원 501, 토큰 파일 생성·권한, QR 구조·독립 디코더(zxing-cpp, 있을 때)로 디코드 일치, 실제 HTTP 서버로 PWA 자산·매니페스트·CSP·경로 탈출 차단·`/setup` 루프백·본문 1 MiB 413·`--version`.

### 5) 릴리스 정보
- 버전: `v0.0.1` (`versionName="0.0.1"`, `versionCode="1"`) · 패키지 `dev.warage.padremote` · minSdk 28 · targetSdk 35 · 권한 4개
- 서명: 새 PadRemote release keystore(RSA 2048, JKS, `/workspace/padremote-keystore/padremote-release.jks`, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`, CN=PadRemote Release) **v3-only**
- APK: `PadRemote-0.0.1.apk` 802,660바이트 · SHA-256 `d9da9da784e263b2f1630ab88ef3782278a82caa893013ed6db607b747134060`
- PC 서버 zip: `PadRemote-pc-server.zip` (`PadRemote-pc-server/` 폴더에 서버 4개 .py, `start-windows.bat`, `setup-windows.ps1`, `README.md`, `LICENSE`, `web/` 10개 파일)
- 6개 언어 README: `README.md`(한국어) · `README.en.md` · `README.zh-CN.md` · `README.zh-TW.md` · `README.ja.md` · `README.th.md`
- 릴리스 노트: [docs/releases/v0.0.1.md](docs/releases/v0.0.1.md)

### 실기기 미검증 (정직한 기록)
- 실제 Windows PC에서의 마우스/키보드/클립보드/전원 주입(이 빌드 환경은 Linux라 Win32 `ctypes` 경로는 코드 검토만 수행)
- 실제 iPhone Safari PWA 터치 제스처·홈 화면 추가·렌더링(브라우저 원격 세션이 사설 IP에 접근할 수 없어 열지 못함)
- 물리 OPD2515에서의 앱 실행·UI·서버 통신(`/dev/kvm` 없음, 기기 없음)
