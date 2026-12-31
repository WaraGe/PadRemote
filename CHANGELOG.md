# PadRemote CHANGELOG

PadRemote의 버전별 변경 기록입니다. 최신 변경점 요약은 [README.md](README.md)에 있고, 아래에는 `v0.0.7`부터 기록합니다.

## 변경점 (v1.0.0) — 최종 정식 메이저 릴리스 · 전체 코드·UI·로직 마지막 버그 감사 · 마감 다듬기 · 6개 언어·README 정리 (54번째 릴리스)

**PadRemote의 마지막 정식 안정판 v1.0.0입니다. 새 기능을 더하지 않고 전체 코드·UI·로직을 마지막으로 감사해 찾은 실제 버그 3건 — 붙여넣은 페어링 주소의 거대 포트 번호가 `RemoteLink.parsePairingLink`에서 `NumberFormatException`으로 앱을 멈추던 문제(`RemoteLink.portDigits`, 기본 포트 폴백) · `TextLimits.pairAt`의 `i + 1` 오버플로 · 설치형 PWA 스플래시·창 색이 옛 팔레트(`#F5F6F8`/`#0E1014`)로 남아 있던 문제(`manifest.webmanifest` → 순수 `#FFFFFF`/`#000000`) — 를 고치고, 6개 언어 README·`pc-server/README.md`·`docs/releases/v1.0.0.md`를 v1.0.0 기준으로 정리한 릴리스입니다.** 새 `/api/*` 경로 0 · 토큰 형식 · `/setup` 레이아웃 · Python 출력 변화 없음 · 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 탭 · 십진 `KB`/`MB`만 사용은 그대로입니다.

- 기준: `v0.1.43` (`31eb8d0` / 문서 `af5d6c8`, `versionCode 53`, APK `1.04 MB` / `1,044,812 B`, PC 서버 ZIP `241.20 KB` / `241,199 B`, JVM 11,101체크 · Python 469테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="1.0.0"` · `versionCode="54"` · `RemoteProtocol.VERSION 1.0.0` · User-Agent `PadRemote/1.0.0`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-1.0.0.apk` · 1044812 bytes (1044.81 KB = 1.04 MB) · SHA-256 `cfb6390b100e6374a8a0015a5a83851b213105fa71f61773f6397651dec229ae`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 241708 bytes (241.71 KB = 0.24 MB) · SHA-256 `4b70b0ad580fdc4875c41445a0846974e2a3527a68533dc9adc98c3d3f81fb61`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v1.0.0 · 상세는 [docs/releases/v1.0.0.md](docs/releases/v1.0.0.md)

### 1) 심층 감사 — 발견·수정한 실제 버그

1. `RemoteLink.parsePairingLink` — 페어링 주소의 포트가 숫자이기만 하면 길이 제한 없이 `Integer.parseInt`를 불러, `http://192.168.0.5:99999999999999999999/?token=…`(IPv4·IPv6)를 PC 주소 칸에 붙여넣고 연결하면 `NumberFormatException`으로 앱이 중단되던 문제 → 5자리·1~65535만 읽는 `RemoteLink.portDigits(String)`로 두 분기를 통일해 호스트·토큰은 유지하고 기본 포트(8765)로 폴백.
2. `TextLimits.pairAt` — `i + 1 >= s.length()` 가드가 `i == Integer.MAX_VALUE`에서 `Integer.MIN_VALUE`로 넘쳐 `charAt`이 `StringIndexOutOfBoundsException`을 던지던 문제 → `i >= s.length() - 1` 비교로 수정.
3. `pc-server/web/manifest.webmanifest` — 설치형 PWA의 스플래시·창 색이 옛 팔레트(`background_color #F5F6F8`, `theme_color #0E1014`)로 남아 있던 문제 → 순수 `#FFFFFF`/`#000000`으로 정리.

### 2) 최종 마감 확인

- 순수 `#FFFFFF`/`#000000` 단색 배경(Android `AmbientBackground`·`colors.xml`·PWA `style.css`·`index.html`·`manifest.webmanifest`), 크리스탈 유리(서리 블러·불투명 흰 알약 없음), `@leem0gi` 여백 8·16·24dp · 48dp 터치 · 8dp 간격, 둥근 `ⓘ` 아이콘 + 아코디언 헤더 전체 탭, 숫자 직접 편집·±1·피커·범위 밖 즉시 오류 차단(`NumberRules`), 기록 10건·접기·필터 칩(`TLS` 포함)·`[되돌리기]`·진단 보고서·저장 공간 정리(`UpdateStorage`)·차단된 대기 APK 삭제(`confirmDeletePendingApk`) — 기존 계약 테스트 전부 그대로 통과.
- 새 문자열 0(6개 언어 Lang 행 유지), 6개 언어 README·`pc-server/README.md`(`## v1.0.0 additions`)·`docs/releases/v1.0.0.md`(전 버전 맥락 포함) 갱신, 문서·노트에 이진 단위 표기 0건(십진 `KB`/`MB`만).
- 보류 후보(v1.0.1 / v0.1.44): AI 코딩 세션 원탭 허용/거절, `.part` HTTP Range 이어받기 — 서버 변경 0.

## 변경점 (v0.1.43) — 저장 공간 정리 안내(UpdateStorage·십진 KB/MB·NOFOLLOW 원탭 정리) · 차단된 대기 APK 업데이트 팝업 [파일 지우기] 바로가기 · [기록 요약] 건수 줄 최적화 · 설치 상태 캐시 수명주기 · 심층 감사 (53번째 릴리스)

**카드의 UPDATE 영역에 `저장 공간 정리 · 받아 둔 업데이트 파일 1.04 MB · 오래된 .idsig/.part 2건 3.15 KB` 한 줄과 `[오래된 파일 정리]` 원탭 버튼이 붙는 릴리스입니다.** 오래된 `.idsig`/`.part`는 십진 KB/MB로만 세고(NOFOLLOW·디렉터리 안전, 링크는 링크 자신만, 진행 중 `.part`와 대기 APK 동반 파일 보존), 업데이트 팝업이 차단된 대기 APK(서명 불일치 · 다운그레이드 · 패키지 불일치 · minSdk 초과 · 같은 versionCode)를 만나면 본문에 사유와 `[파일 지우기]` 안내를 붙이고 `[파일 지우기]` 바로가기로 카드와 같은 확인 창(이름 · 십진 크기 · SHA-256 앞 12자)을 엽니다. `[기록 요약]`의 건수 줄은 사유 나열 없이 `성공 3 · 실패 2` / `성공 1 · 취소 1 · 실패 2`로 압축하고(카드·진단·공유는 기존 상세 유지), 설치 상태 캐시는 `lastUpdateTime`·versionCode가 바뀌면 resume 한 번으로 스스로 비웁니다(`InstallCheck.installedStamp` · `installedStateStale` · `refreshInstalledState`). 감사로 `canUndo`·`undoClear*`가 `[]`/손상 값 때문에 되돌리기를 막던 문제와 필터 정규화의 길이 상한 누락을 고쳤습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.42` (`2d0fe22` / 문서 `7861be3`, `versionCode 52`, APK `1.04 MB` / `1,040,716 B`, PC 서버 ZIP `240.68 KB` / `240,677 B`, JVM 10,986체크 · Python 466테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.43"` · `versionCode="53"` · `RemoteProtocol.VERSION 0.1.43` · User-Agent `PadRemote/0.1.43`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.43.apk` · 1044812 bytes (1044.81 KB = 1.04 MB) · SHA-256 `71fe2257b58f4e9fd86469d58d0731e04910145c9f9f096a4f393d4b5cd28e0a`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 241199 bytes (241.20 KB = 0.24 MB) · SHA-256 `c6234b21cdf99869b5b9c8b428a8b76e74538c5c3f84c195472bd501dfa2e543`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.43 · 상세는 [docs/releases/v0.1.43.md](docs/releases/v0.1.43.md)

### 1) 패리티 — 저장 공간 정리 안내 `UpdateStorage` · `spaceLine` · `update_storage_*` (NextStop v0.1.42 · PadFont v1.3.23 · PadGuard v0.3.16 · PadCTS v1.3.26 · SmoothOS v0.6.5 패리티)

- `UpdateStorage`(새 순수 Java 파일): `scan`(`PadRemote-*.apk.idsig`·`PadRemote-*.apk.part`만, 이름 순, `MAX_SCAN_FILES = 512`, 대기 APK 동반 파일·6시간 이내 `.part` 보존, NOFOLLOW 링크 0바이트, 디렉터리·특수 파일 제외) · `clean`(새 스캔이 찾는 링크/정규 파일만 삭제, `CleanResult(removed, freed, failed)`) · `spaceLine`(십진 `B/KB/MB/GB/TB`만, 대기 파일만/잔존만/둘 다 없음 분기) · `cleanButtonA11y` · `cleanToast`(없음/전부 실패/부분 실패/완료). `UpdateCenter.staleUpdateLeftovers`·`cleanStaleUpdateFiles`(다운로드 중 `null` 거절), 카드의 한 줄 + `[오래된 파일 정리]` 버튼(확인·다운로드 중 비활성).

### 2) 패리티 — 차단된 대기 APK 업데이트 팝업 `[파일 지우기]` 바로가기 `pendingBlockReasonText` (SmoothOS v0.6.5 패리티)

- 차단 사유 문장을 `pendingBlockReasonText` 하나로 통일(카드·팝업·차단 다이얼로그). `showUpdateDialog`가 차단된 대기 APK에서 본문에 사유+`[파일 지우기]` 안내를 붙이고 세로 버튼 열에 `[파일 지우기]`를 더해 팝업을 닫고 `confirmDeletePendingApk()` 확인 창(이름·십진 크기·SHA-256 앞 12자)을 엽니다.

### 3) 패리티 — [기록 요약] 건수 줄 최적화 `summaryCountsLine` (PadGuard v0.3.16 패리티)

- `UpdateHistory.summaryCountsLine`(`성공 3 · 실패 2`) · `DownloadHistory.summaryCountsLine`(`성공 1 · 취소 1 · 실패 2`)가 `summaryDialogBody`의 `건수 · …` 줄을 대신합니다(사유 라벨 제거, 10건 창, 모르는 값 제외). 카드·`summaryLine`·`countsLine`·진단·공유 문구는 기존 상세 유지.

### 4) 패리티 — 설치 상태 캐시 수명주기 `installedStamp` · `installedStateStale` · `noteInstalledState` · `refreshInstalledState` (SmoothOS v0.6.5 패리티)

- 스탬프 `"versionCode|lastUpdateTime"`(둘 다 모르면 `""`), 콜드/읽기 실패는 아무것도 버리지 않고 알려진 서로 다른 스탬프에서만 설치 서명·지문·versionCode·대기 APK SHA/서명/메타/설치 캐시를 함께 비웁니다. `MainActivity.onResume`이 한 번 읽어 갱신 — 카드 재그리기는 `PackageManager`를 부르지 않습니다.

### 5) 심층 감사 — 발견·수정한 실제 버그

1. `canUndo`가 `[]`·`[{}]`·손상 값에서 되돌리기를 막던 문제 → `parse(storedRaw).isEmpty()` 기준(실제 새 기록만 차단).
2. `undoClearCheckHistory`·`undoClearDownloadHistory`가 `canUndo` 규칙을 쓰지 않던 문제 → 같은 규칙 + 스태시 count 보관.
3. `UpdateHistory.normalizeFilter`·`DownloadHistory.normalizeFilter`가 길이 상한 없이 비교하던 문제 → `MAX_FILTER_CHARS = 16` 초과·빈 값은 `전체`.
4. 차단 사유 문장이 카드·팝업·다이얼로그에서 중복 계산되던 문제 → `pendingBlockReasonText` 하나로 통일.
5. AI 코딩 세션 원탭 허용/거절과 `.part` HTTP Range 이어받기는 이번에도 보류(서버 변경 0), `v0.1.44` 후보 유지.

### 6) 이전 버전 맥락

- `v0.1.42`: TLS 전용 분류 칩·건수 분리 · [기록 요약] 다운로드 분류 줄·최근 실패 우선 교대 배분 · 차단된 대기 APK 카드 · 칩·바로가기 포커스 복귀 · 심층 감사. APK `1040716` B `1.04 MB`, ZIP `240677` B, SHA-256 `136ffa3ab2868affc3d879c25918eb8003734d72b4f0616a468013f7425aea3a` · `421d5a32900e128bfdd144b2f1db907ee54cd113f5c4a82adc7a1e9a171dbef2`.

## 변경점 (v0.1.42) — TLS 전용 분류 칩·건수 분리 · [기록 요약] 다운로드 분류 줄·최근 실패 우선 교대 배분 · 차단된 대기 APK 카드([설치할 수 없어요] 비활성·[파일 지우기] 안내) · 칩·바로가기 포커스 복귀·TalkBack 문구 · 심층 감사 (52번째 릴리스)

**TLS(보안 연결) 실패가 `그 밖의 실패`에서 빠져 자기 분류 칩·건수·전용 다음 행동을 갖고, `[기록 요약]`은 실제로 실패가 있는 분류만 짧게 적으며(다운로드 쪽 `다운로드 실패 분류 · …` 줄 추가) 남는 바로가기 칸이 1개면 더 최근 실패 쪽, 2개 이상이면 확인 ↔ 다운로드를 번갈아 배분하는 릴리스입니다.** 설치할 수 없는 대기 APK(서명 불일치 · 다운그레이드 · 패키지 불일치 · minSdk가 기기 API보다 높음 · 설치본과 같은 versionCode)는 카드의 `[설치]`가 `[설치할 수 없어요]` 비활성 버튼으로 바뀌고 `[파일 지우기]` 안내가 붙습니다(`InstallCheck.pendingBlock` · `isBlocked`). 칩·바로가기를 누르면 다시 그려진 칩으로 TalkBack 포커스가 돌아오고(`pendingChipFocusTag` · `focusChipView`), 바로가기 버튼은 `필터 적용: 확인 · TLS 1` 문구를 읽습니다. 감사로 minSdk·같은 versionCode 차단의 빈 상태 문구·빈 다이얼로그 제목을 고쳤습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.41` (`83b23bf` / 문서 `1c52b87`, `versionCode 51`, APK `1.04 MB` / `1,036,620 B`, PC 서버 ZIP `240.11 KB` / `240,108 B`, JVM 10,858체크 · Python 463테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.42"` · `versionCode="52"` · `RemoteProtocol.VERSION 0.1.42` · User-Agent `PadRemote/0.1.42`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.42.apk` · 1040716 bytes (1040.72 KB = 1.04 MB) · SHA-256 `136ffa3ab2868affc3d879c25918eb8003734d72b4f0616a468013f7425aea3a`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 240677 bytes (240.68 KB = 0.24 MB) · SHA-256 `421d5a32900e128bfdd144b2f1db907ee54cd113f5c4a82adc7a1e9a171dbef2`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.42 · 상세는 [docs/releases/v0.1.42.md](docs/releases/v0.1.42.md)

### 1) 패리티 — TLS 전용 분류 칩·건수 분리 `FILTER_TLS` · `update_dl_class_tls`

- `UpdateHistory.FILTER_TLS` · `DownloadHistory.FILTER_TLS = "tls"` (PayCal · PadFont · PadGuard · PadCTS 패리티): 확인 분류 6개(`HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · TLS · 그 밖의 실패`), 다운로드 분류 8개(키 10개). `failureClassOf`가 `FAIL_TLS`를 `tls`로 보내며, HTTP 상태·시간 초과·다운로드 `sha`/`space` 결과 코드가 먼저입니다(`HTTP 503 / SSL` → HTTP 5xx, `connect timed out / SSL` → 시간 초과). 칩 `TLS 1`, 건수 줄, `[진단 공유]` 줄, 바로가기(`확인 · TLS 1`), `categoryNextAction("tls")` → `update_next_tls`, `filterLabel("tls")` → `TLS`, `migrateStoredFilter(" tls ")` → `tls`. 새 문자열 `update_dl_class_tls` 6개 언어.

### 2) 패리티 — [기록 요약] 바로가기 최근 실패 우선·교대 배분 + `summaryCategoryLine` 0건 숨김

- `UpdateHistory.SummaryShortcut` · `summaryFilterShortcuts(checks, downloads, checkFilter, downloadFilter, max)` (PadGuard v0.3.15 패리티): 남는 칸 1개면 더 최근 실패 쪽(동시각은 확인), 2개 이상은 확인 → 다운로드 → 확인 … 교대. 1건 이상인 분류만(칩 순서), 10건 창 밖 실패 제외. 바로가기는 필터 저장 + 기록 영역·그 쪽 접힘을 함께 펼치고 그 칩으로 포커스를 옮깁니다.
- `UpdateHistory.summaryCategoryLine` · `DownloadHistory.summaryCategoryLine` · `DownloadHistory.failureCount`: 실제로 기록이 있는 분류만(`HTTP 5xx 1 · TLS 1`). `[기록 요약]` 확인 분류 줄을 이 압축 줄로 바꾸고, 다운로드 블록에 `다운로드 실패 분류 · …`(`update_summary_dl_classes`) 줄 추가. 0건 분류는 숨기고 실패가 없으면 두 줄 모두 없습니다.

### 3) 패리티 — 차단된 대기 APK 카드 `[설치할 수 없어요]` 비활성·`[파일 지우기]` 안내

- `InstallCheck.MIN_SDK` · `SAME_VERSION` · `pendingBlock(blockReason, minSdk, archiveVersionCode, deviceSdk, installedVersionCode)` · `isBlocked` (SmoothOS v0.6.4 · PadCTS v1.3.25 패리티): 설치 호환성 검사가 먼저, 그다음 `minsdk`, 마지막 `same`; 모르는 값(0)은 막지 않습니다. `MainActivity.installCompatibility`가 이 결정을 쓰고, 카드의 `[설치]`가 `update_install_blocked_btn`(`설치할 수 없어요`) 비활성 버튼(`0.45f` 흐림) + 경고 콜아웃(`update_pending_delete_hint`, `[파일 지우기]` 안내)으로 바뀝니다. `showInstallBlockedDialog`도 minSdk·같은 versionCode를 대기 APK 메타 안내로 설명하고 `[파일 지우기]` 안내를 붙입니다.

### 4) 패리티 — 칩·바로가기 포커스 복귀·TalkBack 문구

- `MainActivity.pendingChipFocusTag` · `focusChipView` · 칩 태그 `check-chip:<필터>` / `dl-chip:<필터>`: 칩을 누르면 다시 그려진 칩(분류 칩을 풀면 `전체`)에 TalkBack 포커스와 `requestRectangleOnScreen` 스크롤을 복원합니다.
- `showGlassDialog(..., String[] extraDescriptions, ...)` 오버로드 + `update_summary_shortcut_a11y`(`필터 적용: 확인 · TLS 1`): `[기록 요약]` 바로가기 버튼이 동작을 말하고, 누르면 같은 태그로 포커스를 옮깁니다. 새 문자열 `update_install_blocked_btn` · `update_pending_delete_hint` · `update_summary_shortcut_a11y` 6개 언어.

### 5) 심층 감사 — 발견·수정한 실제 버그

1. `MainActivity.launchPendingInstall` — minSdk·같은 versionCode 차단은 `InstallCheck.statusKey`가 비어 상태 줄이 `""`가 되던 문제 → `pendingCompatNotice`/차단 제목 폴백.
2. `MainActivity.showInstallBlockedDialog` — `InstallCheck.titleText(reason)`이 `minsdk`·`same`에서 빈 제목이 되던 문제 → `update_install_block_title` 고정 + 메타 안내 본문 + `[파일 지우기]` 안내.
3. TLS 실패가 `그 밖의 실패`에 섞이고 `categoryNextAction("tls")`가 비어 있던 문제 → `FILTER_TLS` 전용 분류·칩·다음 행동.
4. 확인·다운로드 기록이 둘 다 있으면 남는 칸 1개에서 다운로드 분류 바로가기가 결코 나오지 않던 문제 → `summaryFilterShortcuts` 최근 실패 우선·교대 배분.
5. `[기록 요약]` 확인 분류 줄이 0건 분류를 늘어놓고 다운로드 블록에는 분류 줄이 없던 문제 → `summaryCategoryLine` 압축 + `update_summary_dl_classes`.
6. 후보 점검 — AI 코딩 세션 원탭 허용/거절(PC 서버 라우트·1회용 토큰·훅 설치 필요)과 `.part` HTTP Range 이어받기(NOFOLLOW/CREATE_NEW 경계·206 검증 부담)는 이번에도 보류(서버 변경 0), v0.1.43 후보 유지.

### 6) 이전 버전 맥락

- `v0.1.41`: 필터 pref 시작 시 1회 정리·이전 · 분류 칩 다시 탭 시 전체 해제 · `[되돌리기]` 확인 창 재생성 유지 · 대기 APK 메타 사전 안내·성공 상세 메타 줄 · 심층 감사. APK `1036620` B `1.04 MB`, ZIP `240108` B, SHA-256 `79247d3c720e29ce3ede8d6a7d492479fae877a5bca977d61e99e2c8f2a7eb69` · `d988237fc36c2b7fc693cd18bb26cf2776c07fdebaf03e2be5e4da699723ff6c`.

## 변경점 (v0.1.41) — 필터 pref 시작 시 1회 정리·이전 · 분류 칩 다시 탭 시 전체 해제 · [되돌리기] 확인 창 재생성 유지 · 대기 APK 메타 사전 안내·성공 상세 메타 줄 · 심층 감사 (51번째 릴리스)

**확인·다운로드 필터 pref를 시작 시 한 번 정리·이전하고, 이미 선택된 실패 분류 칩을 다시 누르면 `전체`로 풀리는 릴리스입니다.** `[되돌리기]` 확인 창은 화면이 다시 만들어져도 한 번용 보관분이 유효하면 다시 뜨고, 대기 APK의 `minSdk`가 기기 API보다 높거나 `versionCode`가 설치본과 같으면 카드에 사전 안내(`pendingCompatNotice`)를 붙이며 성공 상세에는 `대기 APK 정보 · versionCode 51 · minSdk 28` 줄이 붙습니다. 감사로 확인 기록 접기 TalkBack 건수가 10건 창 밖 기록을 세던 문제와 설치된 versionCode를 매번 조회하던 문제를 고쳤습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.40` (`69528bf` / 문서 `7d4eaea`, `versionCode 50`, APK `1.05 MB` / `1,049,107 B`, PC 서버 ZIP `239.56 KB` / `239,558 B`, JVM 10,774체크 · Python 460테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.41"` · `versionCode="51"` · `RemoteProtocol.VERSION 0.1.41` · User-Agent `PadRemote/0.1.41`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.41.apk` · 1036620 bytes (1036.62 KB = 1.04 MB) · SHA-256 `79247d3c720e29ce3ede8d6a7d492479fae877a5bca977d61e99e2c8f2a7eb69`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 240108 bytes (240.11 KB = 0.24 MB) · SHA-256 `d988237fc36c2b7fc693cd18bb26cf2776c07fdebaf03e2be5e4da699723ff6c`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.41 · 상세는 [docs/releases/v0.1.41.md](docs/releases/v0.1.41.md)

### 1) 패리티 — 확인·다운로드 필터 pref 시작 시 1회 정리·이전 `cleanUpdateFilterPrefs` · `migrateStoredFilter`

- `UpdateHistory.migrateStoredFilter(Object)` · `DownloadHistory.migrateStoredFilter(Object)` (SmoothOS v0.6.3 · PadCTS v1.3.23 · PadFont v1.3.21 패리티): 정확한 유효 키는 유지, 앞뒤 공백이 붙은 유효 키(`" http5xx "`)는 다듬은 키로 한 번만 이전, 비-문자열·미지·빈 값·16자(`MAX_FILTER_CHARS`) 초과는 `""`를 돌려 제거합니다. 확인 쪽 `isValidFilter`·`sanitizeStoredFilter`는 `all·success·failure`와 다섯 분류 키, 다운로드 쪽은 아홉 정밀 키만 받습니다. `UpdateCenter.cleanUpdateFilterPrefs(Context)`가 `MainActivity.onCreate`에서 `render()` 전에 한 번 실행되고, 유효한 선택은 재시작 뒤에도 유지됩니다.

### 2) 패리티 — 분류 칩 다시 탭 시 `전체`로 해제 `toggleSelection` · `isClassFilter`

- `UpdateHistory.isClassFilter` · `toggleSelection(current, tapped)` · `DownloadHistory.isClassFilter` · `toggleSelection` (SmoothOS v0.6.3 패리티): 이미 선택된 실패 분류 칩을 다시 누르면 선택이 풀려 `전체`로 돌아가고, 기본 세 칩(전체·성공·실패 / 전체·성공)은 그대로입니다. 카드의 확인 분류 칩 줄과 다운로드 필터 칩 줄이 이 헬퍼를 씁니다.

### 3) 패리티 — `[되돌리기]` 확인 창 화면 재생성 유지 `undoDialogKind` · `canUndo` · `dialogDismissHook`

- `UpdateHistory.canUndo` · `DownloadHistory.canUndo` (PadGuard v0.3.14 패턴): 보관분 있음 · 건수 > 0 · 기록 비어 있음. `UpdateCenter.canUndoCheckHistory` · `canUndoDownloadHistory`가 같은 잠금 안에서 확인합니다. `MainActivity`는 `undoDialogKind`를 `onSaveInstanceState("undoDialog")`에 저장하고 `restoreUndoDialogAfterRecreate()`로 다시 띄우며, `dialogDismissHook`이 어떤 닫힘에서도 기억을 지우고 `showTrackedDialog`가 한 번만 실행, `onDestroy`가 훅을 비웁니다.

### 4) 패리티 — 대기 APK 메타 활용 확대 `pendingCompatNotice` · 성공 상세 메타 줄

- `UpdateHistory.pendingMetaLine(versionCode, minSdk)` (`versionCode 51 · minSdk 28`, 모르는 값 0 생략·과도값 절단), `pendingCompatNotice(minSdk, versionCode, deviceSdk, installedVersionCode)` — minSdk가 기기 API보다 높으면 `update_pending_warn_minsdk`, versionCode가 설치본과 같으면 `update_pending_warn_same`(둘 다면 minSdk 먼저, 모르는 값 0은 거짓 경고 없음). 카드 대기 줄 아래 사전 안내를 붙이고, `DownloadHistory.withPendingMetaLine` + 9인자 `detailMessage(..., pendingVersionCode, pendingMinSdk)`가 서명 키 줄 아래에 `대기 APK 정보 · versionCode 51 · minSdk 28`(`update_dl_meta_line`)을 붙입니다. Lang 3키 × 6개 언어.

### 5) 심층 감사 — 발견·수정한 실제 버그

1. `UpdateHistory.toggleA11y`가 최근 10건 창 밖 기록까지 세던 문제 → `validCount(shown)`로 통일.
2. `UpdateCenter.currentVersionCode`가 호출마다 `getPackageInfo`를 부르던 문제 → 한 번 읽은 양수 값을 `installedVersionCodeCache`에 기억(읽기 실패 0은 재시도).
3. `[되돌리기]` 확인 창이 화면 재생성에서 사라지던 문제 → `undoDialogKind` + `canUndo` + `dialogDismissHook` + `restoreUndoDialogAfterRecreate`.
4. AI 코딩 세션 원탭 허용/거절은 서버 라우트·1회용 토큰·훅 설치가 필요한 큰 작업이라 이번에도 보류(서버 계약 변경 없음), `.part` HTTP Range 이어받기는 NOFOLLOW/CREATE_NEW 경계와 206 검증 부담으로 미도입 — v0.1.42 후보 유지.
5. 회전/테마 재구성 점검(`render()` 전면 재구성, 접힘 상태는 ui prefs, `undoDialogKind`는 번들로만 전달) · PC 서버(Python) 신규 결함 없음.

### 6) 이전 버전 맥락

- `v0.1.40`: HTTP 503 (HTTP 5xx) 라벨 병기 · 확인·다운로드 기록 6건 이상 최신 5건 접힘 · `[기록 요약]` 필터 상태 줄·실패 분류 바로가기 · 설치 직전 호환성 검사 `InstallCheck`·`InstallArchiveCache` · 심층 감사. APK `1049107` B `1.05 MB`, ZIP `239558` B, SHA-256 `b5ebc32840fa189534b4a0bb5b785da1181981730000886d194b9d8e8632d9a4` · `2a3cd4a678819471b5a6735c5dc35027637caa5033d2022a792997fc8e96c099`.

## 변경점 (v0.1.40) — HTTP 503 (HTTP 5xx) 라벨 병기 · 기록 6건 이상 최신 5건 접힘 · [기록 요약] 필터 상태 줄·분류 바로가기 · 설치 직전 호환성 검사 · 심층 감사 (50번째 릴리스)

**다운로드 실패 줄이 `HTTP 503 (HTTP 5xx)`처럼 상태 코드와 분류를 함께 적고, 확인·다운로드 기록은 6건 이상이면 최신 5건만 접어 `[자세히 보기]`/`[접기]`로 펼치는 릴리스입니다.** `[기록 요약]`에는 선택 필터 상태 줄과 실패 분류 바로가기 버튼(최대 2개)이 붙고, 확인 `다음 행동`은 선택한 실패 분류를 따릅니다. 설치 화면 전에는 `InstallCheck`·`InstallArchiveCache`가 카드의 아카이브 1회 읽기를 공유해 패키지 불일치·서명 불일치·다운그레이드를 막고 이유를 설명합니다. 감사로 400자 상세 우선 분류를 제목·상세·다음 행동·카드 줄·요약 줄에 넓히고 모르는 다운로드 결과 코드를 모든 집계에서 제외했습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.39` (`289ae58` / 문서 `fdca27d`, `versionCode 49`, APK `1.03 MB` / `1,032,524 B`, PC 서버 ZIP `238.97 KB` / `238,966 B`, JVM 10,618체크 · Python 457테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.40"` · `versionCode="50"` · `RemoteProtocol.VERSION 0.1.40` · User-Agent `PadRemote/0.1.40`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.40.apk` · 1049107 bytes (1049.11 KB = 1.05 MB) · SHA-256 `b5ebc32840fa189534b4a0bb5b785da1181981730000886d194b9d8e8632d9a4`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 239558 bytes (239.56 KB = 0.24 MB) · SHA-256 `2a3cd4a678819471b5a6735c5dc35027637caa5033d2022a792997fc8e96c099`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.40 · 상세는 [docs/releases/v0.1.40.md](docs/releases/v0.1.40.md)

### 1) 패리티 — 설치 직전 호환성 검사 `InstallArchiveCache` · `InstallCheck`

- `InstallCheck`(순수 Java): `normalizeFingerprints` · `sameSigners` · `signersCoverInstalled`(v3 키 회전 계보) · `isDowngrade` · `check`(OK · PACKAGE_MISMATCH · SIGNER_MISMATCH · DOWNGRADE, 모르는 아카이브 값은 막지 않음) · `messageKey`/`statusKey`/`titleKey`/`messageText`/`statusText`/`titleText`. `AppUpdater.InstallArchive`·`InstallArchiveCache`(`SignerCache.cacheKey` 키, hits/misses, 링크·0바이트·null 거부). `UpdateCenter.readPendingArchive` 1회 읽기로 서명·메타·설치 캐시를 함께 채우고, `pendingInstallArchive`·`installedSignerFingerprints`·`currentVersionCode` 추가, 세 캐시를 함께 비움. `MainActivity.launchPendingInstall`이 `installCompatibility(pending)` 뒤 `showInstallBlockedDialog`로 막고 설치 화면을 열지 않음. Lang 7키 × 6개 언어.

### 2) 패리티 — 기록 6건 이상 최신 5건 기본 접힘 + `[자세히 보기]`/`[접기]`

- `COLLAPSED_VISIBLE_RECORDS = 5` · `MIN_COLLAPSE_RECORDS = 6`(확인·다운로드 공통), `visibleRecords`가 접힘 5건·펼침 최대 10건, `collapsible` 6건부터, `toggleA11y` 유효 건수. 기존 `open.update_history` / `open.download_history` 상태를 그대로 사용.

### 3) 패리티 — `[기록 요약]` 필터 상태 줄·실패 분류 바로가기 · 분류별 다음 행동

- `UpdateHistory.summaryDialogBody` 4인자 오버로드 + `DownloadHistory.filterStateLine`, `visibleFailureClasses` · `filterShortcutLabel`, `SUMMARY_MAX_FILTER_SHORTCUTS = 2`(버튼 합계 6개 이하), 누르면 필터를 켜고 기록 영역을 펼침(`update_records_open`). `UpdateHistory.categoryNextAction` + `update_next_other`. Lang 3키 × 6개 언어.

### 4) 패리티 — `HTTP 503 (HTTP 5xx)` 라벨 병기 · 실패 상세 `boxCapPx` 통합

- `UpdateHistory.reasonLabel`이 HTTP 5xx에 `상태코드 (HTTP 5xx)`를 병기(확인 줄·제목·분류·요약·다운로드 줄·건수 줄 공통, 다운로드 상세 제목은 `다운로드 실패 상세 · HTTP 5xx` 유지). 확인·다운로드 실패 상세 다이얼로그가 공용 `DialogColumn` + `ScreenFit.dialogBoxCapPx` + `CappedScrollView` 경로를 공유함을 소스 계약과 `dialogBoxCapPx(300,320,72)=392`로 확인.

### 5) 심층 감사 — 발견·수정한 실제 버그

1. 120자 카드 오류만 보던 `detailTitle` · `detailMessage` 분류 · `nextAction(Record)` · `line` · `summaryLine` → `recordRaw`(400자 상세 우선)로 통일.
2. 모르는 다운로드 결과 코드를 세던 `validCount` · `statsLine` · `countsLine` · `newestFailure` · `collapsible` · `visibleRecords` · `toggleA11y` → `filter`·`failureCount`와 같은 기준으로 제외.
3. `UpdateHistory.filterStateLine` 유효 기록 수를 10건 창으로 통일.
4. 분류 필터 선택 시 `다음 행동`이 최신 확인만 보던 문제 → `categoryNextAction(currentFilter)` 우선.
5. 아카이브 읽기 실패 시 서명 캐시만 비우던 경로 → 메타·설치 캐시도 함께 clear.
6. AI 코딩 세션 원탭 허용/거절은 서버 라우트·1회용 승인 토큰·훅 설치가 필요한 큰 작업이라 이번 버전에서 제외하고 설계 범위만 확인해 v0.1.41 후보로 유지(서버 계약 변경 없음).
7. 회전/테마 재구성 캐시 키 없음 확인(`render()` 전면 재구성 + 접힘 상태는 ui prefs). PC 서버(Python) 신규 결함 없음.

### 6) 이전 버전 맥락

- `v0.1.39`: 확인 기록 실패 분류 필터 칩(`FILTER_HTTP_403`·`FILTER_HTTP_5XX`·`FILTER_TIMEOUT`·`FILTER_OFFLINE`·`FILTER_OTHER`·`CLASS_FILTERS`·`failureClassOf`·`visibleClassFilters`·`effectiveFilter`), HTTP 5xx·TLS 전용 다음 행동(`update_next_5xx`·`update_next_tls`·`update_dl_next_5xx`·`update_dl_next_tls`·`isHttp5xx`), 지운 기록 1회 `[되돌리기]`(`undoClearCheckHistory`·`undoClearDownloadHistory`·`clearUndoBody`·`undoDoneToast`), `cleanCheckFilterPref`, `ScreenFit.dialogScrollHeightPx`·`dialogBoxCapPx`. APK `1032524` B `1.03 MB`, ZIP `238966` B, SHA-256 `5d18c53b05e772d1eec0734bb1c6eebebd7b2ed11220b75993fdd99f09935c65` · `3391644205c6a0068a3baab8289f12ba8edbfd3f896858c0d314ee9613f9479c`.

## 변경점 (v0.1.39) — 확인 기록 실패 분류 필터 칩 · HTTP 5xx·오프라인/TLS 전용 다음 행동 · 지운 기록 1회 [되돌리기] · 요약 다이얼로그 boxCap 안전장치 · 심층 감사 (49번째 릴리스)

**확인 기록에 실패 분류 필터 칩(HTTP 403 · HTTP 5xx · 시간 초과 · 오프라인 · 그 밖의 실패)이 생기고 `HTTP 5xx`·`오프라인`·`TLS` 실패에 전용 다음 행동이 붙는 릴리스입니다.** `[기록 비우기]` 직후 `[되돌리기]` 확인 창으로 한 번만 복원하고, 확인 기록 필터는 `update_history_filter`에 남아 재시작 뒤에도 유지됩니다(`[기록 비우기]` 시 `전체` 초기화). `[기록 요약]`·`[진단 공유]`에 확인 실패 분류별 건수 줄이 붙고, 5버튼 세로 열은 화면 85% 예산에서도 하단 버튼이 잘리지 않도록 `ScreenFit.dialogBoxCapPx`와 72 dp 스크롤 바닥값을 씁니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.38` (`51da316` / 문서 `4de04a3`, `versionCode 48`, APK `1.03 MB` / `1,028,428 B`, PC 서버 ZIP `238.48 KB` / `238,484 B`, JVM 10,488체크 · Python 454테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.39"` · `versionCode="49"` · `RemoteProtocol.VERSION 0.1.39` · User-Agent `PadRemote/0.1.39`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.39.apk` · 1032524 bytes (1032.52 KB = 1.03 MB) · SHA-256 `5d18c53b05e772d1eec0734bb1c6eebebd7b2ed11220b75993fdd99f09935c65`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 238966 bytes (238.97 KB = 0.24 MB) · SHA-256 `3391644205c6a0068a3baab8289f12ba8edbfd3f896858c0d314ee9613f9479c`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.39 · 상세는 [docs/releases/v0.1.39.md](docs/releases/v0.1.39.md)

### 1) 확인 기록 실패 분류 필터 칩 (`UpdateHistory` · `MainActivity` · `UpdateCenter` · `Lang`)

- 5분류 `FILTER_HTTP_403` · `FILTER_HTTP_5XX` · `FILTER_TIMEOUT` · `FILTER_OFFLINE` · `FILTER_OTHER`(`CLASS_FILTERS`), `failureClassOf(Record)` 1:1 분류(상세 우선), `visibleClassFilters`(빈 기록 고아 칩 0), `effectiveFilter`(사라진 분류만 `전체`로, 빈 기록은 복원 필터 유지), `filteredTitle`(`확인 기록 · HTTP 403 1건 / 전체 10건`), `filterChipLabel` · `emptyFilterText` · `filterLabel`, `categoryCountsLine` · `diagShareCheckLine`, `summaryDialogBody` 확인 실패 분류 줄, 6인자 `diagShareBody` 머리말 `확인 실패 분류: …` 줄. Lang 9키 × 6개 언어.

### 2) HTTP 5xx · 오프라인/TLS 전용 다음 행동 · 5xx 최신 실패 [다시 다운로드]

- `UpdateHistory.isHttp5xx` · `nextActionKey`의 `update_next_5xx` · `update_next_tls`, `DownloadHistory.nextAction`의 `update_dl_next_5xx` · `update_dl_next_tls`, `detailTitle` HTTP 5xx → `다운로드 실패 상세 · HTTP 5xx`, `retryable` 5xx/408/429/오프라인/TLS/체크섬/취소 허용, 최신 5xx 실패 상세 `[다시 다운로드]`(`isNewestFailure`).

### 3) 지운 기록 1회 [되돌리기] · 확인 기록 필터 재시작 유지

- `UpdateCenter.clearCheckHistory`/`clearDownloadHistory`가 지운 건수를 돌려주고 원문·건수를 잠금 안에서 메모리에 보관, `undoClearCheckHistory`/`undoClearDownloadHistory`가 한 번만 복원(그사이 새 기록이 있으면 `false`), `clearedCheckHistoryCount`/`clearedDownloadHistoryCount`, `clearUndoBody`/`clearDownloadUndoBody`/`undoDoneToast`/`undoDownloadDoneToast`/`undoButtonLabel`/`clearUndoTitle`, `MainActivity.showClearUndoDialog`의 `[되돌리기]`·`[닫기]` 창. `historyFilter`가 `effectiveFilter` 적용, `cleanCheckFilterPref`가 손상·미지 값만 제거, `[기록 비우기]`에서 `전체` 초기화.

### 4) 요약 다이얼로그 boxCap 안전장치 · 심층 감사

- `ScreenFit.dialogScrollHeightPx`(72 dp 바닥값) · `ScreenFit.dialogBoxCapPx`(예산 vs 고정 영역+스크롤 중 큰 쪽) · `DialogColumn.onMeasure`가 스크롤 뷰 여백 합산 + `AT_MOST(boxCap)` 측정.
- 감사 수정: 10건 창 밖 확인 집계(okCount/failCount/summaryLine/filter/filterStateLine) → 10건 창 제한, boxCap로 5버튼 요약 열 하단 버튼 잘림 수정, 120자 카드 오류 대신 400자 상세 우선 분류, 빈 기록/사라진 분류 고아 칩·공유 머리말 불일치 수정, 손상 `update_history_filter` 정리, HTTP 5xx·TLS 다음 행동 추가, 5xx 상세 제목 정리, 회전/테마 재구성 캐시 키 없음 확인(`render()` 전면 재구성).

### 5) 이전 버전 맥락

- `v0.1.38`: 확인·다운로드 기록 최근 10건(`MAX_RECORDS` 10 · `MAX_RAW_CHARS` 16,384 · `MAX_REPORT_CHARS` 4,096 · drop-oldest), 다운로드 실패 분류 HTTP 5xx·그 밖의 실패(9키), 최근 4초 `EtaWindow`, 대기 APK `PendingMetaCache`·아카이브 1회 읽기, `[기록 요약]` 5버튼 세로 열·스크롤 상한, `[진단 공유]` 분류·추세 줄, `CHECK_HISTORY_LOCK`. APK `1028428` B `1.03 MB`, ZIP `238484` B, SHA-256 `2a430cbba3c01a6f3f6d31bd09b40cc1c2427070fdbff7b89aa13e9746c93d75` · `a6607934d4d52fa4abed6bd490656a584c47fa1677dd77188353a172a22bdf83`.

## 변경점 (v0.1.38) — 확인·다운로드 기록 최근 10건 · HTTP 5xx·그 밖의 실패 분류 · 최근 4초 EtaWindow · 대기 APK PendingMetaCache · 5버튼 요약 열·진단 공유 분류 줄 · 심층 감사 (48번째 릴리스)

**확인 기록과 다운로드 기록이 각각 최근 10건까지 남고, 다운로드 실패 분류에 `HTTP 5xx`·`그 밖의 실패`가 더해져 9개 필터 칩에서 모든 실패가 정확히 한 분류에 속하는 릴리스입니다.** 진행 줄의 남은 시간은 최근 4초 구간 속도(`UpdateProgress.EtaWindow`)로 계산하고 멈춤 시간(`nowElapsedMs`)을 반영하며, 대기 APK 메타는 `AppUpdater.PendingMetaCache`에 기억해 서명 캐시와 PackageManager 아카이브 읽기 1회를 공유합니다. `[기록 요약]`은 성공률 추세 줄·지우기 바로가기를 포함한 5버튼 세로 한 열과 높이 제한 스크롤 본문으로 열리고, `[진단 공유]` 머리말에 실패 분류별 건수·성공률 추세 줄이 붙습니다. 확인 기록 지우기/추가 경합 잠금, 빈 서명 지문 미캐시, 긴 사유 40자 제한, PWA 백업 포트 검증을 고쳤습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.37` (`8c904e1` / 문서 `f4bac09`, `versionCode 47`, APK `1.02 MB` / `1,024,332 B`, PC 서버 ZIP `237.70 KB` / `237,696 B`, JVM 10,355체크 · Python 447테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.38"` · `versionCode="48"` · `RemoteProtocol.VERSION 0.1.38` · User-Agent `PadRemote/0.1.38`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.38.apk` · 1028428 bytes (1028.43 KB = 1.03 MB) · SHA-256 `2a430cbba3c01a6f3f6d31bd09b40cc1c2427070fdbff7b89aa13e9746c93d75`
- PC 서버 ZIP: `PadRemote-pc-server.zip` · 238484 bytes (238.48 KB = 0.24 MB) · SHA-256 `a6607934d4d52fa4abed6bd490656a584c47fa1677dd77188353a172a22bdf83`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.38 · 상세는 [docs/releases/v0.1.38.md](docs/releases/v0.1.38.md)

### 1) 확인·다운로드 기록 최근 10건 (`UpdateHistory` · `DownloadHistory`)

- `MAX_RECORDS` 5/3 → 10, `MAX_RAW_CHARS` 16,384(둘 다), `MAX_REPORT_CHARS` 4,096. `UpdateHistory.append`에 drop-oldest 가드(`serialize` 헬퍼) 추가. 최악 크기 10건 JSON 왕복, 기존 3/5건 JSON 호환(4/6건으로 이어짐). 통계·추세·요약·진단이 모두 최근 10건 기준(`성공률 추세 · 이전 9건 100% → 최신 1건 0% (하락)`).

### 2) `HTTP 5xx` · `그 밖의 실패` 분류 + `effectiveFilter` 패리티 (`DownloadHistory` · `Lang`)

- 9개 필터 키 `all · ok · http403 · http5xx · timeout · checksum · shaasset · space · other`(`FILTER_HTTP_5XX` · `FILTER_OTHER`), `failureClassOf` 1:1 분류(HTTP 500~599 → `HTTP 5xx`, HTTP 우선; 그 밖의 모든 실패 → `그 밖의 실패`), `visibleFilters`는 빈 기록에서 고아 분류 칩을 그리지 않음(`[all, ok]`), `effectiveFilter`는 복원 필터를 빈 기록에서 유지하고 사라진 분류만 `전체`로 복귀. `categoryCountsLine`(분류별 건수 줄 · `실패 없음`). Lang 4키 × 6개 언어.

### 3) 최근 4초 구간 남은 시간 (`UpdateProgress.EtaWindow` · `UpdateCenter`)

- `ETA_WINDOW_MS = 4_000L` · `ETA_WINDOW_MAX_SAMPLES = 32` · `EtaWindow`(`reset`/`add`/`size`/`etaSeconds(total[, nowElapsedMs])`/`etaText(total[, nowElapsedMs])`), `progressBody(done, total, window[, nowElapsedMs])`. 멈춤 시간을 반영해 추정이 늘고 4초 넘는 멈춤·1초 미만·완료·1시간 초과는 생략. `UpdateCenter.dlEtaWindow`를 새 다운로드·재시도 시작·진행 재시작·종료에서 초기화하고 진행 콜백마다 표본 추가.

### 4) 대기 APK `PendingMetaCache` · 아카이브 1회 읽기 (`AppUpdater` · `UpdateCenter`)

- `AppUpdater.PendingMeta` · `PendingMetaCache`(path · size · mtime 키, `hits`/`misses`, 링크·디렉터리·0바이트·null 거부). `UpdateCenter.readPendingArchive`가 `getPackageArchiveInfo` 1회로 서명 지문·일치 상태·매니페스트 메타를 함께 계산하고 `pendingSignerCache`/`pendingMetaCache`를 함께 채웁니다. 두 캐시 모두 같은 5곳에서 clear.

### 5) `[기록 요약]` 5버튼 세로 열·스크롤 상한 + `[진단 공유]` 분류·추세 줄

- `showUpdateSummaryDialog`: `[복사] · [확인 기록 지우기] · [다운로드 기록 지우기] · [공유] · [닫기]` 세로 한 열(`alwaysColumn=true`, `selectableBody=true`), `CappedScrollView`/`DialogColumn`/`ScreenFit.dialogScrollMaxHeightPx`로 본문 스크롤 상한. `UpdateHistory.diagShareDownloadLine` → 6인자 `diagShareBody` 머리말 둘째 줄에 `다운로드 실패 분류: … · 성공률 추세 …`.

### 6) 심층 감사 — 발견·수정

1. 확인 기록 [기록 비우기] vs 체크 워커 append 경합 → `CHECK_HISTORY_LOCK`(4곳).
2. 읽지 못한 대기 APK 서명(빈 지문)을 `확인 불가`로 캐시하던 문제 → 빈 지문은 캐시하지 않고 다음 렌더에서 재시도.
3. `countsLine`에 200자 원시 사유가 붙던 문제 → 사유 라벨 40자(`MAX_REASON_LABEL_CHARS`) 제한.
4. 빈 기록에서 복원된 분류 필터가 고아 칩으로 그려지던 문제 → `visibleFilters` 가드.
5. 기록 10건 확대에 따른 JSON·보고서 상한 불일치 → 16,384/4,096 + `UpdateHistory.append` drop-oldest 가드.
6. PWA 백업 가져오기가 불리언/소수 포트(`true`→1, `8765.5`)를 저장하던 문제 → 정수 1..65535만 허용(`V0138PwaBackupPortTests`).

### 7) 이전 버전 맥락

- `v0.1.37`: 다운로드 실패 분류 필터 칩(7키 `all·ok·http403·timeout·checksum·shaasset·space`), 최근 실패만 `[다시 다운로드]`(`isNewestFailure`), `AppUpdater.SignerCache`·`pendingSignerCache`, `[기록 요약]` 지우기 바로가기·성공률 추세(`trendLine`·`checkTrendLine`), 4버튼 선택 복사, PWA 토큰/기본 포트 수정. APK `1024332` B `1.02 MB`, ZIP `237696` B, SHA-256 `61640fed595081ee6c3d88af2e2874c1bcc8f764701e080c18c9c34e6821df56` · `10fa755a08b04a1b942d44411e08b094a5163660b4a8511db531c88ae1c1ecef`.

## 변경점 (v0.1.37) — 다운로드 실패 분류 필터 칩 · 최근 실패만 [다시 다운로드] · 대기 APK 서명 키 캐시 · [기록 요약] 지우기 바로가기·성공률 추세 · 4버튼 선택 복사 · 심층 감사 (47번째 릴리스)

**다운로드 기록에 실패 분류별 필터 칩(전체 · 성공 · HTTP 403 · 시간 초과 · 체크섬 불일치 · 체크섬 파일 손상 · 저장 공간 부족, 건수 배지)이 붙고 `[다시 다운로드]`는 가장 최근 실패에만 나타나는 릴리스입니다.** 대기 APK 서명 키 지문·일치 상태는 `AppUpdater.SignerCache`(경로·크기·수정 시각 키)로 캐시하고, `[기록 요약]`에는 `[확인 기록 지우기]`·`[다운로드 기록 지우기]` 바로가기와 성공률 추세 줄이 들어갑니다. 실패 상세(재시도 가능 + 대기 파일)는 `[다시 다운로드]`·`[닫기]`·`[복사]`·`[파일 지우기]` 네 버튼을 세로 한 열로 쌓고 본문을 선택해 복사할 수 있습니다(`setTextIsSelectable`). PWA 백업 가져오기의 토큰 검증과 기본 포트 페어링 링크를 고쳤습니다. 4개 권한 · 기존 서명키(v3-only) · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.36` (`1ab585f` / 문서 `b42e56b`, `versionCode 46`, APK `1.02 MB` / `1,020,236 B`, PC 서버 ZIP `236.69 KB` / `236,685 B`, JVM 10,240체크 · Python 438테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.37"` · `versionCode="47"` · `RemoteProtocol.VERSION 0.1.37` · User-Agent `PadRemote/0.1.37`
- 서명: 기존 `padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.37 · 상세는 [docs/releases/v0.1.37.md](docs/releases/v0.1.37.md)

### 1) 다운로드 기록 실패 분류별 필터 칩 (`DownloadHistory` · `MainActivity` · `UpdateCenter` · `Lang`)

- 일곱 필터 키 `FILTER_ALL`·`FILTER_OK`·`FILTER_HTTP_403`·`FILTER_TIMEOUT`·`FILTER_CHECKSUM`·`FILTER_SHA_ASSET`·`FILTER_SPACE`, `failureClassOf(Record)`(space · sha-asset · checksum · HTTP 403 · timeout), `filter`/`countFilter`/`chipLabel`/`filterChipLabel`/`filterLabel`/`filterCount`/`filterKeyAt`/`isFilterKey`/`visibleFilters`/`effectiveFilter`/`filteredTitle`/`emptyFilterText`. 6개 언어 `update_dl_class_*` · `update_dl_filter_empty` · `update_dl_history_filtered`. 은퇴한 `failure` 필터는 `전체`로, 사라진 분류 필터는 `UpdateCenter.downloadFilter`에서 `전체`로 되돌립니다.

### 2) 최근 실패에만 `[다시 다운로드]` · 대기 APK 서명 키 캐시

- `DownloadHistory.isNewestFailure` — 가장 최근 실패에만 재시도(취소 행은 유지, 새 버전이 알려져 있을 때만). `AppUpdater.SignerCache`(matches/fingerprint/state/store/clear/cacheKey) + `UpdateCenter.pendingSignerCache` — 대기 APK의 서명 지문과 일치 상태를 한 번만 읽어 캐시하고 `pendingShaCache`와 함께 비웁니다.

### 3) `[기록 요약]` 바로가기·성공률 추세 · 4버튼 선택 복사

- `UpdateHistory.checkTrendLine` · `DownloadHistory.trendLine` → `summaryDialogBody`에 성공률 추세 줄 추가(`update_dl_trend` · `update_check_trend` · `update_trend_up`/`_down`/`_same`). `showGlassDialog` 중립 버튼 배열 오버로드와 `showUpdateSummaryDialog`의 `[확인 기록 지우기]`·`[다운로드 기록 지우기]` 바로가기(`update_summary_clear_checks` · `update_summary_clear_downloads`). 실패 상세 4버튼 세로 한 열과 `setTextIsSelectable` 본문.

### 4) 심층 감사 — 발견·수정

1. PWA 백업 가져오기가 형식이 틀린 토큰(`short` 등)을 저장하던 문제 → `isUsablePairToken`으로 거부(Android `RemoteBackup`과 동일 규칙).
2. PWA `takeTokenFromUrl`이 `location.port`가 빈 기본 포트 오리진을 8765로 저장하던 문제 → https 443 / http 80 기본 포트 사용.
3. 은퇴한 v0.1.36 `failure` 필터·사라진 분류 필터가 남아 기록을 가리던 문제 → `effectiveFilter` + 저장값 초기화.
4. `SignerCache`가 어긋난 파일·링크·디렉터리·없는 파일을 만나면 이전 지문/상태를 지움.

### 5) 이전 버전 맥락

- `v0.1.36`: 평균 속도 남은 시간(`UpdateProgress.etaSeconds`/`etaText`/`progressBody`), `[파일 지우기]` 확인 창(`deleteConfirmBody`), 기록 3건 압축·`[기록 요약]`(`recordsCompressible`/`recordsSummary`/`summaryDialogBody`), 결과별 건수(`countsLine`), 대기 APK SHA-256 캐시(`ShaMatchCache` `61721ee1cc82a001935466514272adc33cc6f2d9673ef80f8ebd2386f80932d8`), 서명 키 줄(`signerLine`), APK `1020236` B `1.02 MB`, ZIP `236685` B `96fc657cc4bc6488a6380313e122b77554eb3f496563af13b60bda5188ae401d`, 테스트 `cbe9903d5265e65bba52048a2ba5871eafe66058e3834cefc8064bc194afc1cf`.

## 변경점 (v0.1.36) — 평균 속도 남은 시간 · [파일 지우기] 확인 창 · 기록 3건 압축·[기록 요약] · 결과별 건수 요약 · 대기 APK SHA-256 캐시·서명 키 줄 · 심층 감사 (46번째 릴리스)

**진행 줄에 평균 속도 기반 남은 시간(`다운로드 중 45% · 621 KB / 1.0 MB · 남은 시간 약 3초`)이 붙고, `[파일 지우기]`는 파일 이름 · 십진 크기 · SHA-256 앞 12자 + 경고를 확인 창으로 한 번 더 묻는 릴리스입니다.** 확인 기록과 다운로드 기록이 둘 다 3건 이상이면 기록 영역을 `확인 N건(성공률 P%) · 다운로드 N건(성공률 P%)` 한 줄로 접어 `[기록 펼치기]`/`[기록 접기]`로 열고(진단 버튼은 압축 밖 유지), 통합 `[기록 요약]` 다이얼로그(`[복사]` · `[공유]` · `[닫기]`, 선택 가능 본문)를 더했습니다. 다운로드 기록에 `성공 1 · 취소 1 · 실패 1 · SHA-256 불일치 ×1` 결과별 건수 줄과 진단 보고서 `다운로드 건수:` 줄이 붙고, 대기 APK는 `ShaMatchCache`로 한 번만 해시해 기록된 SHA-256과 대조하며(NOFOLLOW), 성공 상세에 `대기 APK 서명 키 · f6f996bc…9d19d2 · 일치` 서명 키 줄이 붙습니다. 4개 권한 · 기존 서명키(v3-only) · `/api/*` 계약 · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.35` (`6181804` / 문서 `c1dd56c`, `versionCode 45`, JVM 10,128체크 · Python 427테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.36"` · `versionCode="46"` (versionCode 46) · `RemoteProtocol.VERSION 0.1.36` · User-Agent `PadRemote/0.1.36`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.36.apk` · 1020236 bytes (1020.24 KB = 1.02 MB) · SHA-256 `61721ee1cc82a001935466514272adc33cc6f2d9673ef80f8ebd2386f80932d8`
- PC 서버 zip: `PadRemote-pc-server.zip` · 236685 bytes (236.69 KB = 0.24 MB) · SHA-256 `96fc657cc4bc6488a6380313e122b77554eb3f496563af13b60bda5188ae401d`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.36

### 1) 평균 속도 기반 남은 시간 (`UpdateProgress.etaSeconds` · `etaText` · `progressBody` · `UpdateCenter.downloadProgressText`)

- `etaSeconds(done, total, elapsedMs)`: 평균 속도로 남은 초를 올림 계산. chunked · 0 B · 완료 · 1초 미만(`ETA_MIN_ELAPSED_MS = 1000`) · 1시간 초과(`ETA_MAX_SECONDS = 3600`)는 -1로 생략합니다. `etaText`는 `update_download_eta` 6개 언어(`남은 시간 약 3초`).
- `progressBody` + 6인자 `progressLine`: `45% · 621 KB / 1.0 MB · 남은 시간 약 3초`(기존 `다운로드 중 {1}` 접두어 유지). 5인자 `progressLine`은 ETA 없음, `retry > 0` 재시도 중에는 ETA 생략. `UpdateCenter.downloadStartedNanos`가 현재 시도 시작을 기억하고 0 B로 리셋될 때 재시작합니다.

### 2) `[파일 지우기]` 확인 창 (`DownloadHistory.deleteConfirmBody` · `MainActivity.confirmDeletePendingApk`)

- `deleteConfirmBody(name, sizeBytes, sha256)` = 대기 파일 요약(이름 · 십진 크기 · SHA-256 앞 12자) + `지우면 [업데이트 설치]가 사라지고 다시 내려받아야 합니다.`(`update_dl_delete_body`). 카드와 성공 상세의 `[파일 지우기]` 모두 `update_dl_delete_title` 확인 창을 먼저 띄우고 `update_dl_delete_confirm` `지우기`를 한 번 더 눌러야 실행되며, 다운로드 · 확인 중이면 창 전에 거부합니다.

### 3) 기록 3건 이상 압축 + 통합 `[기록 요약]` 다이얼로그 (`UpdateHistory` · `MainActivity`)

- 확인 기록과 다운로드 기록이 둘 다 3건 이상이면 `확인 5건(성공률 60%) · 다운로드 3건(성공률 33%)`(`update_records_summary`) 한 줄과 `[기록 펼치기]`/`[기록 접기]`만 두고, 열림 상태는 ui prefs `update_records_open`. `[진단 복사]` · `[진단 공유]` · `[기록 요약]` 버튼은 압축 밖에 유지합니다.
- `summaryDialogBody(checks, downloads)`가 확인 · 다운로드 양쪽의 성공률 · 평균 ms(`checkStatsLine`), 건수, 최신 실패(`newestFailureLabel`)를 한 화면에 모으고, `showUpdateSummaryDialog()`는 `showGlassDialog` 12인자 오버로드로 `[복사]` · `[공유]` · `[닫기]` 세로 버튼과 선택 가능한 본문(`setTextIsSelectable(true)`)을 제공합니다. `[공유]`는 `ACTION_SEND text/plain`, 실패 시 클립보드 폴백 + 정직한 토스트.

### 4) 다운로드 결과별 건수 요약 + 진단 `다운로드 건수:` (`DownloadHistory.countsLine`)

- `countsLine(records)` = `성공 1 · 취소 1 · 실패 1` + 실패 사유별 횟수(`· SHA-256 불일치 ×1, 저장 공간 부족 ×1`). 카드의 통계 줄 아래와 진단 보고서 `다운로드 건수:`(`update_diag_dl_counts`) 줄에 표시합니다. `newestFailure` · `newestFailureLabel`을 추가했습니다.

### 5) 대기 APK SHA-256 캐시 · NOFOLLOW + 성공 상세 서명 키 줄 (`AppUpdater.ShaMatchCache` · `UpdateProvider.resolveApk` · `DownloadHistory.signerLine`)

- `ShaMatchCache`(경로 · 크기 · 수정 시각 · 기대 해시 키, `hits`/`misses`)와 `fileMatchesSha256`, `sha256File`의 NOFOLLOW 스트림(`LinkOption.NOFOLLOW_LINKS` + 연 뒤 재확인). `UpdateCenter.pendingShaCache`가 `pendingApk()`에서 대기 APK를 기록된 SHA-256과 대조하고 불일치 · 다이제스트 없음이면 지우고 prefs · 캐시를 정리합니다.
- `UpdateProvider.resolveApk`가 원래 항목 `raw`의 심링크 · 특수 파일을 NOFOLLOW로 거부합니다.
- `DownloadHistory.signerLine(fingerprint, signerState)` = `대기 APK 서명 키 · f6f996bc…9d19d2 · 일치`(`update_dl_signer_line`, `update_signer_match`/`update_signer_mismatch`/`update_signer_unknown`), 7인자 `detailMessage`가 대기 파일 요약 아래에 서명 줄을 붙입니다.

### 6) 교차 패치 · 심층 감사 — 발견·수정

1. **대기 APK 바이트가 기록된 SHA-256과 대조되지 않음** (`UpdateCenter.pendingApk`): 구조 검사만 통과하면 대기 APK로 인정 → `pendingShaCache.matches(file, sha)`로 기록된 다이제스트까지 확인, 불일치면 일반 파일만 삭제 · prefs 정리(`releaseV0136Invariants`).
2. **`AppUpdater.sha256File` TOCTOU** → NOFOLLOW 스트림 + 연 뒤 `isRegularNoFollow` 재확인(`releaseV0136Invariants`).
3. **`UpdateProvider.resolveApk` 심링크 추적** → 원래 항목 `raw` NOFOLLOW 확인(소스 계약).
4. **PWA 페어링 URL의 잘못된 토큰 저장** (`pc-server/web/app.js` `takeTokenFromUrl`): `?token=`/`#token=`을 검증 없이 저장해 주소에서는 지워지고 요청은 실패 → `isUsablePairToken`일 때만 저장, 쓰지 못하는 값은 주소에서만 제거(`V0136PwaTokenUrlTests`).
5. **PWA 연결 폼 토큰 검증 부재** (`connectionTokenProblem`): `short token` 같은 값을 저장하던 문제 → 서버 규칙(16..128 URL 안전 문자, 또는 6자리 코드)으로 거부 + 안내 토스트(`V0136PwaConnectTokenTests`).
6. **PC 서버(Python) 점검**: `/api/*` 가드 · `AuthThrottle` · `PairingCodes` · `config.json` NOFOLLOW 원자 쓰기 · 요청 프레이밍 · `/setup` Host 가드 · 로그 경로 정리는 회귀 없음(신규 결함 없음).

### 7) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.36`, `AppUpdater.USER_AGENT PadRemote/0.1.36`, manifest `versionCode 46`/`versionName 0.1.36`, `padremote_core.py VERSION 0.1.36`, `sw.js` 캐시 `padremote-v0.1.36`, `APP_VERSION 0.1.36`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.36 additions`) · `docs/releases/v0.1.36.md` · 이 항목 갱신.
- 테스트: JVM 전체 통과(신규 `releaseV0136Invariants`) + Python 전체 통과(`V0136PwaTokenUrlTests` · `V0136PwaConnectTokenTests` · `V0136ReleaseDocsTests`). `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 46 / versionName 0.1.36 / 권한 4개(`CAMERA` 없음).
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true **710 ms** · tag `v0.1.36` · 실제 GitHub 302 `Location` **949자**(`release-assets.githubusercontent.com`) 통과 · `downloadBytes` 1,020,236 B **251 ms** SHA 일치 · `downloadToPartFile` attempts=1/retryCalls=0/63 이벤트/200 ms · `commitVerifiedPart` actualShaMatches=true · `ShaMatchCache` hits=1/misses=1 · ETA(`남은 시간 약 3초`)·`countsLine`·`deleteConfirmBody`·`signerLine`·`summaryDialogBody`·`다운로드 건수:` 확인 · 공개 URL 다운로드 200·1,020,236 B·0.24 s·SHA 일치·ZIP 236,685 B SHA 일치·`sha256sum -c` OK(APK·ZIP) · `releases/latest` → `v0.1.36`.

## 변경점 (v0.1.35) — 대기 APK 요약·[파일 지우기]·성공 상세 · .sha256 자산 손상 세분화 · 크기 아는 진행 십진 수신/전체 · 빈 시각 줄 차단 · 다운로드 필터/접기/공유 요약 · 심층 감사 (45번째 릴리스)

**받아 둔 업데이트 파일 요약(`받아 둔 업데이트 파일 · PadRemote-0.1.35.apk · 1.01 MB · SHA-256 cbe9903d5265…`)과 `[파일 지우기]`(다운로드 중 거부 · 심볼릭 링크는 링크만 삭제), 성공 다운로드 기록을 탭하면 여는 성공 상세 다이얼로그(`[복사]` · `[닫기]` · `[파일 지우기]`)가 붙는 릴리스입니다.** `.sha256` 체크섬 자산 자체가 손상되면 원인을 `len65` · `name` · `two` · `empty` · `format`으로 나눠 `체크섬 파일 손상 · 원인: 65자 해시`로 보여 주고, 크기를 아는 다운로드 진행도 십진 `수신 / 전체`(`45% · 621 KB / 1.4 MB`)로 표시합니다. 빈 시각 다운로드 줄은 숨기고, 다운로드 기록에 전체/성공/실패 필터 칩(통계·평균 재계산)·3건 이상 접기/펼치기·진단 공유 머리말 `최근 받기 요약`을 더했습니다. 4개 권한 · 기존 서명키(v3-only) · `/api/*` 계약 · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바 · 아코디언 헤더 전체 48/56 dp 터치(원래 `?` 토글 없음)는 그대로입니다.

- 기준: `v0.1.34` (`1c66969` / 문서 `7edd4ac`, `versionCode 44`, JVM 10,022체크 · Python 419테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.35"` · `versionCode="45"` (versionCode 45) · `RemoteProtocol.VERSION 0.1.35` · User-Agent `PadRemote/0.1.35`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.35.apk` · 1012044 bytes (1012.04 KB = 1.01 MB) · SHA-256 `cbe9903d5265e65bba52048a2ba5871eafe66058e3834cefc8064bc194afc1cf`
- PC 서버 zip: `PadRemote-pc-server.zip` · 235319 bytes (235.32 KB = 0.24 MB) · SHA-256 `8df1ace93be76697cb7c7325b0d479f7c6795f0217c5f2b5ae93987bce5b1613`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.35

### 1) 대기 APK 요약 · `[파일 지우기]` · 성공 기록 상세 다이얼로그 (`DownloadHistory.pendingSummary` · `UpdateCenter.deletePendingApk` · `AppUpdater.deletePendingUpdateFile` · `MainActivity`)

- `DownloadHistory.pendingSummary`가 `받아 둔 업데이트 파일 · PadRemote-0.1.35.apk · 1.01 MB · SHA-256 cbe9903d5265…` 요약 한 줄을 만들고(십진 크기 `AppUpdater.formatBytes`, SHA 앞 12자 `AppUpdater.shortSha`), UPDATE 카드 대기 블록에 요약 캡션과 `[파일 지우기]` 버튼(`update_dl_delete_btn` · `update_dl_delete_a11y`, 다운로드·확인 중 비활성)을 둡니다.
- 대기 APK가 있는 동안 성공 기록 행이 48 dp 터치 행(`detailOpenable(rec, hasPendingApk)` · `rowA11y`)이 되어 탭하면 `다운로드 성공 상세`(`update_dl_detail_title_ok`)를 엽니다: 시각 · 소요 ms · 결과 · 성공 · 파일 · `SHA-256 검증까지 끝난 업데이트 파일이에요.` · 대기 요약. 버튼은 `[복사]` · `[닫기]` · `[파일 지우기]` 세로 3버튼(`showGlassDialog` 9인자, alwaysColumn), 길게 누르면 같은 본문을 복사합니다(`copyDownloadDetail`).
- 실패·취소 상세에도 대기 파일이 남아 있으면 `detailMessage(rec, time, pendingName, pendingSizeBytes, pendingSha)`가 같은 요약 블록을 붙입니다.
- `UpdateCenter.deletePendingApk`는 `CANCEL_LOCK` 안에서 `DOWNLOAD.isBusy()`를 확인해 다운로드 중이면 거부(`update_dl_delete_busy_toast`), `AppUpdater.deletePendingUpdateFile`은 심볼릭 링크는 링크만 지우고(NOFOLLOW) 실제 디렉터리·특수 파일은 보존합니다. 삭제 뒤 pending/SHA pref 정리, 오래된 `PadRemote-*` 정리, 정직한 토스트(`update_dl_deleted_toast`/`update_dl_delete_failed_toast`)와 재렌더를 합니다.

### 2) `.sha256` 자산 자체 손상 원인 세분화 (`AppUpdater.parseSha256Asset` · `UpdateCenter` · `DownloadHistory`)

- `AppUpdater.ShaAsset` · `parseSha256Asset`이 기존 엄격 줄 파서를 유지한 채 손상 원인을 `len65` · `name` · `two` · `empty` · `format`으로 돌려줍니다(`parseSha256File`은 이 결과의 digest만 반환). 200으로 받아 온 `.sha256` 내용이 손상됐으면 `UpdateCenter.downloadAndVerify`가 `reasonKey=update_sha_failed`, `detail=sha-asset:<cause>`로 중단합니다(API digest만으로 조용히 넘어가지 않음).
- `DownloadHistory.shaAssetCause` · `shaAssetSummaryLine`이 `체크섬 파일 손상`(`update_dl_reason_sha_asset`) 라벨·제목·`체크섬 파일 손상 · 원인: 65자 해시`(`update_dl_detail_sha_asset`, `update_dl_sha_asset_*` 5키)·다음 행동 `update_dl_next_sha_asset`을 만들고 `[다시 다운로드]` 대상(`retryable`)을 유지합니다. 기존 `SHA-256 불일치`(`update_dl_detail_sha`)·`API 다이제스트 불일치`(`shaApiSummaryLine` · `update_dl_detail_sha_api` · `digest-disagree`) 라벨은 그대로입니다.

### 3) 크기 아는 진행 십진 수신/전체 · 빈 시각 줄 차단 · 3건 이상 접기 (`AppUpdater.progressText` · `DownloadHistory` · `AccordionPrefs`)

- `AppUpdater.progressText(done, total)`의 총량을 아는 분기가 `UpdateProgress.size`로 `50% · 500 KB / 1.0 MB`, `100% · 1.0 MB / 1.0 MB`처럼 십진 `수신 / 전체`를 병기합니다(chunked 분기는 기존 `0 B`·`621 KB`·`1.5 MB` 유지).
- `DownloadHistory.line`은 시각이 비어 있으면 `""`를 돌려줘 `· 275 ms`로 시작하는 깨진 줄을 막고, `detailA11y` · `detailRowA11y` · `rowA11y`도 빈 줄의 접근성 문구를 내지 않습니다. `wholeElapsed` 정수 리터럴 검증(=`1e3`·`1.9` 거부)은 유지합니다.
- `DownloadHistory.MIN_COLLAPSE_RECORDS = 3` · `collapsible` · `visibleRecords` · `toggleLabel` · `toggleA11y`; 열림 상태는 ui prefs `open.download_history`(`AccordionPrefs.DOWNLOAD_HISTORY`, whitelist 8키)에 보관합니다.

### 4) 다운로드 기록 필터 칩 · 진단 공유 머리말 `최근 받기 요약` (`DownloadHistory` · `UpdateCenter` · `UpdateHistory` · `MainActivity`)

- 다운로드 기록에 `전체 N · 성공 N · 실패 N` 필터 칩(`DownloadHistory.filter` · `filterChipLabel` · `countFor`, 실패는 취소 포함)을 두고 `update` prefs `download_history_filter`에 보관합니다. 선택 필터의 기록만으로 통계 한 줄(`DownloadHistory.statsLine`)을 다시 계산하고 빈 필터에는 `성공한 다운로드 기록이 없어요.`/`실패한 다운로드 기록이 없어요.`를 보여 주며 `[기록 비우기]`는 필터·접기 상태도 함께 지웁니다.
- `UpdateHistory.diagShareBody(version, report, filter, records, downloadFilter, downloadRecords)`가 머리말 끝에 `최근 받기 요약: 최근 3건 중 성공 1건 (33%) · 평균 189 ms`(`DownloadHistory.shareSummaryLine` · `update_dl_share_summary`)를 붙입니다(4인자 오버로드는 그대로 위임).

### 5) 교차 패치 · 유지 규칙

- 유지: 아코디언 헤더 전체 48/56 dp 터치(셰브런 비클릭 · 원래 `?` 토글 없음), 순수 `#FFFFFF`/`#000000` 단색 배경·0% 그라데이션, 숫자·포트 직접 편집·범위 밖 차단(`NumberRules`), 십진 `KB`/`MB`/`GB` 표기만, 불투명 알약 없는 반투명 크리스탈 유리 하단바, `DownloadHistory.detailRowA11y` · `detailMessage` · `update_dl_retry_btn` · `startRedownload` · `commitVerifiedPart` · `finishedAtMs` · `showGlassDialog` · `DOWNLOAD_HISTORY_LOCK` · `CANCEL_LOCK` · `Bearer ***` · `MinHeightRow` · `ACCESSIBILITY_LIVE_REGION_POLITE` · `announceBucket` · `tapCaption` 롱프레스 · `update_dl_copy_empty` · `update_dl_longpress_a11y` · `update_diag_dl_stats`, 실제 GitHub 302 `Location`(~950자) 통과.
- Lang 22키 추가(6개 언어): `update_dl_pending_file`, `update_dl_delete_btn`, `update_dl_delete_a11y`, `update_dl_delete_busy_toast`, `update_dl_deleted_toast`, `update_dl_delete_failed_toast`, `update_dl_detail_title_ok`, `update_dl_detail_file_label`, `update_dl_detail_ok_body`, `update_dl_open_pending_a11y`, `update_dl_reason_sha_asset`, `update_dl_detail_sha_asset`, `update_dl_next_sha_asset`, `update_dl_sha_asset_len65`, `update_dl_sha_asset_two`, `update_dl_sha_asset_name`, `update_dl_sha_asset_format`, `update_dl_sha_asset_empty`, `update_dl_filter_empty_ok`, `update_dl_filter_empty_fail`, `update_dl_toggle_a11y`, `update_dl_share_summary`.

### 6) 심층 감사 — 발견·수정

1. **빈 시각 다운로드 줄** (`DownloadHistory.line`): 시각이 비면 `· 275 ms`로 시작하는 깨진 줄 + 고아 접근성 힌트 → 빈 시각이면 `line`/`detailA11y`/`detailRowA11y`/`rowA11y`가 `""`, 카드·진단 보고서는 줄을 건너뜀(`releaseV0135Invariants`).
2. **PWA `#token=` 조각 주소창 정리** (`pc-server/web/app.js`): `parsePairingLink`는 받지만 `takeTokenFromUrl`은 `?token=`만 읽고 지워 `#token=` 링크의 토큰이 저장되지 않고 주소창·방문 기록에 남던 문제 → `location.hash`의 `#token=`도 읽어 저장·코드 라우팅 후 `window.history.replaceState(null, "", location.pathname)`으로 삭제, 쓸 수 없는 조각 토큰도 삭제(`V0135PwaFragmentTokenTests`).
3. **대기 APK 심볼릭 링크 NOFOLLOW** (`UpdateCenter.pendingMeta` · `pendingSignerFingerprint` · `signerState` · `launchInstall`): `f.isFile()`가 링크를 따라가 대상의 크기·패키지 정보·서명을 읽거나 설치 화면에 넘길 수 있던 경로 → `isSymlink` + `isRegularNoFollow` fail-closed, `pendingSizeBytes`/`deletePendingUpdateFile`도 링크 대상 미추적.
4. **성공 다운로드 상세·대기 파일 삭제 부재** → `detailOpenable(rec, hasPendingApk)` · 성공 상세 `[복사]`/`[닫기]`/`[파일 지우기]` · 카드 `[파일 지우기]`, 다운로드 중 거부.
5. **손상된 `.sha256` 자산 무시** → `parseSha256Asset` 원인 5종과 `sha-asset:<cause>` 중단 경로, 기존 엄격 파서 회귀 유지.
6. **필터·접기 상태 정리** → `clearDownloadHistory`가 필터 pref를 함께 지우고, 접을 수 없게 되면 `open.download_history` 정리.
7. **PC 서버(Python) 점검** — `/api/*` 가드 · `AuthThrottle` · `PairingCodes` · `config.json` NOFOLLOW 원자 쓰기 · 요청 프레이밍 · `/setup` Host 가드 · 로그 경로 정리는 회귀 없음(신규 결함 없음).

### 7) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.35`, `AppUpdater.USER_AGENT PadRemote/0.1.35`, manifest `versionCode 45`/`versionName 0.1.35`, `padremote_core.py VERSION 0.1.35`, `sw.js` 캐시 `padremote-v0.1.35`, `APP_VERSION 0.1.35`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.35 additions`) · `docs/releases/v0.1.35.md` · 이 항목 갱신.
- 테스트: JVM 전체 통과(신규 `releaseV0135Invariants`) + Python 전체 통과(`V0135ReleaseDocsTests` · `V0135PwaFragmentTokenTests`). `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 45 / versionName 0.1.35 / 권한 4개(`CAMERA` 없음).
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true · tag `v0.1.35` · 실제 GitHub 302 `Location` 통과 · 1,012,044 B 다운로드·SHA 일치 · `commitVerifiedPart` actualShaMatches=true · `sha-asset` 원인·`pendingSummary`·십진 수신/전체·빈 시각 줄 확인 · 공개 URL 다운로드 200·1,012,044 B·SHA 일치·`sha256sum -c` OK(APK·ZIP) · `releases/latest` → `v0.1.35`.

## 변경점 (v0.1.34) — 다운로드 통계 한 줄 · 실패·취소 행 길게 눌러 복사 · API 다이제스트 불일치 라벨 · chunked 십진 KB/MB 진행률 · 엄격 wholeElapsed · 심층 감사 (44번째 릴리스)

**다운로드 기록 제목 아래에 `최근 3건 중 성공 1건 (33%) · 평균 189 ms` 통계 한 줄이 붙고(진단 보고서에도 `다운로드 통계:` 줄), 실패·취소 다운로드 행을 길게 눌러(48 dp · TalkBack `길게 눌러 상세를 복사합니다`) 토큰을 가린 상세 본문을 바로 복사(성공/빈값/실패 토스트)하는 릴리스입니다.** 체크섬 불일치(`SHA-256 불일치`, `SHA 기대 … · 실제 …`)와 API 다이제스트 vs `.sha256` 불일치(`API 다이제스트 불일치`, `API 다이제스트 … · 체크섬 …`)를 별도 라벨로 나누고, `Content-Length` 없는 chunked 다운로드는 가짜 `0%` 대신 받은 크기를 십진 `KB`/`MB`(`UpdateProgress.size`)로 표시합니다. `DownloadHistory.wholeElapsed`는 순수 정수 리터럴만 허용(`1e3`·`1.9` 거부, 확인 기록 `ms` 경로에도 적용)하고 `UpdateProgress.announceBucket`은 오버플로 가드(0..10 / 0..64)를 유지합니다. 4개 권한 · 기존 서명키(v3-only) · `/api/*` 계약 · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바는 그대로입니다.

- 기준: `v0.1.33` (`7eaec8f` / 문서 `3fbd7ea`, `versionCode 43`, JVM 9,798체크 · Python 417테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.34"` · `versionCode="44"` (versionCode 44) · `RemoteProtocol.VERSION 0.1.34` · User-Agent `PadRemote/0.1.34`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.34.apk` · 1007948 bytes (1007.95 KB = 1.01 MB) · SHA-256 `1917668c6d0fb6e22de10aaff8d42f21768418ff0f83adae675e7162209a8547`
- PC 서버 zip: `PadRemote-pc-server.zip` · 234236 bytes (234.24 KB = 0.23 MB) · SHA-256 `99966b7a1dde83d695c5247cb35e868483e4d33d57f75da6e8ddffb8ba3deda0`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.34

### 1) 다운로드 기록 통계 한 줄 (`DownloadHistory.statsLine` · `MainActivity` · `UpdateHistory`)

- **`DownloadHistory.statsLine`**(PadCTS v1.3.16 패리티): 최근 3건(최대 `MAX_RECORDS`)에서 `최근 {1}건 중 성공 {2}건 ({3}%) · 평균 {4} ms`(`update_dl_stats`) 한 줄. 성공은 `ok`만, 평균은 정상 `ms` 기록만(없으면 `update_dl_stats_rate` 비율 문장), null 건너뜀, 빈 목록 `""`.
- **UPDATE 카드**: `다운로드 기록 (최근 N건)` 제목 바로 아래 통계 캡션(행 목록보다 먼저).
- **진단 보고서**: `UpdateHistory.diagnosticText`가 다운로드 기록 블록 뒤에 `다운로드 통계: …`(`update_diag_dl_stats`) 줄을 추가(기록 없으면 생략, `MAX_REPORT_CHARS` 상한 유지).

### 2) 실패·취소 행 길게 눌러 복사 + TalkBack (`Views.tapCaption` · `MainActivity.copyDownloadDetail` · `DownloadHistory.detailRowA11y`)

- **`Views.tapCaption` 5인자 오버로드**(PadCTS v1.3.16 · SmoothOS v0.5.4 패리티): 4인자는 `null`로 위임. 롱프레스 시 `setLongClickable(true)` + `setOnLongClickListener`, 48 dp 최소 터치·리플·포커스 유지.
- **`copyDownloadDetail`**: 다이얼로그 `[복사]`와 롱프레스 공용. 빈 본문 `update_dl_copy_empty` · 성공 `update_dl_detail_copied_toast` · 실패 `conn_copy_failed` 정직 토스트, 본문은 `DownloadHistory.detailMessage`의 토큰 가림 200자 상세.
- **TalkBack**: `detailRowA11y` = `detailA11y` + `. ` + `update_dl_longpress_a11y`(`길게 눌러 상세를 복사합니다`). 성공 행은 일반 줄.

### 3) 교차 패치 (SmoothOS v0.5.6 · PadGuard v0.3.8 · PadCTS v1.3.16)

- **digest-disagree vs sha256 mismatch**: `UpdateCenter`가 두 공개 체크섬 소스가 모두 유효하고 다를 때만 `digest-disagree`, 그 밖은 `no usable SHA-256 (missing or invalid)`로 기록. `DownloadHistory.digestDisagree`(구버전 `sources disagree` 포함) → `API 다이제스트 불일치`(`update_dl_reason_digest`) · `shaApiSummaryLine`(`update_dl_detail_sha_api` → `API 다이제스트 a1b2c3d4… · 체크섬 9f8e7d6c…`). 파일 체크섬 불일치는 기존 `SHA-256 불일치` + `SHA 기대 … · 실제 …`.
- **chunked 십진 `KB`/`MB`**: `UpdateProgress.size(long)` (`0 B` · `999 B` · `621 KB` · `1.0 MB` 승격 · `1.5 GB` · `2.0 TB` · 음수 `0 B`)를 `AppUpdater.progressText`의 총량 미정 분기가 사용, `progressLine`의 재시도 접두 유지, `0%` 없음.
- **재시도 코어 전달 점검**: `downloadToPartFile`은 모든 시도에 같은 리스너를 넘기고 재시도 시 `onProgress(0, -1)` 초기화, TalkBack 버킷은 불변 스냅샷에서 읽으므로 누락 없음 — 1,500,000 B chunked 루프백 서버로 이벤트 수·total -1·마지막 `1.5 MB`·버킷 0→1 확인.
- **`DownloadHistory.wholeElapsed`**: 순수 JSON 정수(`Long`/`Integer`/`Short`/`Byte`)만 허용, `1e3`·`1e300`·`1.9`·문자열·불리언·음수·상한 초과는 0. `UpdateHistory.parse`의 확인 기록 `ms` 경로에도 적용.
- **`UpdateProgress.announceBucket` 오버플로 가드**: `d = Math.max(0L, done)`, `p` 0..100 클램프 → 0..10 / 0..64. `Long.MAX_VALUE`/`Long.MIN_VALUE` 경계 테스트.
- 실제 GitHub 302 `Location`(~955자) 통과 유지 · 아코디언 헤더 48/56 dp 유지 · Lang 키 8개 추가(6개 언어).

### 4) 심층 감사 — 발견·수정

1. 체크섬 소스 불일치와 체크섬 파일 누락이 같은 사유 문자열 → `digest-disagree` vs `no usable SHA-256 (missing or invalid)` 분리(라벨·제목·본문·구버전 기록 테스트).
2. 확인 기록 `ms`도 `1e3`을 1000 ms로 변환 → `DownloadHistory.wholeElapsed` 공유로 수정.
3. chunked 1 MB 미만이 `0.0 MB`/`0.4 MB`로 뭉개짐 → `UpdateProgress.size` 십진 `B`/`KB`/`MB`/`GB`/`TB`와 999,500 B 승격, 루프백 스트림 검증.
4. 통계·롱프레스 복사 부재 → `statsLine`(카드·진단) + 롱프레스 즉시 복사(정직 토스트·TalkBack).
5. `announceBucket` 경계 회귀 방지 → 명시적 클램프 + 경계 테스트.
6. 접근성·i18n·십진 단위 → 360 dp × 1.15× 폭 예산(통계 줄 2줄 · 다이제스트 줄 2줄), 신규 8키 ×6개 언어, 이진 접두 단위 없음.

### 5) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.34`, `AppUpdater.USER_AGENT PadRemote/0.1.34`, manifest `versionCode 44`/`versionName 0.1.34`, `padremote_core.py VERSION 0.1.34`, `sw.js` 캐시 `padremote-v0.1.34`, `APP_VERSION 0.1.34`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.34 additions`) · `docs/releases/v0.1.34.md` · 이 항목 갱신.
- 테스트: JVM 10,022체크 (v0.1.33 9,798 → +224 · `releaseV0134Invariants`) + Python 419테스트 (+2 · `V0134ReleaseDocsTests`) 전체 통과. `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 44 / versionName 0.1.34 / 권한 4개.
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true **1,185 ms** · tag `v0.1.34` · `isNewer("0.1.33","v0.1.34")=true` · 실제 GitHub 302 `Location` **951자**(`release-assets.githubusercontent.com`) 통과 · `downloadBytes` 1,007,948 B **135 ms** SHA-256 일치 · `downloadToPartFile` attempts=1/retryCalls=0/**62** 이벤트/**138 ms** · commit dest 1,007,948 B partLeft=false actualShaMatches=true · mismatchCommit=`sha_mismatch` actualOutMatches=true · `statsLine`=`최근 3건 중 성공 1건 (33%) · 평균 189 ms` · `digestTitle`=`다운로드 실패 상세 · API 다이제스트 불일치` · `UpdateProgress.size`=`0 B`/`500 KB`/`1.0 MB`/`1.5 MB`/`1.5 GB` · `wholeElapsed` 1e3/1.9/275=`0`/`0`/`275` · `bucketMax`=`10`/`9`/`0`/`64` · `releases/latest` → `v0.1.34` · 공개 URL 다운로드 200·1,007,948 B·0.24 s·SHA 일치·`sha256sum -c` OK.

## 변경점 (v0.1.33) — 실패/취소 다운로드 상세 다이얼로그 · [다시 다운로드] · SHA 앞부분 요약 · TalkBack 진행률 버킷 · 단일 finishedAt · 심층 감사 (43번째 릴리스)

**다운로드 기록의 실패·취소 행을 탭하면(48 dp · TalkBack) 토큰을 가린 200자 사유·소요 `ms`·분류·다음 행동과 `[다시 다운로드]` 바로가기가 있는 상세 다이얼로그가 열리고, 체크섬 실패에는 기대/실제 SHA-256 앞부분 한 줄이 붙는 릴리스입니다.** 진행률은 `UpdateProgress.announceBucket`(10% / 1 MB) 버킷이 바뀔 때만 `ACCESSIBILITY_LIVE_REGION_POLITE` 라이브 리전의 `contentDescription`을 바꿔 낭독하고(초기 고정 · 유휴 시 `null` · 재시도/취소/결과 강제 낭독), 워커 종료는 단일 `finishedAtMs` 타임스탬프를 쓰며 늦은 취소는 기록을 중복시키지 않습니다. `CANCEL_LOCK` 안의 `begin()`/워커 시작과 워커 `finally`의 스레드 참조만 정리로 오래된 워커 경합을 닫았습니다. 4개 권한 · 기존 서명키(v3-only) · `/api/*` 계약 · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바는 그대로입니다.

- 기준: `v0.1.32` (`4ac7b1c` / 문서 `0a3ab51`, `versionCode 42`, JVM 9,520체크 · Python 415테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.33"` · `versionCode="43"` (versionCode 43) · `RemoteProtocol.VERSION 0.1.33` · User-Agent `PadRemote/0.1.33`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.33.apk` · 1,003,852 bytes (1,003.85 KB = 1.00 MB) · SHA-256 `0747d88fe14a9942f966165719224ce1b5437cab92a691042b89a6324f53a466`
- PC 서버 zip: `PadRemote-pc-server.zip` · 233,164 bytes (233.16 KB = 0.23 MB) · SHA-256 `238f2314e873abaf754ca53437d013177c93dd5317bc22a39d7b5dada6907c25`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.33

### 1) 실패·취소 다운로드 행 상세 다이얼로그 + [다시 다운로드] (`DownloadHistory` · `MainActivity`)

- **`DownloadHistory` 확장**(PadCTS v1.3.15/v1.3.16 · PadFont v1.3.13 패리티): `isCanceled` · `detailOpenable`(실패 + 취소 행) · `classificationLabel` · `detailTitle`(`다운로드 실패 상세 · HTTP 503` / `저장 공간 부족` / `SHA-256 불일치` / `파일 무결성 확인 실패` / `다운로드 취소 상세`) · `detailMessage(rec, timeText)`(시각 · 소요 `ms` · 결과 · 200자 토큰 가린 사유 · 분류 · SHA 요약 줄 · 다음 행동) · `detailA11y` · `nextAction` · `retryable`.
- **카드 UI**: `detailOpenable`인 다운로드 기록 행을 `Views.tapCaption`(48 dp 최소 터치 · 리플 · 포커스 · TalkBack)으로 그어 `showDownloadHistoryDetail(rec, timeText)`를 엽니다. 성공 행은 그대로 캡션입니다.
- **`showGlassDialog` 9인자 오버로드**(PadCTS v1.3.16 · SmoothOS v0.5.4 패리티): 중립 액션 `[복사]` 추가. 재시도 가능한 행은 세로 열 `[복사]` · `[닫기]` · `[다시 다운로드]`, 그 밖은 `[복사]` · `[닫기]`.
- **`[다시 다운로드]` → `startRedownload()` → `checkThenDownload()`**: `[업데이트 설치]`와 같은 재확인 → 다운로드 경로(대기 APK 바로가기는 건너뜀).
- **SHA 앞부분 요약**(SmoothOS v0.5.5 패리티): `Record.shaExpected`/`shaActual`(hex만 · 16자, JSON `shaWant`/`shaGot`) · `cleanSha` · `shaPrefix`(앞 8자 + `…`) · `shaSummaryLine`(`SHA 기대 a1b2c3d4… · 실제 9f8e7d6c…`). `AppUpdater.commitVerifiedPart` 5인자 오버로드(`actualShaOut`)로 `.part` 삭제 전 실제 SHA-256을 받고, API digest vs `.sha256` 자산 불일치 때도 두 다이제스트를 남깁니다. `update_apk_corrupt`는 `sha` 결과 코드로 기록.

### 2) TalkBack 진행률 버킷 안내 (`UpdateProgress` · `UpdateCenter` · `MainActivity`)

- **`UpdateProgress.announceBucket(done, total)`**(PadCTS v1.3.15 패리티): 알려진 총량 → 10% 단위(0..10), 미정 → 십진 1 MB 단위(0..64 상한), 음수 0. `UpdateCenter.downloadAnnounceBucket()`.
- **`ACCESSIBILITY_LIVE_REGION_POLITE` 3곳**: 진행률 캡션 · 비지 행 · 결과 콜아웃 본문. 초기 `contentDescription`은 현재 상태로 고정, 진행 캡션은 `announceUpdateProgress(false)`가 버킷 변경 시에만, 재시도(`announceUpdateProgress(true)` · `announceUpdateBusy()`)·취소(`announceUpdateBusy()`)는 강제 갱신, 유휴(`handleUpdateDownloadResult` · `render`)에는 `setContentDescription(null)` + `updateAnnounceBucket = -1`.

### 3) 교차 패치 (PadCTS v1.3.16 · PayCal v0.6.0 · SmoothOS v0.5.5)

- **단일 `finishedAtMs`**: 워커 `finally`에서 `endNanos = System.nanoTime()` · `finishedAtMs = System.currentTimeMillis()`를 각각 한 번만 읽어 취소 경과 · 소요 ms · 기록 시각에 함께 사용.
- **늦은 취소 시 중복 기록 방지**: 결과는 워커 `finally`에서 `deliver()` 전에 1회만 기록(`recordDownloadOutcome(app, ok, outFile, reasonKey, detail, elapsedMs, finishedAtMs, shaWant, shaGot)`) — 메인 스레드의 `CANCEL_TOO_LATE` 경로는 기록을 추가하지 않습니다.
- **`CANCEL_LOCK` begin/워커 경합 수정**: `DOWNLOAD.begin(cb)` + 플래그 초기화, 워커 시작(`downloadThread = self` + 시작 전 취소 self-interrupt 소비)을 같은 잠금 안에서. 워커 `finally`는 `if (downloadThread == self) downloadThread = null;`만, 취소 플래그(`cancelRequestedNanos` 포함)는 `deliver()`가 `CANCEL_LOCK` 안에서 `DOWNLOAD.complete()`와 함께 정리.
- **`Views.MinHeightRow` 48/56 dp 아코디언 헤더 전체 터치 유지** · 실제 GitHub 302 `Location`(~951자) 통과 · Lang 키 17개 추가(6개 언어).

### 4) 심층 감사 — 발견·수정

1. `begin()` 직후 취소가 플래그 초기화로 지워짐 → begin · 초기화 · 워커 시작을 `CANCEL_LOCK` 안으로.
2. 오래된 워커 `finally`가 공유 취소 플래그를 지움 → 스레드 참조만, 플래그는 `deliver()`가 정리.
3. 취소 경과·소요 ms·기록 시각이 서로 다른 클록 읽기 → 단일 `endNanos`/`finishedAtMs`.
4. `sha_mismatch`에 실제 SHA-256이 버려짐 → `commitVerifiedPart` `actualShaOut` + `shaWant`/`shaGot` 저장.
5. `update_apk_corrupt`가 일반 실패로 기록 → `sha` 결과 코드로 확인/재시도 안내.
6. `shaWant`/`shaGot` JSON 변조 방어(타입 · hex만 · 16자 상한).
7. 진행률 TalkBack 낭독 폭주 → `announceBucket` 경계 + 라이브 리전 + 강제 읽기.
8. 취소 사유 `interrupted` 노출 → `사용자가 다운로드를 취소했어요` 문장.
9. 접근성·레이아웃 예산(제목 2줄 · 버튼 라벨 · SHA 줄 · 본문 길이 · 십진 단위).

### 5) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.33`, `AppUpdater.USER_AGENT PadRemote/0.1.33`, manifest `versionCode 43`/`versionName 0.1.33`, `padremote_core.py VERSION 0.1.33`, `sw.js` 캐시 `padremote-v0.1.33`, `APP_VERSION 0.1.33`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.33 additions`) · `docs/releases/v0.1.33.md` · 이 항목. Lang 키 17개 추가(6개 언어).
- 테스트: JVM **9,798체크** (v0.1.32 9,520 → +278 · `releaseV0133Invariants`) + Python **417테스트** (+2 · `V0133ReleaseDocsTests`) 전체 통과. `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 43 / versionName 0.1.33 / 권한 4개.
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true **664 ms** · tag `v0.1.33` · `isNewer("0.1.32","0.1.33")=true` · 실제 GitHub 302 `Location` **955자**(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true` · `downloadBytes` 1,003,852 B **146 ms** SHA-256 일치 · `downloadToPartFile` attempts=1/retryCalls=0/**62** 이벤트/**151 ms** · commit dest 1,003,852 B partLeft=false actualShaMatches=true · mismatchCommit=`sha_mismatch` actualOutMatches=true · `announceBucket` known 0/5/9/10=0/5/9/10·unknown 0/1/64 · `detailTitle`=`다운로드 실패 상세 · SHA-256 불일치` · `detailMessage` SHA 요약 줄=`SHA 기대 a1b2c3d4… · 실제 9f8e7d6c…` · `DownloadHistory` shaWant/shaGot 왕복 · `releases/latest` → `v0.1.33` · 공개 URL 다운로드 200·1,003,852 B·0.43 s·SHA 일치·`sha256sum -c` OK.

## 변경점 (v0.1.32) — 진행률 불변 스냅샷 · 가로 진행 막대 · 다운로드 기록 3건 · Bearer 이중 마스킹 정규화 · 심층 감사 (42번째 릴리스)

**업데이트 다운로드가 화면 재생성 뒤에도 끊기지 않습니다 — 마지막 퍼센트와 재시도 번호를 `UpdateCenter`의 불변 스냅샷(`DownloadProgress`)에 두어 재생성된 화면이 이어 받아 표시하고, UPDATE 카드에 단색 가로 진행 막대(`Views.SolidBar`, `UpdateProgress.barState`, 0% 그라데이션 · 총량 미정 시 indeterminate · 취소/완료/실패 시 숨김)를 그리는 릴리스입니다.** 최근 다운로드 결과(성공·취소·실패 — 시각·소요 `ms`·파일·사유, 취소는 취소 소요 ms) 3건을 `DownloadHistory`에 구조화해 카드의 `다운로드 기록 (최근 3건)` 줄 · 개수 확인 `[기록 비우기]` · 진단 보고서/공유 블록으로 보여 주며, `Authorization: Bearer ghp_…`가 `Bearer ******`로 이중 마스킹되던 것을 `Bearer ***`로 정규화합니다. 4개 권한 · 기존 서명키(v3-only) · `/api/*` 계약 · 순수 `#FFFFFF`/`#000000` 단색 배경 · 불투명 알약 없는 반투명 크리스탈 유리 하단바는 그대로입니다.

- 기준: `v0.1.31` (`c611d48` / 문서 `c57301c`, `versionCode 41`, JVM 9,231체크 · Python 412테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.32"` · `versionCode="42"` (versionCode 42) · `RemoteProtocol.VERSION 0.1.32` · User-Agent `PadRemote/0.1.32`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.32.apk` · 999,756 bytes (999.76 KB = 1.00 MB) · SHA-256 `a280fc185be1a896cc34c0994888f558fb9c239559ac6fe7d2b372222c055dc`
- PC 서버 zip: `PadRemote-pc-server.zip` · 233,101 bytes (233.10 KB = 0.23 MB) · SHA-256 `fcadfb531685d9db984eb0cb3b342af1b43503b2ca738576088389df90725588`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.32

### 1) 진행률 불변 스냅샷 · 가로 진행 막대 (`UpdateProgress` · `UpdateCenter` · `Views` · `MainActivity`)

- **`UpdateCenter.DownloadProgress` 불변 스냅샷**: `done` · `total` · `retry` · `retryMax`을 하나의 불변 객체로 묶어 `volatile` 참조를 교체합니다(`resetDownloadProgress` · `noteDownloadProgress` · `noteDownloadRetry` · `downloadProgressText` · `downloadProgressBarState` · `setDownloadProgressCallbacks`). 워커가 진행/재시도를 기록하고 화면이 재생성되면 `adoptDownload` 뒤 새 화면이 리스너를 다시 등록하고 스냅샷을 복원해 진행률·재시도 번호를 이어 표시합니다.
- **`UpdateProgress` 순수 Java**: `BAR_INDETERMINATE = -1` · `BAR_HIDDEN = -2` · `isDeterminate` · `percent` · `barState(active, canceling, done, total)` · `progressLine(canceling, retry, totalRetries, done, total)`(취소 중 `취소하는 중…`, 재시도 `다시 시도 r/n · `, 십진 MB) · `elapsedMs`(단조 시계, 1 ms 올림, 600,000 ms 상한, 랩어라운드 안전).
- **`Views.SolidBar`**: 8 dp(`UPDATE_BAR_DP`) 둥근 막대 — `op_slider_track` 트랙 + `op_primary` 채움 단색 두 개뿐(0% 그라데이션, `Gradient`/`Shader` 없음), level 0..10000. UPDATE 카드가 `barState`대로 확정 0..100 / indeterminate / 미표시(취소·완료·실패)를 그리고 `applyUpdateProgressBar()`로 제자리 갱신, `IMPORTANT_FOR_ACCESSIBILITY_NO`.

### 2) 다운로드 기록 3건 (`DownloadHistory` · `UpdateCenter` · `UpdateHistory` · `MainActivity`)

- **`DownloadHistory`**: `MAX_RECORDS = 3` · `MAX_RAW_CHARS = 4096` · `MAX_FILE_CHARS = 80` · `MAX_DETAIL_CHARS = 200` · `MAX_ELAPSED_MS = 600,000` · `MAX_TIME_MS = UpdateHistory.MAX_AT_MS`. `Record`(result `ok`/`canceled`/`space`/`sha`/`failed` · atMs · elapsedMs · file · detail), `resultCode`, `append`(최신 3건 압축 JSON, 0이면 `ms` 생략, 4096자 초과 시 오래된 기록부터 제거), `parse`(비배열·타입 오류·소수/먼 미래 at·잘못된 ms 방어), `line`(`성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.32.apk` / `취소 · 12-29 21:40 · 124 ms` / `실패 · … · 저장 공간 부족` / `실패 · … · HTTP 503`), `reportLines`.
- **`UpdateCenter`**: `KEY_DOWNLOAD_HISTORY = "download_history"`, `downloadHistory`, `clearDownloadHistory`, `recordDownloadOutcome`(워커에서 `deliver()` 전에 1회 기록). 워커 append와 clear 모두 `DOWNLOAD_HISTORY_LOCK`으로 직렬화. 취소 기록의 `elapsedMs`는 취소 탭 → 워커 중지의 단조 시계 소요 ms, 성공·실패는 전체 다운로드 시간.
- **`UpdateHistory.lastDownloadLine`** + **`diagnosticText` 7인자**(`다운로드 기록 (최근 N건):` 블록, null/빈 목록이면 6인자와 동일). `MainActivity.updateDiagnosticText`가 다운로드 기록을 넘겨 [진단 복사]/[진단 공유] 본문에 포함.
- **UPDATE 카드 UI**: `다운로드 기록 (최근 3건)` 캡션 + `• ` 줄 + `[기록 비우기]`(개수 확인 공용 `showGlassDialog`, `update_dl_history_clear_a11y`, `다운로드 기록을 비웠어요`). 받아 둔 APK·확인 기록은 그대로.

### 3) 교차 패치 (PadCTS v1.3.14 · PadGuard v0.3.7 · PayCal v0.5.9 · SmoothOS v0.5.4)

- **`UpdateHistory.maskTokens` 이중 마스킹 정규화**: `Authorization: Bearer ghp_…` → `Bearer ******`를 `Authorization: Bearer ***` / `Bearer ***` 하나로 정규화(멱등, `github_pat_`·Proxy-Authorization 포함).
- **`Views.MinHeightRow` 48/56 dp 아코디언 헤더 전체 터치 유지** · 실제 GitHub 302 `Location`(~951자) `isAllowedDownloadUrl`·`DOWNLOAD_URL_MAX = 2048` 통과 유지.
- Lang 키 10개 추가(6개 언어): `update_download_retry_prefix`, `update_last_dl_ok`, `update_last_dl_canceled`, `update_last_dl_space`, `update_last_dl_failed`, `update_dl_history_title`, `update_dl_history_clear_a11y`, `update_dl_history_clear_title`, `update_dl_history_clear_body`, `update_dl_history_cleared_toast`.

### 4) 심층 감사 — 발견·수정

1. **취소 소요 ms를 결과 게시(`deliver`) 뒤에 기록하던 경합** (`UpdateCenter`) → 취소 경과·다운로드 기록·스냅샷 초기화를 `deliver()` 전에 수행.
2. **취소 요청과 완료 경합으로 `downloadCanceling`이 남음** (`cancelDownload` · `deliver`) → `CANCEL_LOCK` 안에서 재확인(`cancelLocked`) · 같은 잠금에서 플래그 정리 + `DOWNLOAD.complete()`.
3. **다운로드 기록 read-modify-write 경합** → `DOWNLOAD_HISTORY_LOCK`(append·clear).
4. **재생성 뒤 진행률·재시도 콜백 단절** → 불변 스냅샷 + `setDownloadProgressCallbacks` 재등록 + `activeProgress`/`activeRetry` 전달.
5. **`Bearer ******` 이중 마스킹** → `AUTH_HEADER`·`BEARER` 정규화.
6. **다운로드 기록 JSON 변조 방어** → 타입/범위/길이 거부, 80/200자 서로게이트 안전, 저장·읽기 양쪽 토큰 마스킹.
7. **진행률 문구·경과 계산** → 재시도 번호 보정, 바이트 0일 때 빈 문자열, `elapsedMs` 1 ms 올림·상한·랩어라운드.
8. **접근성·레이아웃 예산** → 막대 TalkBack 제외 · 개수 TalkBack · 360 dp × 1.15× 예산 · 십진 단위만.
9. **값 갱신 가드** → `BAR_HIDDEN`이면 `GONE`, indeterminate 전환 시에만 `setIndeterminate`, 같으면 `setProgress` 생략, 큐 거부 시 스냅샷·콜백 초기화.

### 5) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.32`, `AppUpdater.USER_AGENT PadRemote/0.1.32`, manifest `versionCode 42`/`versionName 0.1.32`, `padremote_core.py VERSION 0.1.32`, `sw.js` 캐시 `padremote-v0.1.32`, `APP_VERSION 0.1.32`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.32 additions`) · `docs/releases/v0.1.32.md` · 이 항목. 신규 소스 `UpdateProgress.java` · `DownloadHistory.java`.
- 테스트: JVM **9,520체크**(v0.1.31 9,231 대비 ++289) + Python **415테스트**(v0.1.31 412 대비 ++3) 전체 통과. `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 42 / versionName 0.1.32 / 권한 4개.
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true 489 ms · tag `v0.1.32` · `isNewer("0.1.31","0.1.32")=true` · 실제 GitHub 302 `Location` **951자**(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true` · `downloadBytes` 999,756 B 139 ms SHA-256 일치 · `downloadToPartFile` attempts=1/retryCalls=0/62 이벤트/150 ms · commit dest 999,756 B partLeft=false · `barState` 44/-1/-2/-2 · download line `실패 · 12-29 21:40 · 1,003 ms · HTTP 503`/`성공 · 12-29 21:40 · 275 ms · PadRemote-0.1.32.apk` · `Bearer ***` 정규화 · `releases/latest` → `v0.1.32`. 커밋 `4ac7b1c`, annotated tag `v0.1.32`(`4d0e7fa`).

## 변경점 (v0.1.31) — 확인 기록 접기/펼치기 · 실패 상세 다이얼로그 · 취소 중 상태 동결 · 아코디언 헤더 전체 터치 · 교차 패치 · 심층 감사 (41번째 릴리스)

**확인 기록이 3건 이상이면 최신 1건만 보이고 `[자세히 보기]`/`[접기]`로 펼치며(공유 `ui` prefs `open.update_history` · `AccordionPrefs`, 재시작 보존), 실패 줄을 탭하면 토큰을 가린 원문 400자 사유·소요 `ms`·분류·다음 행동과 `[복사]`/`[닫기]`가 있는 공용 다이얼로그를 여는 릴리스입니다.** `[다운로드 취소]`를 누르면 결과가 올 때까지 `취소하는 중…`으로 동결되고(늦은 진행률/재시도 콜백 무시, 재생성 시 복원), 취소가 늦으면 설치 화면을 자동으로 열지 않습니다. 아코디언 헤더는 셰브론·그 주변/하단까지 헤더 행 전체(48/56 dp)를 탭하면 펼쳐집니다. 4개 권한·기존 서명키(v3-only)·`/api/*` 계약·순수 `#FFFFFF`/`#000000` 단색 배경·불투명 알약 없는 반투명 크리스탈 유리 하단바는 그대로입니다.

- 기준: `v0.1.30` (`d35340e` / 문서 `7afbb07`, `versionCode 40`, JVM 8,969체크 · Python 408테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.31"` · `versionCode="41"` (versionCode 41) · `RemoteProtocol.VERSION 0.1.31` · User-Agent `PadRemote/0.1.31`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.31.apk` · 991,564 bytes (991.56 KB = 0.99 MB) · SHA-256 `4ab003ac4004d7226ad53f5d306f949d014929221419dbad10dd8b81ac8c819e`
- PC 서버 zip: `PadRemote-pc-server.zip` · 232,000 bytes (232.00 KB = 0.23 MB) · SHA-256 `0a7349bc170f25804f6981bc925eb5dfac731c1fc81954291149d737f825a3d8`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.31

### 1) 확인 기록 접기/펼치기 + 실패 상세 다이얼로그 (`UpdateHistory` · `Views` · `MainActivity`)

- **`MAX_DETAIL_CHARS = 400` · `Record.detail`**: 카드용 120자 `error`와 별개로 토큰을 가린 원문 사유를 400자까지 보관(JSON `"detail"`, 카드 상한을 넘을 때만 저장). 옛 기록·타입 오류는 `error`로 대체, 성공 기록은 빈 문자열. `MAX_RAW_CHARS` 4,096 → 8,192.
- **`sanitizeDetail`**: clean → mask → clip(400자, 서로게이트 안전, `…`). 120자 뒤 토큰도 가려집니다.
- **`MIN_COLLAPSE_RECORDS = 3` · `collapsible` · `visibleRecords` · `toggleLabel` · `toggleA11y`**: 접힘 = 최신 1건, 펼침 = 전체(최대 5건), 토글 `자세히 보기`/`접기`, TalkBack `확인 기록 5건 자세히 보기`. 필터로 2건 이하면 토글 없이 전체 표시.
- **`detailTitle` · `detailMessage` · `detailA11y` · `detailCopyLabel` · `detailCloseLabel` · `detailCopiedToast`**: 공용 `showGlassDialog` 제목 `확인 실패 상세 · <분류>`, 본문 `시각 · … · 2,500 ms` / `결과 · 실패` / `오류 사유`(토큰 가린 400자) / `분류` / `다음 행동`(오프라인·HTTP 403·시간 초과만), `[복사]` → `실패 상세를 복사했어요`, `[닫기]`. 실패 줄 TalkBack `탭하여 오류 사유(와 다음 행동)를 자세히 봅니다`.
- **`Views.tapCaption`**: 실패 기록 한 줄(48 dp 최소 터치, 리플, 포커스, TalkBack 설명, 자유 줄바꿈).
- **`AccordionPrefs.UPDATE_HISTORY = "update_history"` · `openPref`**: 허용 목록 7키. 접힘 상태는 `ui` prefs `open.update_history`, 3건 미만 또는 `[기록 비우기]` 시 삭제. 인라인 상세 펼침 `update_history_open`은 `LEGACY_TOGGLE_KEYS`로 정리.
- **`MainActivity`**: 기록 줄은 `UpdateHistory.line(rec, recTime)`, 실패 줄 `Views.tapCaption` → `showHistoryDetail`, 토글 버튼은 별도 `Views.actions` 줄.

### 2) 취소 중 상태 동결 · 늦은 취소 설치 미오픈 · 단조 시계 스로틀 (`UpdateCenter` · `MainActivity` · `UpdateHistory`)

- **`cancelLine()`** = `취소하는 중…` · **`cancelOutcome`** `CANCEL_NONE`/`CANCEL_DONE`/`CANCEL_TOO_LATE` · **`cancelDoneLine(ms)`** `업데이트 다운로드를 취소했어요 (124 ms)` · **`cancelTooLateLine()`** · **`cancelElapsedText(ms)`** `124ms` · `elapsedSince` · `cleanCancelMs`(1시간 상한).
- **`UpdateCenter`**: `downloadCanceling`, `cancelRequestedNanos`, `recordCancelElapsed`, `lastCancelMs`, `KEY_LAST_CANCEL_MS = "last_cancel_ms"`. `cancelDownload()` → `boolean`(결과 전달 중이면 false). 워커 `finally`가 취소 소요 ms 기록 + 소유 스레드일 때만 플래그 초기화. 새 다운로드/`NET.execute` 실패에서 초기화.
- **`MainActivity`**: `updateCancelRequested` — 취소 중 busy 행·버튼 `취소하는 중…`, 버튼 비활성·alpha 0.45, TalkBack `업데이트 다운로드 취소하는 중`, 진행률 캡션 미표시, 늦은 진행률/`다시 시도 1/2` 콜백 무시, 재생성 시 `isDownloadCancelling()` 복원, 거절된 취소 플래그 되돌림, `CANCEL_TOO_LATE`는 설치 화면 미오픈.
- **진행률 스로틀**: `System.currentTimeMillis()` → `System.nanoTime()`(150 ms = `150000000L` ns), 최종 바이트(100%)는 항상 전달.
- **진단**: `diagnosticText(..., cancelElapsed)` 6인자 오버로드 → `다운로드 취소: 124ms` 줄(빈 값이면 5인자와 동일).

### 3) 교차 패치 (PadCTS v1.3.13 · PayCal v0.5.8 · PadFont v1.3.10 · NextStop v0.1.32 · PadGuard v0.3.5)

- **`AUTH_HEADER` `{1,}`**: `X-Api-Key: ab`·`X-Auth-Token: z`·`Authorization: q` 같은 4자 미만 헤더 값도 `***`로 가림(멱등, `sp`/`sv` 보존).
- **빈 기록 렌더 필터 보존**: `buildUpdateCard`의 `clearHistoryFilter` 호출 제거 — 명시적 `[기록 비우기]`만 전체로 되돌립니다.
- **`AppUpdater.isSymlink` fail-closed**: 예외 시 `true`(링크 간주). `isSymlink(null)`은 `false`.
- **`.part` 정리·pending prefs 가드 재확인**(기존 테스트 통과).

### 4) 사용자 즉시 UI 수정 — 아코디언/섹션 헤더 전체 행 터치 (`Views` · `MainActivity`)

- **`Views.MinHeightRow`**: `onMeasure`가 최소 높이(48 dp / 56 dp)를 보장 — 제목 한 줄 높이로 줄어 셰브론 아래가 행 바깥이 되던 문제 수정.
- **`Views.disclosure`**: 행 = `MinHeightRow(c, UiSpec.TOUCH_MIN)`, `row.setClickable(true)` + `row.setOnClickListener(...)`, 라벨/셰브론 `setClickable(false)`·`setFocusable(false)`(셰브론 `IMPORTANT_FOR_ACCESSIBILITY_NO`), 좌우 8 dp 패딩.
- **`settingsGroupCard`**: 행 = `new Views.MinHeightRow(this, UiScale.ACCORDION_ROW_MIN_DP)`(56 dp), 제목·상태·`▸/▾` 큐 모두 non-clickable, 행 단일 리스너 `toggleSettingsGroup(id)`.
- **맨 글자 `?` 도움말 토글**: PadRemote에는 `?` 글자 토글이 원래 없음(벡터 셰브론 `op_ic_expand_more`와 `▸/▾`뿐) — 교체 대상 없음, 공용 원형 `ⓘ` 벡터 `op_ic_info`는 정보 콜아웃에 유지. PWA `<summary>`는 이미 전체 너비 flex·`min-height: 48px`.

### 5) 심층 감사 — 발견·수정

1. **4자 미만 헤더 토큰 마스킹 누락** (`UpdateHistory.AUTH_HEADER`) → `{1,}`.
2. **취소 뒤 진행률·재시도 콜백이 `취소하는 중…`을 덮음** (`MainActivity`) → 취소 중 콜백 무시·재렌더 고정.
3. **늦은 취소인데 자동 설치 화면이 열림** (`MainActivity.handleUpdateDownloadResult`) → `CANCEL_TOO_LATE`는 설치 화면 미오픈.
4. **재생성 시 취소 중 상태 상실** (`MainActivity.onCreate`·`UpdateCenter`) → `isDownloadCancelling()` 복원.
5. **빈 기록 렌더가 기억한 필터를 지움** (`MainActivity.buildUpdateCard`) → 필터 보존.
6. **벽시계 진행 스로틀** (`UpdateCenter`) → `System.nanoTime()`.
7. **`AppUpdater.isSymlink` fail-open** → fail-closed(NUL 경로로 실제 예외 경로 테스트).
8. **셰브론 아래/주변 터치 무반응** (`Views.disclosure`·`settingsGroupCard`) → `MinHeightRow` + non-clickable 자식 + 행 단일 리스너.
9. **취소 중 TalkBack 설명** → `업데이트 다운로드 취소하는 중`.
10. **접근성 예산**: `[자세히 보기]`/`[접기]` 360 dp 전체 버튼 1.15× 한 줄(최악 182 dp), 상세 본문 400자에서도 16줄·700자 이내.

### 6) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.31`, `AppUpdater.USER_AGENT PadRemote/0.1.31`, manifest `versionCode 41`/`versionName 0.1.31`, `padremote_core.py VERSION 0.1.31`, `sw.js` 캐시 `padremote-v0.1.31`, `APP_VERSION 0.1.31`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`(`## v0.1.31 additions`) · `docs/releases/v0.1.31.md` · 이 항목. Lang 키 22개 추가(6개 언어).
- 테스트: JVM **9,231체크**(v0.1.30 8,969 대비 +262) + Python **전체 통과**. `apksigner verify`: v3-only(인증서 SHA-256 `f6f996…19d2`), `zipalign -c 4` OK, `aapt dump badging`: versionCode 41 / versionName 0.1.31 / 권한 4개.
- 라이브 `AppUpdater`(실제 GitHub): `fetchLatest()` ok=true 772 ms · tag `v0.1.31` · `isNewer("0.1.30","0.1.31")=true` · 실제 GitHub 302 `Location` **951자**(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true` · `downloadBytes` 991,564 B 151 ms SHA-256 일치 · `downloadToPartFile` attempts=1/retryCalls=0/61 이벤트/136 ms · commit dest 991,564 B partLeft=false · `releases/latest` → `v0.1.31`. 커밋 `c611d48`, annotated tag `v0.1.31`(`d499b84`).

## 변경점 (v0.1.30) — 진단 공유 템플릿 통일 · 심링크 안전 `.part` 정리 · Error `finally` · pending prefs 가드 · 취소 유지 · PWA `?token=` 제거 · 심층 감사 (40번째 릴리스)

**`[진단 공유]`를 PadCTS v1.3.12 · PayCal v0.5.7와 같은 템플릿으로 통일해 제목 `PadRemote v0.1.30 진단`과 머리말 한 줄(버전 · `필터 선택: 전체 5` · 요약)을 붙이고, 공유 앱이 없으면 클립보드로 복사한 뒤 정확히 `공유 앱이 없어 복사했습니다`(6개 언어)를 안내하는 릴리스입니다.** `.part` 정리는 캐시 디렉터리 심링크를 거부하고 `NOFOLLOW_LINKS`·일반 파일만 삭제하며 무관한 `*.part`를 보존하고, `Error`(OOM 등)에도 `finally`로 `.part`를 남기지 않습니다. 검증된 다운로드 뒤 pending prefs 쓰기는 `RuntimeException` 가드로 분리했고, 워커 스레드가 시작하기 전 누른 `[다운로드 취소]`를 기억해 self-interrupt로 적용합니다. 심층 감사에서 PWA가 `?token=`(토큰·6자리 코드)을 주소창·브라우저 기록에서 지우지 못하던 버그(로컬 클립보드 기록 배열 `var history`가 전역 `history`를 가려 `history.replaceState`가 예외를 던지고 `try/catch`에 삼켜짐 → `window.history.replaceState`로 수정)를 고쳤습니다. 4개 권한·기존 서명키(v3-only)·`/api/*` 계약·순수 `#FFFFFF`/`#000000` 단색 배경·불투명 알약 없는 반투명 크리스탈 유리 하단바는 그대로입니다.

- 기준: `v0.1.29` (`d3e9b87` / 문서 `2363935`, `versionCode 39`, JVM 8,879체크 · Python 404테스트) 위에 그대로 덮어쓰기 업데이트됩니다.
- 버전: `versionName="0.1.30"` · `versionCode="40"` (versionCode 40) · `RemoteProtocol.VERSION 0.1.30` · User-Agent `PadRemote/0.1.30`
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` (RSA 2048, v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`)
- 권한: 정확히 4개(`INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `REQUEST_INSTALL_PACKAGES`) — 추가 0, `CAMERA` 없음
- APK: `PadRemote-0.1.30.apk` · 987,468 bytes (987.47 KB = 0.99 MB) · SHA-256 `5c71c087321516189f9c38b1b243a91b772119e55a1fc58adbede7f66ac93b81`
- PC 서버 zip: `PadRemote-pc-server.zip` · 230,320 bytes (230.32 KB = 0.23 MB) · SHA-256 `1d57dd5fa9a5352cebaadb97ab13571f0e15c4ddb8881c018ffa9858ed2a83d6`
- 릴리스: https://github.com/WaraGe/PadRemote/releases/tag/v0.1.30

### 1) `[진단 공유]` 템플릿 통일 (PadCTS v1.3.12 · PayCal v0.5.7 패리티)

- **`UpdateHistory.filterStateLine(filter, records)`**: 지금 선택된 필터 칩과 건수 한 줄 — `필터 선택: 전체 5` · `필터 선택: 성공 3` · `필터 선택: 실패 2`(6개 언어 `update_filter_state`). 기록이 없거나 전부 null이면 `""`. 보고서 자체는 필터와 무관하게 전체 기록을 담고 이 줄은 선택 상태만 알립니다. 알 수 없는/`null` 필터는 `전체`로 정규화합니다.
- **`UpdateHistory.diagShareSubject(version)`**: 공유 제목(`EXTRA_SUBJECT`) — `PadRemote v0.1.30 진단`(6개 언어 `update_diag_subject`). 버전은 `cleanLine`으로 한 줄 정리 후 24자 상한(서로게이트 안전), 비면 `?`.
- **`UpdateHistory.diagShareBody(version, report, filter, records)`**: 마스킹된 보고서 위에 머리말 한 줄(`PadRemote v0.1.30 업데이트 진단 · 필터 선택: … · 성공 N · 실패 N …`)을 붙인 공유 본문. 보고서가 비면 `""`(빈 공유를 열지 않음), 기록이 없으면 필터·요약 조각을 빼고 머리말만 남깁니다. `[진단 복사]`는 기존처럼 맨 보고서를 복사합니다.
- **`UpdateHistory.shareFallbackMessage(copied)`**: 공유 시트를 열지 못해 클립보드로 대신했을 때의 안내 — 복사 성공 시 정확히 **`공유 앱이 없어 복사했습니다`**, 실패 시 `공유 앱이 없고 진단 정보도 복사하지 못했습니다`(6개 언어 `share_no_app_copied` · `share_unavailable_failed`).
- **`MainActivity.shareUpdateDiagnostics`**: `UpdateCenter.currentVersion` · `historyFilter` · `checkHistory`로 제목·본문을 만들어 `ACTION_SEND`(`EXTRA_SUBJECT`·`EXTRA_TEXT`)로 보내고, `RuntimeException`이면 본문을 클립보드에 복사한 뒤 `shareFallbackMessage(copied)` 토스트. 새 권한 없음.
- **6개 언어 키 5개 추가**: `update_diag_subject` · `update_diag_header` · `update_filter_state` · `share_no_app_copied` · `share_unavailable_failed`(한국어·English·简体中文·繁體中文·日本語·ไทย). 제목은 360 dp에서 6개 언어 모두 들어갑니다(최악 폭 예산 테스트).

### 2) 심링크 안전 `.part` 정리 + 예외 안전성 (PadCTS v1.3.12 · NextStop v0.1.31 패리티)

- **캐시 디렉터리 심링크 거부**: `AppUpdater.storeVerifiedApk`는 `updatesDirSafe(dir)`로 디렉터리 자체·부모·canonical 경로를 확인해 링크면 `unsafe updates dir`로 거부하고 아무것도 쓰지 않습니다. 링크된 `.part`는 링크 자체를 지운 뒤 새 일반 파일로 쓰며(대상 파일 내용 불변), 링크 `.part`에 `FileOutputStream`으로 쓰지 않습니다.
- **`NOFOLLOW_LINKS` / 일반 파일만 삭제**: `.part` 삭제는 모두 `AppUpdater.deletePartFileQuietly` 한 곳으로 통일했습니다(`isSymlink`·`isRegularNoFollow` 확인 후 삭제, 디렉터리·심링크·특수 파일 보존). `commitVerifiedPart`의 기존 `deleteQuietly`는 제거(DELETE `deleteQuietly` 0회), `storeVerifiedApk`의 `tmp.delete()`도 모두 `deletePartFileQuietly`로 교체, 정리 루프(`storeVerifiedApk` · `commitVerifiedPart` · `cleanupStaleApks`)는 `f.isFile()` 대신 `isRegularNoFollow(f)`를 씁니다.
- **무관한 `*.part` 보존**: 정리 범위는 `PadRemote-*.apk` · `PadRemote-*.apk.part` · `PadRemote-*.apk.idsig`만이며 다른 앱·다른 이름의 `*.part`(예: `other-app.part`)는 보존하고, 신선한 `PadRemote-*.apk.part`도 6시간 이전 고아일 때만 삭제합니다.
- **`Error`(OOM 등)에도 `.part` 미잔존(`finally`)**: `AppUpdater.downloadAttempt`는 `boolean keepPart = false;`를 두고 **성공 반환 직전에만** `keepPart = true;`를 세운 뒤 `finally`에서 `if (!keepPart) deletePartFileQuietly(partFile);`로 모든 비성공 경로(IOException · RuntimeException · **Error**)의 `.part`를 정리합니다. `storeVerifiedApk`의 쓰기/싱크/이름 변경 실패도 `RuntimeException | Error`에서 `deletePartFileQuietly(tmp)` — OOM 주입 테스트로 `.part`·대상 파일 미잔존 확인.
- **검증된 다운로드 뒤 pending prefs 쓰기 예외 분리**: `UpdateCenter.downloadAndVerify`가 `commitVerifiedPart` 성공 뒤 수행하는 `KEY_PENDING_APK`·`KEY_PENDING_SHA`·`KEY_SHA_OPEN` 쓰기를 `try { … } catch (RuntimeException ignored) {}`로 감쌌습니다. 이미 커밋된 APK가 손상된 prefs 저장소 예외 때문에 다운로드 실패로 보고되던 문제를 막고 `ok = true`는 밖에서 유지합니다.
- **미커밋 `.part` `finally` 정리**: 다운로드 성공 뒤 구조 검사·`commitVerifiedPart`·예외 중 하나라도 커밋으로 이어지지 않으면 `finally`의 `if (!committed) AppUpdater.deletePartFileQuietly(partFile);`가 일반 `.part`만 정리합니다. 원시 `partFile.delete()` 제거.
- **진행률 용량 표기 십진 재확인**: `AppUpdater.formatBytes(1,000,000 B) = 1.00 MB`, `formatBytes(1,500,000 B) = 1.50 MB`, `progressText(500,000 / 1,000,000) = 50% · 0.5 / 1.0 MB`, `progressText(1,000,000 / 1,000,000) = 100% · 1.0 / 1.0 MB`(1,048,576 나눗셈 없음, `MiB`/`KiB`/`GiB` 문자열 0개)을 테스트로 고정했습니다.

### 3) 심층 감사 — 발견·수정 (파일 / 원인 / 영향 / 테스트)

1. **PWA가 `?token=`(페어링 토큰·6자리 코드)을 URL에서 지우지 못했음** (`pc-server/web/app.js` `takeTokenFromUrl`): 같은 IIFE 스코프에 클립보드 기록 배열 `var history = loadJSON("history", [])`가 있어 전역 `history`(History)를 가렸고 `history.replaceState(...)`는 TypeError를 던져 바깥 `try/catch`에 조용히 삼켜졌습니다 → 토큰이 주소창·브라우저 기록·스크린샷에 남고 그 URL을 다시 열면 재수입되는 정보 노출. `window.history.replaceState(null, "", location.pathname)`로 두 곳 수정(함수 존재 가드 포함). 테스트: quickjs로 토큰 URL·6자리 코드 URL 각각 `__replaceStateCalls == ["/"]`, 저장된 `conn.token` 규칙, 클립보드 기록 배열은 그대로 동작, 소스 계약(`window.history` 2회·맨 `history.replaceState(` 0회).
2. **워커 스레드 시작 전 `[다운로드 취소]`가 유실됨** (`UpdateCenter.cancelDownload` / `downloadAndVerify`): `downloadThread`는 워커가 막 시작할 때 설정되므로 풀이 바쁜 사이 누른 취소는 `null` 인터럽트로 아무 일도 없고 다운로드가 그대로 진행됐습니다 → `downloadCancelRequested` 플래그를 두고 `cancelDownload()`가 `DOWNLOAD.isBusy()`일 때 세팅, 워커 시작 시 `if (downloadCancelRequested) Thread.currentThread().interrupt();`, 새 다운로드 시작·워커 `finally`(자기가 슬롯 소유자일 때만)·`NET.execute` 실패에서 초기화. 테스트: 소스 계약(플래그 1곳 세팅·3곳 리셋 + self-interrupt 줄).
3. **검증된 다운로드 뒤 prefs 예외가 성공을 실패로 바꿈** (`UpdateCenter.downloadAndVerify`): `prefs(app).edit()…apply()`가 손상된 prefs에서 `RuntimeException`을 던지면 `catch (Throwable)`가 `update_download_failed`로 덮어썼습니다 → 별도 `try/catch (RuntimeException ignored)`로 분리(섹션 2). 테스트: 소스 계약(`ok = true;`가 가드 밖).
4. **`commitVerifiedPart`·`storeVerifiedApk`가 `.part`를 `deleteQuietly`/`tmp.delete()`로 지움** (`AppUpdater`): `deleteQuietly(tmp)`는 경로가 심링크/디렉터리로 바뀐 TOCTOU에서 대상을 지울 수 있었고 `tmp.delete()`도 같은 규칙 밖이었습니다 → `deletePartFileQuietly` 하나로 통일(일반 파일만). 테스트: 일반 `.part` 실패 삭제·링크 `.part` `unsafe_part` 보존·링크 대상 보존·`deleteQuietly(` 0회.
5. **`downloadAttempt`의 쓰기 도중 `Error`(OOM)가 `.part`를 남김** (`AppUpdater.downloadAttempt`): `catch (Exception)`만 정리하고 `finally`가 없어 바깥 `downloadToPartFile`의 `catch (Error)`에만 의존했습니다 → `keepPart` + `finally`로 자기 정리. 테스트: 소스 계약(`keepPart = true;` 성공 경로 1곳, `finally` 뒤 `if (!keepPart) deletePartFileQuietly(partFile);`) + OOM 주입.
6. **정리 루프의 `f.isFile()`이 심링크를 따라감** (`storeVerifiedApk`·`commitVerifiedPart`·`cleanupStaleApks`): 링크가 대상 파일을 가리키면 `isFile()`이 true → `isRegularNoFollow(f)`(NOFOLLOW_LINKS)로 교체해 링크는 링크 자신만(link=true 경로), 특수 파일은 건드리지 않습니다. 테스트: 무관한 `*.part` 보존·신선한 `PadRemote-*.apk.part` 보존·고아 `.part`·이전 APK 삭제.
7. **공유 제목/머리말 버전 줄바꿈 주입**: `diagShareSubject("0.1.30\nFAKE")` = `PadRemote v0.1.30 FAKE 진단`(한 줄), `diagShareBody` 머리말도 동일 — `cleanLine`으로 개행·제어문자 제거, 24자 상한. 테스트 고정.
8. **접근성 예산**: 공유 제목(`PadRemote v0.1.30 진단`)이 6개 언어 모두 360 dp 안(폭 예산 테스트), 토스트 `공유 앱이 없어 복사했습니다`(ko) 정확 문자열 고정. 새 캡션·버튼은 기존 `Views.caption`/`View` 텍스트라 TalkBack이 전체 문장을 읽습니다.
9. **기존 UI·감사 회귀 유지**: 8·16·24dp 여백, 48dp 터치, 순수 `#FFFFFF`/`#000000` 배경, 0% 그라데이션·서리 블러, 4개 권한, `PairingCodes`·`/api/pair`, `AccessPlan`·`lan_addresses()`·`is_virtual_adapter()`·`_api_guard()`·`qrTooLong`, `ConnectionQuality`, `chipEditMode`, `CAMEL_SECRET_PAIR`·`token2`·`accesstoken`, KDE Connect Screen Wake Lock(`https://bugs.kde.org/show_bug.cgi?id=520877`, `a0b714e0`)·`FLAG_KEEP_SCREEN_ON`, `isVersionToken`, `canonical_bind_host`, `releaseDownloadPath`, `BarcodeDetector`·`qrScanBtn`, `clearUpdateFailureAfterCheck`·`1,500,000` B, `isAllowedDownloadUrl`·`release-assets.githubusercontent.com`·`objects.githubusercontent.com`·`DOWNLOAD_URL_MAX`, `shortFingerprint`·`notesCollapsible`·`wasDragging`·`targetIdentity`·`SINGLE_TOP`·`999,999 B` 유지.

### 4) 버전·문서·검증

- `RemoteProtocol.VERSION 0.1.30`, `AppUpdater.USER_AGENT PadRemote/0.1.30`, manifest `versionCode 40`/`versionName 0.1.30`, `padremote_core.py VERSION 0.1.30`, `sw.js` 캐시 `padremote-v0.1.30` + `v0.1.30: cache bumped for the server 0.1.30 build`, `APP_VERSION 0.1.30`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.30 additions` · 이 항목 · `CHANGELOG.md` 갱신. Lang 키 5개 추가(`update_diag_subject`, `update_diag_header`, `update_filter_state`, `share_no_app_copied`, `share_unavailable_failed`).
- 테스트: JVM **8,969체크**(+90) + Python **408테스트**(+4) PASS (기준 v0.1.29: JVM 8,879 · Python 404).
- `apksigner verify --verbose --print-certs`: v3-only `true` (v1/v2/v3.1/v4 false), 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`. `zipalign -c 4` 통과. `aapt dump badging`: `dev.warage.padremote` · versionCode `40` · versionName `0.1.30` · 권한 4개(`CAMERA` 없음).
- 라이브 검증: `fetchLatest()` ok·tag `v0.1.30`·619/362 ms(16,000 ms 예산 안)·`isNewer("0.1.29","0.1.30")=true`·실제 GitHub 302 `Location` 953자(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true`·`downloadBytes` 987,468 B 121 ms SHA 일치·스트리밍 `downloadToPartFile` `ok`·`attempts=1`·`retryCalls=0`·61 이벤트·38 ms·`commitVerifiedPart` 성공·`.part` 미잔존·한국어 공유 실측(`PadRemote v0.1.30 진단`·`필터 선택: 실패 1`·`공유 앱이 없어 복사했습니다`·머리말 줄)·확인 기록 5건 `전체 5|성공 4|실패 1`.

## 변경점 (v0.1.29) — 다운로드 전체 3분 시간 예산 · 재시도 1/2 안내 · [다운로드 취소] · 토큰 마스킹 · (16초 예산) 라벨 · 진단 확인 요약 · 확인 슬롯 보호 · 심층 감사 (39번째 릴리스)

**업데이트 APK 다운로드 전체(최대 3회 시도 + 재시도 쉼)를 `DOWNLOAD_TOTAL_MS = 180000`(3분) 예산 하나로 묶어 나노초 단위 `UpdateCheck.expired`로 판정하고, 재시도 중 `다시 시도 1/2`(6개 언어)를 보여 주며 `[다운로드 취소]`가 작업 스레드를 `interrupt()`해 재시도 쉼을 즉시 깨우고 일반 `.part`만 안전 정리하는 릴리스입니다.** 확인 기록은 실패 사유 토큰 마스킹(`maskTokens`, 멱등), 시간 초과 `(16초 예산)` 라벨, 진단 본문 `확인 요약:`(건수 배지 + 최근 성공률) 줄을 갖추고, 조용한 자동 확인이 수동 확인 콜백을 가로채지 못하게 막으며 `execute()`/`MAIN.post` 실패 시 `SingleFlight` 슬롯을 리셋합니다. 4개 권한·기존 서명키(v3-only)·`/api/*` 계약·순수 `#FFFFFF`/`#000000` 단색 배경·반투명 크리스탈 유리 하단바는 그대로입니다.

### 1) 다운로드 전체 시간 예산 + 재시도 안내 + [다운로드 취소] (v0.1.28 다음 후보 1)
- `AppUpdater.DOWNLOAD_TOTAL_MS = 180_000` · `downloadDeadline(startNanos)`(덧셈 넘침 `Long.MAX_VALUE` 포화) · `UpdateCheck.expired` 나노초 정확 판정(마감 1 ns 전은 아님, 뺄셈 넘침 가드) · `remainingMs` 넘침 가드.
- `downloadToPartFile(..., RetryListener)` 재시도 코어: 시도마다 나노초 예산 확인(소진 시 새 연결 없이 `timeout`), 홉 connect/read 제한 시간을 `hopTimeoutMs(configured, remainingMs)`로 축소(0이면 연결 전 중단, `setConnectTimeout(0)` 없음), 본문 읽기 전 read 제한 재설정, 본문 루프에서 예산 만료 → `timeout`·`interrupted` → `interrupted`, 쉼이 예산을 넘으면 다음 시도 없이 `timeout`, 재시도 시작 시 진행률 `0/-1` 초기화, 실패 정리는 모두 `deletePartFileQuietly`(일반 `.part`만), 잡지 못한 `Error`에도 `.part` 삭제.
- `AppUpdater.RetryListener.onRetry(retry 1/2, 2/2)` → `UpdateCenter.RetryCallback` → `MainActivity` `updateBusyView`에 `다시 시도 1/2 — 다시 내려받는 중…`(6개 언어 `update_download_retry`).
- `[다운로드 취소]`(`UpdateCenter.cancelDownload()` → `downloadThread.interrupt()`): 재시도 쉼은 `InterruptedException`으로 즉시 깨고, 홉/읽기 루프는 다음 단계에서 멈춤 → `interrupted` → `update_download_canceled`. 워커 `finally`에서 `Thread.interrupted()`로 풀 스레드 인터럽트 플래그 초기화 + `downloadThread` 참조 해제. 카드에는 INFO 톤 `다운로드 취소` 안내(`update_canceled_title`) + 기존 APK 유지·`[다시 시도]`.
- `AppUpdater.isInterruptError` · `DownloadOutcome.attempts` 유지. Lang 키 `update_download_retry` · `update_download_cancel_btn` · `update_download_canceling` · `update_download_canceled` · `update_canceled_title`.

### 2) 교차 패치 (PadCTS v1.3.11 · PadFont v1.3.9 · PayCal v0.5.6)
- `UpdateHistory.maskTokens` (GitHub 토큰 `ghp_`·`github_pat_`, `Authorization`/`X-Api-Key` 머리글, `Bearer`, URL `user:pass`, 비밀스러운 쿼리 파라미터 `token`·`sig`·`signature`·`key` 등) — 멱등, `sanitizeError`가 카드·원문·진단에 닿기 전에 적용(필드 절단 전에 마스킹).
- 시간 초과 라벨 `시간 초과 (16초 예산)`(`timeoutBudgetLabel`, `update_reason_timeout_budget`, 6개 언어) — `failureClassLabel(FAIL_TIMEOUT)`·`MainActivity.failureReasonText`에 적용.
- 진단 본문 `확인 요약: 전체 N · 성공 N · 실패 N · 최근 N건 중 성공 M건 (K%)`(`historySummary`, Lang `update_diag_summary`, 최신 5건 기준).
- `UpdateCenter.startCheck`: 조용한 자동 확인(`adoptable=false`)이 진행 중 수동 확인 콜백을 가로채지 못하게 보호(adoptable 호출자만 adopt) + `CHECK_NET.execute()`/`MAIN.post` 실패 시 `CHECK.reset()`·실패 콜백. `downloadAndVerify`의 `NET.execute()`/`deliver()` 실패도 `DOWNLOAD.reset()`.
- 실제 GitHub 302 `Location`(서명 쿼리 ~951자) 통과 라이브 검증 유지.

### 3) 심층 감사 — 발견·수정
- `UpdateCheck.expired`가 밀리초 절단 `remainingMs`로 판정해 마감 1 ns 전에도 만료로 보고했음 → 나노초 정확 판정 + 뺄셈 넘침 가드. `remainingMs` 넘침 가드.
- 조용한 자동 확인이 진행 중 수동 확인의 완료 콜백을 덮어써 화면이 `확인 중…`에 갇힐 수 있었음 → adoptable 호출자만 adopt.
- `CHECK_NET.execute()`(종료·큐 거부) 또는 `MAIN.post`가 `RuntimeException`을 던지면 `CHECK` 슬롯이 RUNNING/DELIVERING에 영구히 남았음 → 슬롯 리셋 + 실패 콜백. `NET.execute()`/`deliver()`도 `DOWNLOAD.reset()`.
- `downloadAttempt` 예외 정리가 `deleteQuietly`로 `.part` 경로의 디렉터리·심링크까지 지울 수 있었음 → 모든 정리 `deletePartFileQuietly`.
- 재시도 루프가 `Error`(OOM 등)를 지나칠 때 `.part`가 남았음 → `catch (Error)`에서 일반 `.part` 삭제 후 재던짐.
- 재시도 시작 시 이전 시도의 진행률 값이 남아 보였음 → 재시도 직전 `onProgress(0, -1)`.
- 취소(`interrupted`)가 일반 다운로드 실패(`update_download_failed`)로 표시돼 원시 `interrupted` 문구가 카드에 나오던 흐름 → `update_download_canceled` + INFO 톤.

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.29`, `AppUpdater.USER_AGENT PadRemote/0.1.29`, manifest `versionCode 39`/`versionName 0.1.29`, `padremote_core.py VERSION 0.1.29`, `sw.js` 캐시 `padremote-v0.1.29`, `APP_VERSION 0.1.29`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.29 additions` · `docs/releases/v0.1.29.md` 갱신.
- 테스트: JVM 8,879체크(+112) + Python 404테스트 PASS. APK 987,468 bytes (987.47 KB = 0.99 MB) bytes · SHA-256 `b235eee5045d8bc80ac43174e4a8f79446b6999d6f29c8d922c720a4d8d1d941` · PC 서버 zip 229,958 bytes (229.96 KB = 0.23 MB) bytes · SHA-256 `ce46c9c2875fbbafd6909b9bfd28f8366994c2b6da5a13ea049c236f40a8c390`. 라이브 `AppUpdater` 라이브 `AppUpdater` 확인 622 ms(16초 예산 안, 무인증 API 200) · 실제 GitHub 302 `Location` 959자(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true` · `downloadBytes` 987,468 B 158 ms SHA-256 일치 · 스트리밍 `downloadToPartFile`(재시도 리스너) `ok`·`attempts=1`·`retryCalls=0`·42 ms·`commitVerifiedPart` 성공·`.part` 미잔존 · `expired(1nsBefore)=false` · 확인 기록 5건·`All 5|OK 4|Failed 1`·`Recent 5: 4 OK (80%)`.

## 변경점 (v0.1.28) — 다운로드재시도(최대 3회·800/1,600ms)·.part 안전 정리·ENOSPC 즉시 중단 · 확인 기록 5건·최근 성공률·확인별 소요 ms · 심층 감사 (38번째 릴리스)

**업데이트 APK 다운로드에 최대 3회 재시도(800 ms → 1,600 ms 선형 백오프)와 `.part` 안전 정리를 넣어 HTTP 503·짧은 본문(short read)·정체 스트림을 다시 받고 ENOSPC는 즉시 멈추며, 업데이트 카드 확인 기록을 최근 5건으로 늘려 최근 성공률 한 줄(`최근 N건 중 성공 M건 (K%)`)과 확인별 소요 시간(`ms`)을 표시하는 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·`/api/*` 계약은 그대로입니다.

### 1) 다운로드 재시도 + `.part` 안전 정리 + 정체 감지 (v0.1.27 다음 후보 1)
- `AppUpdater.DOWNLOAD_MAX_TRIES = 3` · `DOWNLOAD_RETRY_BASE_MS = 800L` · `downloadRetryPauseMs(failedAttempt)`(800/1,600 ms, 60,000 ms 상한) · `isSpaceFailure`(ENOSPC/No space left on device) · `isRetryableDownloadError`(HTTP 5xx/408/429 · short read `size_mismatch` · stall `empty_read` · timeout/refused/unknown_host/network/io 재시도, 그 밖의 4xx·too_large·unsafe·empty·enospc·interrupted 즉시 중단).
- `downloadToPartFile` → 재시도 코어(`downloadToPartFile(…, maxTries, Sleeper, PartOpener)`) → `downloadAttempt`: 시도마다 새 `.part`, 실패 시 자기 `.part`만 삭제(`deletePartFileQuietly`, 일반 파일만 — 디렉터리·심링크 보존), 성공 시 검증된 `.part`를 `commitVerifiedPart`가 원자적 rename(커밋 뒤 `.part` 미잔존). `DownloadOutcome.attempts` 추가.
- 선언 `Content-Length` 사전 거부 유지(기존 `MAX_APK_BYTES = 20 MB`가 PadFont v1.3.8의 64 MB보다 엄격해 64 MB 초과·20 MB 초과 모두 읽기 전 `too_large`), 정체 감지 `MAX_ZERO_READS = 16` 연속 0바이트 → `empty_read` 재시도.
- 로컬 가짜 서버 테스트: 일시 503 재시도 성공(`attempts=3`, 백오프 `[800,1600]`) · short read 재시도 성공 · always 503 3회 실패 `.part` 미잔존 · ENOSPC 쓰기/열기 즉시 중단(`attempts=1`, 백오프 0) · `.part` 디렉터리 `unsafe_part` 보존 · 커밋 뒤 `.part` 0건 · 재시도 성공 진행률 콜백.

### 2) 교차 패치 (SmoothOS v0.5.0 · PadCTS v1.3.10 · NextStop v0.1.29)
- `UpdateHistory.MAX_RECORDS = 5`(최신 5건 유지, 최악 5건 JSON도 `MAX_RAW_CHARS = 4096` 안), `recentSuccessLine`(`최근 N건 중 성공 M건 (K%)`, 반올림·클램프, 최신 5건·null 건너뜀), `Record.elapsedMs` · `MAX_ELAPSED_MS = 60000` · `cleanElapsed` · `elapsedText`(`1,234 ms`), `append(..., elapsedMs)` JSON `"ms"`(값 있을 때만)·`parse` 손상 ms→0, `line()`이 시간과 사유 사이에 `· 1,234 ms`.
- `UpdateCenter.startCheck`가 `System.nanoTime()`으로 확인 시간을 재 성공·실패·런타임 예외 세 경로에 기록. Lang 6개 언어 키 `update_hist_elapsed` · `update_hist_success_rate` 추가, 카드에 성공률 캡션(`Views.caption`).
- `httpStatus` 단어 경계(`myhttp 500` 거부)·`isHostOnlyOffline` 구분자-only 오분류 방지 유지.

### 3) 심층 감사 — 발견·수정
- ENOSPC가 `io`로 뭉뚱그려져 재시도될 수 있음 → `enospc` 분류 후 즉시 중단. 재시도 정리가 `.part` 경로 디렉터리·심링크를 삭제할 수 있음 → `deletePartFileQuietly`로 일반 파일만 삭제. `elapsedMsSince`가 60초 초과를 60,000 ms로 클램프 → 실측값 그대로 넘기고 `cleanElapsed`가 0 처리. `startCheck` 정상 실패·성공 경로 prefs 쓰기 무가드(실패 사유 덮어쓰기·성공이 실패로 기록) → `try/catch RuntimeException` 가드. 성공률 캡션·`ms` 포함 기록 줄 360dp × 1.15×·600dp 접근성 예산 테스트.

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.28`, `AppUpdater.USER_AGENT PadRemote/0.1.28`, manifest `versionCode 38`/`versionName 0.1.28`, `padremote_core.py VERSION 0.1.28`, `sw.js` 캐시 `padremote-v0.1.28`, `APP_VERSION 0.1.28`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.28 additions` · `docs/releases/v0.1.28.md` 갱신.
- 테스트: JVM 8,767체크 + Python 404테스트 PASS. APK 983,372 bytes (983.37 KB) · SHA-256 `161f4e96219ff8f5434aafc99f660662ccf79f762c127a6281c0c3ca51a4319a` · PC 서버 zip 229,527 bytes (229.53 KB) · SHA-256 `020b08678076206d1fba2113815e4bc7def91eb490cc0fbb15a3d2fb88a8e1fa`. 라이브 `AppUpdater` 확인 811 ms(16초 예산 안, 무인증 API 200) · 실제 GitHub 302 `Location` 951자(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true` · 983,372 B 155 ms 다운로드 SHA-256 `161f4e96…319a` 일치(API digest·`.sha256`·업로드 APK), 확인 기록 5건·성공률 `Recent 5: 4 OK (80%)`·`250 ms` 표시.

## 변경점 (v0.1.27) — 확인 기록 전체/성공/실패 필터 칩(건수) · 업데이트 확인 16초 총 시간 예산 · 엄격 .sha256 줄 파서 · 아코디언 고아 pref 정리 · 묵은 latest 오표시 수정 · 심층 감사 (37번째 릴리스)

**업데이트 카드 확인 기록에 건수 배지가 붙은 전체/성공/실패 필터 칩(기록 0건이면 숨김, [기록 비우기] 시 전체 초기화, 회전 유지)을 더하고, 업데이트 확인 한 번(API + 웹 폴백)을 `UpdateCheck.TOTAL_MS = 16000` 예산 하나로 묶어 홉마다 남은 예산만큼만 기다리게 하며(setConnectTimeout(0) 무한 대기 차단, drip 본문 절단), `AppUpdater.parseSha256File`을 엄격한 줄 파서로 바꿔 다른 해시 2개·파일명 내장 해시·65-hex를 거부하고, 아코디언 고아/손상 open.*·help.* pref를 시작 시 정리(AccordionPrefs, 6개 키 화이트리스트)하며, 마지막 확인 실패 뒤 묵은 latest로 "최신 버전입니다"를 오표시하던 버그를 고친 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·/api/* 계약은 그대로입니다.

### 1) 확인 기록 전체/성공/실패 필터 칩 + 건수 배지 (v0.1.26 다음 후보 3)
- `UpdateHistory`: `FILTER_ALL`/`FILTER_SUCCESS`/`FILTER_FAILURE`/`FILTERS`, `normalizeFilter`, `filter`, `okCount`, `failCount`, `countFor`, `filterLabel`, `filterChipLabel`(전체 3·성공 1·실패 2), `emptyFilterText`. Lang `update_filter_*` 6개 키.
- `Views.filterChip`: 48 dp 터치·8 dp 간격·2 dp 선택 테두리·리플·TalkBack `a11y_chip_selected`, `Views.chipFlow` 줄바꿈. `MainActivity.buildUpdateCard`가 기록 1건 이상일 때만 칩을 그리고, 기록 0건이면 `UpdateCenter.clearHistoryFilter`. 선택은 `update_history_filter`에 저장([기록 비우기]가 `전체`로 초기화).

### 2) 업데이트 확인 16초 총 시간 예산 (SmoothOS v0.4.8 · PayCal v0.5.4)
- `UpdateCheck`(순수 Java 신규): `TOTAL_MS = 16000`, `MAX_QUEUED_CALLBACKS = 1`, `deadline`, `remainingMs`, `expired`, `hopTimeoutMs`(남은 예산 0이면 0 - setConnectTimeout(0) 금지).
- `AppUpdater.fetchLatest()` → `fetchLatestFromUrls(api, web, deadline)`: API·웹 폴백 전체를 한 예산으로 묶고 홉마다 `min(8000, 남은 예산)`, 본문 읽기 전 read 제한 재설정, `readText(in, deadline)`·`readHtmlTagWithin`(DeadlineInputStream)로 drip 응답 절단. 예산이 다 떨어지면 폴백 첫 홉이 연결 전에 `timeout`.

### 3) 교차 패치 (PadCTS v1.3.9 · PayCal v0.5.4 · PadFont v1.3.7)
- `AppUpdater.parseSha256File`: 서로 다른 해시 2개 → null, 파일명 내장 64-hex(BSD 괄호 포함) → null, 65-hex 깨진 줄·URL/JSON 내 해시 런은 파일 전체 거부(`containsSha256HexRun`), 잡문 줄은 기존대로 건너뜀. `strictSha256Digest` 128자 상한.
- `AccordionPrefs`(순수 Java 신규): `KEYS` 6개(`pad_more`, `clip_more`, `key_more`, `key_letters`, `media_power`, `conn_more`), `staleKeys`(화이트리스트 밖 open.*/help.* + 비-Boolean open.*), `bool`. `MainActivity.cleanOrphanAccordionPrefs()`를 `onCreate`에서 1회, `Views.disclosure`는 `prefSnapshot` + `AccordionPrefs.bool` + 아는 키만 가드 저장.
- 묵은 latest 오표시 수정: `buildUpdateCard`가 `UpdateCenter.lastCheckOk`를 먼저 보고 실패면 `update_failed` + `cleanUpdateError`(빈 값은 `update_error_unknown`), 설정 묶음 요약 `grp_update_failed`. `UpdateCenter.latestVersion`은 `isVersionToken`+`normalizeVersion`으로 검증.

### 4) 심층 감사 — 발견·수정
- 실패 확인 뒤 "최신 버전입니다" 오표시, 설정 요약 실패 미반영, 빈 오류의 "()" 안내, 손상 latest_version 노출, 기록 0건에도 남는 필터 pref, FlowLayout RTL 미러링 누락, Views.disclosure 무가드 저장, .sha256 내장/충돌 해시 통과, strictSha256Digest 무길이 상한 → 수정 + 회귀 테스트.
- 접근성: 칩 라벨 6개 언어 360 dp(288 dp) × 1.15×에서 최악 142 dp(러시아어)로 한 줄, 세 칩 최악 436 dp로 chipFlow 줄바꿈 확인.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.27`, `AppUpdater.USER_AGENT PadRemote/0.1.27`, manifest `versionCode 37`/`versionName 0.1.27`, `padremote_core.py VERSION 0.1.27`, `sw.js` 캐시 `padremote-v0.1.27`, `APP_VERSION 0.1.27`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.27 additions` · `docs/releases/v0.1.27.md` 갱신.
- 테스트: JVM 8,677체크(+205) + Python 404테스트 PASS. APK 979,276 bytes (979.28 KB) · SHA-256 `fa3c4a90b81c437e075c73483565cdd91fc8063527cdf00c53b88ea11eccf574` · PC 서버 zip 228,241 bytes (228.24 KB) · SHA-256 `39dc9045af86b28552ffb151ff98a0ffe476e551cb4686cc39da96fa1db2dfef`. 라이브 `AppUpdater` 확인 753 ms(16초 예산 안)·실제 GitHub 302 `Location` 949자(`release-assets.githubusercontent.com`) `isAllowedDownloadUrl=true`·다운로드 979,276 bytes SHA-256 일치.

## 변경점 (v0.1.26) — 확인 기록 상세 펼침 · 마지막 성공 시각 · 실패별 다음 행동 · 진단 복사/공유 · 파서 보안 교차 패치 · 심층 감사 (36번째 릴리스)

**업데이트 카드의 확인 기록에 `[상세 보기]`/`[접기]` 펼침(가린 실패 사유 원문·다음 행동 안내), 실패 사유 개수 요약 한 줄, 마지막 성공 확인 시각, 최신 실패의 다음 행동 콜아웃, `[진단 복사]`/`[진단 공유]`(`ACTION_SEND`, 새 권한 0개, 실패 시 클립보드 폴백 토스트)를 더하고, `AppUpdater`의 `digest`를 `sha256:` 또는 순수 64-hex만 인정하도록 엄격 검증하며(`strictSha256Digest`), JSON 파서 중첩 깊이 상한(`MAX_JSON_DEPTH = 64`)을 회귀 테스트로 고정하고, `fallbackRelease`·`releaseDownloadPath`가 정규 소문자 `v<버전>` 태그만 수용(`canonicalReleaseTag`)하게 맞춘 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·`/api/*` 계약은 그대로입니다.

### 1) 확인 기록 상세 펼침 · 마지막 성공 시각 · 실패별 다음 행동 (v0.1.25 다음 후보 3)
- `UpdateHistory.summaryLine(List<Record>)` + Lang `update_hist_summary`: `성공 1 · 실패 2 · HTTP 403 (한도 초과·접근 거부) ×1, 오프라인 ×1` 한 줄 요약(최신 기록에 처음 나온 순서).
- `UpdateHistory.nextActionKey` / `nextAction` / `nextAction(Record)` + Lang `update_next_offline`·`update_next_http_403`·`update_next_timeout`·`update_next_title`: 오프라인·HTTP 403·시간 초과에 대한 한 줄 다음 행동. 카드에서는 최신 실패에 `Views.callout(WARNING)`으로, 펼친 상세에서는 실패 기록마다 표시.
- `UpdateHistory.redactDetail` + Lang `update_hist_detail_raw`·`update_hist_detail_next`: 펼침(`update_history_open`, `UpdateCenter.historyExpanded`/`setHistoryExpanded`)에서 실패 기록마다 `sanitizeError` 뒤 `DiagnosticReport.redactSecrets`로 비밀값을 가린 원문과 다음 행동을 보여 줌. `[상세 보기]`/`[접기]` 버튼에 TalkBack 설명(`update_history_detail_a11y_show`/`_hide`).
- `UpdateCenter.KEY_LAST_SUCCESS_MS = "last_success_check_ms"`·`lastSuccessMs(Context)` + Lang `update_last_success`·`update_last_success_none`: 성공 확인 시각을 기록(기존 v0.1.25 설치는 기록에서 최신 성공으로 폴백). 성공 경로가 `.putLong(KEY_LAST_SUCCESS_MS, now)`를 저장.
- `UpdateHistory.diagnosticText(appVersion, lastCheckMs, lastCheckOk, lastSuccessMs, records)`·`clipReport`·`shareFallbackMessage` + Lang `update_diag_*` 15개 키: 앱 버전·마지막 확인·마지막 성공·기록 3줄(다음 행동·가린 원문 포함) 보고서(`MAX_REPORT_CHARS = 2000`, 서로게이트 안전). MainActivity `updateDiagnosticText()`·`copyUpdateDiagnostics(Button)`(기존 `copyFromButton`)·`shareUpdateDiagnostics()`(`Intent.ACTION_SEND`, `text/plain`, `EXTRA_SUBJECT`/`EXTRA_TEXT`, `Intent.createChooser`, 새 권한 0개, `RuntimeException`이면 클립보드 폴백 + `shareFallbackMessage(copied)` 토스트). 버튼 TalkBack 설명 `update_diag_copy_a11y`·`update_diag_share_a11y`.
- `UpdateHistory.line(Record, String)`·`reasonLabel(String)`·`failureClassLabel(int)`·`cleanLine(String)`·`formatTime(long)`로 카드·요약·진단이 같은 규칙을 공유. `clearCheckHistory`는 `update_history_open`도 함께 제거.

### 2) 파서 보안 교차 패치 (PadFont v1.3.6 · PadCTS v1.3.8 · PayCal v0.5.2)
- `AppUpdater.strictSha256Digest(String)`: `sha256:<64 hex>`(대소문자 무관) 또는 순수 64-hex만 SHA-256으로 인정·소문자 정규화. `sha512:`·`md5:`·`sha1:`·잘못된 길이·잡문자열은 `null` → `parseReleaseJson`은 자산 `digest`를 `null`로 두고 `.sha256` 자산만 검증 근거로 사용. `expectedSha`도 같은 규칙.
- `MAX_JSON_DEPTH = 64`(AppUpdater) · `RemoteProtocol.MAX_JSON_DEPTH = 64`: 5,000단 중첩 입력을 `StackOverflowError` 없이 `null`로 거부(테스트 고정).
- `AppUpdater.canonicalReleaseTag(String)`: 소문자 `v<버전>`(`"v" + normalizeVersion(tag) == tag` + `isVersionToken`)만 수용 — `fallbackRelease`와 `releaseDownloadPath`가 같은 규칙을 공유해 `0.1.26`(v 없음)·`V0.1.26`·`vv0.1.26`은 폴백 릴리스/다운로드 경로에서 거부.

### 3) 심층 감사 — 발견·수정
- `UpdateHistory.isHostOnlyOffline`: 호스트가 없는 구분자-only 오류(`/`, `,`, ` / `)를 오프라인으로 오분류하던 버그 수정(`anyHost` 요구).
- `UpdateHistory.httpStatus`: `myhttp 500` 등 단어 안의 `http `를 HTTP 코드로 읽던 문제 수정(단어 경계 `wordStart`).
- `UpdateHistory.failureClass`: HTTP 코드를 오프라인·시간 초과보다 먼저 판정(PadFont/PadCTS 동일).
- `UpdateCenter.lastCheckedMs`: 손상된 `last_check_ms`를 `UpdateHistory.cleanAt`으로 0 처리(비정상 날짜 표시·자동 확인 영구 차단 방지).
- `UpdateCenter` prefs 쓰기 가드: `available()`의 `KEY_AVAILABLE` 초기화, `setNotesExpanded`·`setShaExpanded`·`setHistoryExpanded`·`setWaitingInstallPermission`·`setPopupEnabled`·`snoozeVersion`·`pendingApk` 제거를 `putBool`/`try-catch`로 감쌈.
- 펼친 상세·진단 보고서의 실패 원문은 `DiagnosticReport.redactSecrets`로 토큰·인증 헤더·긴 hex/토큰 런을 `[REDACTED]` 처리. 앱 버전 줄바꿈은 한 줄로 접음.
- 접근성 예산: `[상세 보기]`·`[접기]`·`[진단 복사]`·`[진단 공유]` 라벨이 360dp 전폭(256dp)과 600dp 2-up(168dp)에서 한 줄, 요약 3줄·마지막 성공 3줄·다음 행동 콜아웃 8줄·원문 120자 8줄 이내(6개 언어, 1.15×).

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.26`, `AppUpdater.USER_AGENT PadRemote/0.1.26`, manifest `versionCode 36`/`versionName 0.1.26`, `padremote_core.py VERSION 0.1.26`, `sw.js` 캐시 `padremote-v0.1.26`, `APP_VERSION 0.1.26`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.26 additions` · `docs/releases/v0.1.26.md` 갱신.
- 테스트: JVM 8,472체크(+323) + Python 404테스트(+3) PASS. APK 975,180 bytes (975.18 KB) · SHA-256 `b2f8ae7d3a0eb5360259ffb4830c1cb4859f6575b58b3ac29341731194d594cd` · PC 서버 zip 227,993 bytes (227.99 KB) · SHA-256 `2cd4ce6c951196a88279dc705f48a0be4a364bfdb5521e2f785014cde46d7261`.

## 변경점 (v0.1.25) — 확인 기록 비우기 · 실패 사유 분류 · 타입 안전 pref · HTTP LAN QR 안내 · 심층 감사 (35번째 릴리스)

**업데이트 카드 확인 기록에 `[기록 비우기]` 버튼(개수 표시 확인 창)을 더하고, 확인 실패 사유를 오프라인 · 시간 초과 · HTTP 403 · 보안 연결 실패 · 응답 형식 오류 · 리다이렉트 차단으로 분류해 보여 주며, `UpdateCenter.startCheck`의 실패 경로 prefs 쓰기를 가드하고, `update_notes_open`/`update_sha_open`/`update_notes_version`/`update_sha_apk` 키로 펼침 상태 위생을 정리하며, PWA가 평문 `http://` LAN 주소에서 카메라를 막는 이유를 따로 안내하는 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·`/api/*` 계약은 그대로입니다.

### 1) 확인 기록 `[기록 비우기]` · 실패 사유 분류 (NextStop v0.1.26 · SmoothOS v0.4.6 교차 패치)
- `UpdateCenter.clearCheckHistory(Context)`: `check_history` 키만 제거(마지막 확인 결과·대기 APK는 유지), `RuntimeException` 가드.
- `MainActivity.buildUpdateCard`: 확인 기록 3줄 아래 `Views.actions(card)` 줄에 `[기록 비우기]` 버튼(`contentDescription` `업데이트 확인 기록 N건 비우기`), `confirmClearCheckHistory()`가 기존 `showGlassDialog`로 개수 확인 창(`확인 기록을 비울까요?` / `[비우기]` · `[취소]`)을 띄우고 비운 뒤 토스트·다시 그리기.
- `UpdateHistory.failureClass(String)` / `httpStatus(String)` (순수 Java): 정제한 실패 사유를 오프라인(DNS·연결 불가·GitHub 호스트 이름만 남은 UnknownHostException) → 시간 초과 → HTTP 403 / HTTP 코드 → TLS → 응답 형식 → 리다이렉트 차단 순으로 분류. 카드 줄은 `• 실패 · <시각> — HTTP 403 (한도 초과·접근 거부)`처럼 라벨을 쓰고, 분류할 수 없는 사유만 정제한 원문을 보여 준다.
- 6개 언어 키 13개 추가(`update_history_clear_*` · `update_fail_*`).

### 2) 타입 안전 pref · `update_notes_version`/`update_sha_apk` 위생 (PadCTS v1.3.6 · PadFont v1.3.5 · NextStop v0.1.26 교차 패치)
- 펼침 상태 키 이름을 다른 앱과 맞춤: `update_notes_open` · `update_sha_open` · `update_notes_version` · `update_sha_apk`. 옛 키(`notes_open`/`sha_open`/`notes_version`/`sha_apk`)는 위생·확인 성공 경로에서 제거(`LEGACY_TOGGLE_KEYS` · `removeLegacyToggleKeys`).
- `AppUpdater.toggleHygiene(...)` 순수 Java 결정 + `UpdateCenter.hygieneUpdatePrefs(...)` 적용. 모든 읽기는 `SafePrefs`(`getAll()` + `instanceof`)로 타입 안전, 쓰기는 `RuntimeException` 가드.

### 3) startCheck 예외 가드 · PWA HTTP LAN 안내
- `UpdateCenter.startCheck`의 `catch (Throwable)` prefs 쓰기를 `try/catch RuntimeException`으로 감싸, prefs 오류가 `CHECK.complete()`·콜백을 건너뛰어 확인 슬롯이 영구히 잠기던 문제를 고침.
- 수동 확인·설치 버튼·화면 재생성 인계의 `update_failed` 안내에 `UpdateHistory.sanitizeError` 적용.
- PWA `qrScanBlockedText()`: 평문 `http://` LAN(비보안 컨텍스트, 카메라 API 없음)에는 `지금 주소는 암호화되지 않은 http:// LAN 주소라 브라우저가 카메라(QR 스캔)를 막아요 — 아래 6자리 코드를 입력하세요.`, https인데 `BarcodeDetector`가 없는 브라우저는 기존 미지원 문구. `/setup` 6자리 안내에 http LAN 문장 추가.

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.25`, `AppUpdater.USER_AGENT PadRemote/0.1.25`, manifest `versionCode 35`/`versionName 0.1.25`, `padremote_core.py VERSION 0.1.25`, `sw.js` 캐시 `padremote-v0.1.25`, `APP_VERSION 0.1.25`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.25 additions` · 이 항목 · `docs/releases/v0.1.25.md` 갱신.
- 테스트: JVM 8,149체크 + Python 401테스트 PASS. APK 971,084 bytes (971.08 KB) · SHA-256 `ccea6b959be27739c72a8c1daeb5204f266262cba8c08c3c84934ef0aa7510b5` · PC 서버 zip 227,175 bytes (227.18 KB) · SHA-256 `ed529b9166749f3ee94d62c685a5922ab96004ba728f618b7a95d7c64e391ea6`.

## 변경점 (v0.1.24) — PWA 페어링 QR 스캔 · 확인 기록 3줄 · 릴리스 경로 자산 바인딩 · 십진 MB 진행률 · 심층 감사 (34번째 릴리스)

**PWA PC 연결 카드에 페어링 QR 스캔(`BarcodeDetector` + 카메라 지원 브라우저, 미지원 Safari·http 페이지는 6자리 코드 입력 유지 + 안내)을 더하고, 업데이트 카드에 최근 확인 기록 3줄(`UpdateHistory`: 성공/실패·시각·정제 사유)을 표시하며, `AppUpdater.isAllowedDownloadUrl`의 GitHub 릴리스 경로를 정확히 `<tag>/<asset>` 2세그먼트의 `PadRemote-<ver>.apk`·`.apk.sha256`·`PadRemote-pc-server.zip`만 허용하도록 바인딩하고, 진행률 MiB 표기를 십진 MB로 고치고 재시도 성공 뒤 남던 오류 문구를 정리한 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·`/api/*` 계약은 그대로입니다.

### 1) PWA 페어링 QR 스캔 · 6자리 코드 입력 마감 (`pc-server/web/`)
- `#qrScanBtn` · `#qrScanPanel` · `#qrScanVideo` · `#qrScanStatus` · `#qrScanHint` 추가. `BarcodeDetector` + `navigator.mediaDevices.getUserMedia`가 있을 때만 버튼을 보여 주고 250 ms 간격으로 스캔(약 90초 자동 종료). 미지원 Safari·평문 HTTP 페이지는 버튼을 숨기고 `이 브라우저는 QR 스캔을 지원하지 않아요 — 아래 6자리 코드를 입력하세요.` 안내와 기존 6자리 코드 입력 칸을 유지.
- `parseScannedPairing`/`isScannablePairHost`/`applyScannedPairing`: http/https 페어링 URL, 안전한 호스트(호스트명·IPv4·대괄호 IPv6), `isUsablePairToken` 또는 6자리 코드만 수용. 토큰은 저장 후 `/api/status` 확인, 6자리 코드는 `POST /api/pair`로 교환(토큰으로 저장 안 함). 권한 거부·카메라 없음·열 수 없음 안내, `[스캔 닫기]`·탭 숨김·`pagehide`에서 트랙 정지(시퀀스 번호로 늦은 스트림도 정지).
- `/setup` 6자리 코드 안내에 PWA 코드 입력·QR 스캔 문장 추가. `/api/*` 계약 변경 없음.

### 2) 업데이트 확인 기록 3줄 · 접힘 상태 위생 (SmoothOS v0.4.5 · PayCal v0.4.9·v0.5.0 교차 패치)
- `UpdateHistory` 순수 Java 신규: `MAX_RECORDS 3`·`MAX_ERROR_CHARS 120`·`MAX_RAW_CHARS 4096`, `sanitizeError`(ANSI·제어/FORMAT·고립 서로게이트 제거, 줄바꿈 접기, 120자 서로게이트 안전 자르기), `parse`(손상 값 무시), `append`(최신 우선 3건, 0 이하·연도 3000 초과 시각 거부).
- `UpdateCenter.startCheck` 성공·실패·런타임 예외 catch 세 경로가 `check_history`에 기록하고 `last_error`는 정제해 저장. `checkHistory()`가 카드 목록을 반환, 업데이트 카드가 `확인 기록 (최근 N건)` + `• 성공/실패 · 시각 — 사유` 최대 3줄 표시(6개 언어 키 3개).
- `AppUpdater.resetUpdateToggles(oldVersion, newVersion, newer)` + `UpdateCenter.syncNotesToggle`/`syncShaToggle`/`clearNotesOpen`: 새 버전 없음·버전 변경·대기 APK 변경·접을 수 없는 노트일 때 `notes_open`·`notes_version`·`sha_open`·`sha_apk` 정리. 다운로드 성공 시 다른 대기 APK면 `sha_open`·`sha_apk` 제거.

### 3) GitHub 릴리스 경로 자산 바인딩 · 십진 MB · 재시도 문구 정리 (SmoothOS v0.4.5 · PayCal v0.5.0 교차 패치)
- `AppUpdater.releaseDownloadPath`: `/WaraGe/PadRemote/releases/download/<tag>/<asset>` 정확히 2세그먼트, 태그는 소문자 `v<ver>`, 자산은 `PadRemote-<ver>.apk`·`PadRemote-<ver>.apk.sha256`·`PadRemote-pc-server.zip`만 허용. api.github.com은 `/repos/WaraGe/PadRemote/releases…`만 허용.
- `AppUpdater.progressText` → 십진 MB(`1048576.0` → `1000000.0`, 1,500,000 bytes = `1.5 MB`).
- `MainActivity.clearUpdateFailureAfterCheck`: 자동·인계·수동 확인과 설치 버튼 성공 경로에서 이전 실패 경고(`updateNotice`/`updateNoticeError`)를 지우고, 최신이 아니게 된 다운로드 재시도 대상(`updateRetryRelease`)을 정리.
- `UpdateCenter.lastError`는 `sanitizeError`로 정제, `latestApkSize`는 `MAX_ASSET_BYTES` 초과·0·음수를 0으로 거부.

### 4) 심층 감사 — 발견·수정
- `progressText`가 MiB를 MB로 표시하던 문제, 재시도 성공 뒤 남던 오류 경고, 구버전을 가리키던 다운로드 재시도 버튼, 무정제 `last_error`, 손상 `latest_apk_size` 표시, api.github.com 다운로드 경로 과허용, QR 스캔 권한 대기 중 취소 경합을 수정하고 회귀 테스트를 추가.
- 기존 UI/감사 회귀(8·16·24dp, 48dp 터치, 순수 단색 배경, `wasDragging`, `targetIdentity`, `SINGLE_TOP`, `isVersionToken`, `AccessPlan`, `ConnectionQuality`, `chipEditMode`, `CAMEL_SECRET_PAIR`·`token2`·`accesstoken`, `PairingCodes`·`/api/pair`, `startCheck`, `canonical_bind_host`, `999,999 B`, `is_virtual_adapter`, `_api_guard`, `qrTooLong`, Screen Wake Lock `a0b714e0`) 유지.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.24`, `AppUpdater.USER_AGENT PadRemote/0.1.24`, manifest `versionCode 34`/`versionName 0.1.24`, `padremote_core.py VERSION 0.1.24`, `sw.js` 캐시 `padremote-v0.1.24`, `APP_VERSION 0.1.24`. 권한 정확히 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.24 additions` · 이 항목 · `docs/releases/v0.1.24.md` 갱신.
- 테스트: JVM 7,965체크(+105) + Python 396테스트(+14) PASS. APK 966,988 bytes (966.99 KB) · SHA-256 `e681d8fe8856541969d5a132c52bb62554b8a02cbc493d6f23c1efec87f23a58` · PC 서버 zip 226,139 bytes (226.14 KB) · SHA-256 `838af5fca3bed0f747ed18fb602ae3d673a354d97bf24e65be0f12575cafb95a`.

## 변경점 (v0.1.23) — PWA 6자리 일회용 페어링 코드 · 업데이트 카드 2줄 버튼 · 자산 크기·마커 선형화 교차 패치 · 심층 감사 (33번째 릴리스)

**iPhone Safari PWA에 6자리 일회용 페어링 코드 입력 칸(PC `/setup` 코드를 기존 `POST /api/pair`로 자동 교환·인라인 오류/남은 횟수/만료/재입력 해제·6자리 코드는 토큰으로 저장하지 않음)을 더하고, 업데이트 카드 `[릴리스 페이지 열기]` 단독 줄 + `[주소 복사]`·`[공유]` 둘째 줄 분리, `AppUpdater` 자산 `size` 상한 검증·`summarizeBody` 선형화·`UpdateCenter.pendingSha` 64-hex 검증·설치 서명 지문 프로세스 캐시·`boundaryHapticDue` 시계 역행 방어를 PadCTS v1.3.4 · PayCal v0.4.9 · SmoothOS v0.4.4와 맞춘 릴리스입니다.**

### 1) PWA 6자리 일회용 페어링 코드 입력 칸 (`pc-server/web/`)
- `PC 연결` 카드에 `6자리 페어링 코드 (2분 · 1회용)` 입력 칸(`#pairCodeInput`, `inputmode="numeric"` `pattern="[0-9]*"` `maxlength="6"` `autocomplete="one-time-code"`)과 `[코드로 연결]`(`#pairCodeBtn`) 추가. `.pair-row` 48dp `[입력][버튼]` 한 줄.
- 6번째 숫자 입력 시 기존 `POST /api/pair`로 `{"code":"012345"}` 자동 교환(같은 오리진, 토큰 헤더 없음). 숫자만 최대 6자리로 정리(앞자리 0 유지). 성공하면 받은 페어링 토큰만 `conn.token`에 저장하고 `/api/status`로 연결 확인. **6자리 코드는 토큰으로 저장하지 않음** — `configured()`·`saveConn()`·`adoptStoredConnection()` 거부, 부팅 시 6자리 `conn.token` 청소, 토큰 칸의 6자리 코드는 코드 칸으로 옮겨 교환, 응답 토큰이 6자리 코드이거나 토큰 규칙 밖이면 거부.
- 인라인 오류 `#pairCodeErr`(`role="status" aria-live="polite"`): 틀림+남은 횟수(`attemptsLeft`) · 만료 · 이미 사용 · 시도 초과 · 형식 · 429 레이트 리밋 · 구버전 서버(404/405) · 주소 거부 · 네트워크. 입력값이 바뀌면 즉시 지워지고(재입력), 방금 실패한 같은 코드는 자동 재전송하지 않음(`[코드로 연결]`/Enter로 수동 재시도).
- `/?token=012345`처럼 URL에 6자리 코드가 오면 토큰으로 저장하지 않고 코드 칸에서 부팅 시 한 번 교환. 서버 계약(`core.PairingCodes` · `POST /api/pair` · `/setup`)은 v0.1.22 그대로.

### 2) 업데이트 카드 2줄 버튼 · 클립보드 안전 (PadCTS v1.3.4 · PayCal v0.4.9 교차 패치)
- `[릴리스 페이지 열기]`는 `Views.actions(card)` 단독 줄, `[주소 복사]`·`[공유]`는 둘째 줄 두 칸 + 검증된 주소 `update_release_url` 캡션(6개 언어). 600dp 420dp 버튼 줄 3개 나눔으로 러시아어/태국어 라벨이 1.15× 글꼴에서 잘리던 문제 해결. 두 버튼 모두 사용 직전 `isAllowedReleasePageUrl` 재검증.
- `copyToClipboard` null(클립보드·문자열)/`RuntimeException` 안전, `copyReleasePage`/`shareReleasePage` null·미검증 주소 거부, 공유 시트 실패 시 클립보드 복사 폴백.

### 3) `AppUpdater` 자산 `size` 상한 · `summarizeBody` 선형화 · `boundaryHapticDue` (SmoothOS v0.4.4 · PadCTS v1.3.4 · PayCal v0.4.9 교차 패치)
- `MAX_ASSET_BYTES = 20 * 1024 * 1024`: `sizeOf()`가 0·음수·비정수·NaN/Infinity·상한 초과·64비트 초과 거대값을 -1로 거부(해당 자산 건너뜀). 경계값 `MAX_ASSET_BYTES`·1은 허용.
- `summarizeBody`의 `while (line.startsWith("#")) line = line.substring(1).trim();`를 `stripLeadingMarker(line, '#')` 선형 인덱스 스캔으로 교체(300,000개 `#` 회귀 테스트).
- `LiquidGlassTabBarModel.boundaryHapticDue(lastTickMs, nowMs)`: `lastTickMs < 0`(센티널 -1) 즉시 허용, `nowMs < lastTickMs` 시계 역행은 빼기 전에 거부(오버플로 방지), 45 ms 스로틀. `LiquidGlassTabBar` 센티널 0 → -1.

### 4) `UpdateCenter` 64-hex 검증 · 설치 서명 지문 프로세스 캐시
- `pendingSha()`: `AppUpdater.isSha256Hex`(정확히 64 hex)일 때만 소문자로 반환, 손상 값은 빈 문자열.
- `installedSignerFingerprint()`: 성공한 비어 있지 않은 지문만 `volatile` 프로세스 캐시(실패·빈 읽기는 재시도).

### 5) 심층 감사 — 발견·수정
- PWA `adoptStoredConnection`이 6자리 토큰을 빈 문자열로 덮어써 지금 탭의 진짜 토큰을 지울 수 있던 문제 수정.
- PWA 입력 이벤트마다 실패 기록을 지워 같은 6자리 코드를 자동 재전송하던 문제 수정(값이 실제로 바뀐 경우에만 오류 해제·자동 교환 재무장).
- PWA 부팅 시 저장된 6자리 `conn.token` 청소. `AppUpdater` 자산 크기 0/거대값 통과, `summarizeBody` O(n²), `boundaryHapticDue` 시계 역행, `pendingSha` 무검증, 설치 지문 매 렌더 재조회, 업데이트 카드 3버튼 잘림 수정 및 회귀 테스트 추가.

### 6) 버전·문서
- `RemoteProtocol.VERSION 0.1.23`, `AppUpdater.USER_AGENT PadRemote/0.1.23`, manifest `versionCode 33`/`versionName 0.1.23`, `padremote_core.py VERSION 0.1.23`, `sw.js` 캐시 `padremote-v0.1.23`, `APP_VERSION 0.1.23`. 권한 4개·기존 서명키(v3-only) 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.23 additions` · 이 항목 · `docs/releases/v0.1.23.md` 갱신.
- 테스트: JVM 7,860체크(+50) + Python 382테스트(+8) PASS.

## 변경점 (v0.1.22) — 6자리 일회용 페어링 코드 · 자산 호스트 축소 · 302 검증 · 심층 감사 (32번째 릴리스)

**PC `/setup` 페이지에서 6자리 일회용 페어링 코드(만료 2분 · 1회용 · 시도 제한 5회)를 발급해 Android 앱 토큰 칸에서 자동으로 페어링(`POST /api/pair`)하고, `AppUpdater` 다운로드 자산 호스트를 `objects.githubusercontent.com` · `release-assets.githubusercontent.com` 정확 일치로 축소(`DOWNLOAD_URL_MAX = 2048`, 실제 GitHub 302 `Location` 통과)하며, `UpdateCenter.startCheck` 런타임 예외 시 실패 시각·`last_ok=false`·사유를 기록하고 업데이트 카드에 `[주소 복사]`·`[공유]`·대기 APK SHA-256 전문 접이식을 더한 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·기존 `/api/*` 계약은 그대로입니다.

### 1) 짧은 6자리 일회용 페어링 코드 (PC `/setup` · `POST /api/pair` · Android 토큰 칸)
- **`core.PairingCodes`**: `/setup` GET마다 새 6자리 코드 발급(`"%06d"`, 앞자리 0 유지). 만료 120초(`PAIR_CODE_TTL_S`) · 1회용(`code_used`) · 시도 제한 5회(`code_attempts_exceeded`). 새 코드는 이전 코드를 즉시 무효화하고 방금 쓴/소진한 코드는 다시 발급하지 않습니다. `hmac.compare_digest` 비교, 한 잠금 안 상태 변경으로 동시 2회 성공 불가.
- **`POST /api/pair`**: `{"code":"012345"}`(문자열만; JSON 숫자는 400 `invalid_code_format`). 성공 200 `{"ok":true,"token":…,"version":"0.1.22","server":…}`. 틀림 403 `invalid_code` + `attemptsLeft`, 만료/사용/소진 403 `code_expired` / `code_used` / `code_attempts_exceeded`. (JVM `HttpURLConnection`이 POST 401 응답 본문을 버리는 문제를 피해 403.) `/api/pair`의 403이 `AuthThrottle` 실패로 집계(10회/60초 → 429 `too_many_attempts` + `Retry-After`). `features`/`capabilities`에 `pair_code`.
- **`/setup` 페이지**: 6자리 코드 패널 · 2분 카운트다운 · `[새 6자리 코드 받기]`. HEAD는 상태를 바꾸지 않으며 GET과 Content-Length가 같습니다. 루프백/`no_lan`에서는 QR처럼 숨김.
- **Android 앱**: 토큰 칸에 6자리 숫자를 넣고 연결하면 `POST /api/pair`로 교환 후 받은 토큰을 마스킹된 토큰 칸에 채워 정상 연결로 진행. 6자리 코드는 토큰으로 저장하지 않으며 실패는 토큰 칸 아래 인라인 오류(`ACCESSIBILITY_LIVE_REGION_POLITE`)로 표시(틀림+남은 횟수·만료·사용·소진·형식·구버전 서버·레이트 리밋·네트워크). `PairingCode` 순수 Java 규칙 추가, `RemoteLink.tokenProblem`은 정확히 6자리만 페어링 코드로 허용, `configured()`는 6자리 코드를 연결된 토큰으로 보지 않음.

### 2) `AppUpdater` 자산 호스트 축소 · `DOWNLOAD_URL_MAX = 2048` (PadCTS v1.3.3 · PayCal v0.4.8 · PadGuard v0.2.8 교차 패치)
- `*.githubusercontent.com` 와일드카드 제거 → `objects.githubusercontent.com` · `release-assets.githubusercontent.com` 정확 일치만 허용(`raw.githubusercontent.com`·`camo.githubusercontent.com` 등 거부).
- 체크 URL·태그 `Location`·릴리스 페이지·다운로드 홉 길이 상한을 `DOWNLOAD_URL_MAX = 2048` 상수로 통일. 실제 GitHub 302 `Location`(약 945자) 통과를 라이브 검증.

### 3) `UpdateCenter.startCheck` 실패 기록 · 업데이트 카드 마무리
- 체크 중 런타임 `Throwable`에도 `last_check_ms`·`last_ok=false`·`last_error` 저장(재시도 간격 보호).
- 업데이트 카드 `[주소 복사]`·`[공유]`(사용 직전 `isAllowedReleasePageUrl` 재검증) · 대기 APK SHA-256을 짧은 8…6 요약과 `[SHA-256 전문 보기]/[SHA-256 접기]` 토글(`UpdateCenter.shaExpanded`)로 정리.

### 4) `Lang`/포맷 단일 패스 점검 · 심층 감사
- `Lang.format` 단일 패스 확인 및 새 `pair_err_*` 문구 `{1}` 치환 테스트. PC 서버·PWA 포맷 경로도 순차 재치환 없음 확인.
- 6자리 코드 응답이 코드일 때 무한 교환 루프를 막도록 `PairingCode.parse`가 실제 토큰만 채택. `--token` 6자리 거부 안내 문구 정리.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.22`, `AppUpdater.USER_AGENT PadRemote/0.1.22`, manifest `versionCode 32`/`versionName 0.1.22`, `padremote_core.py VERSION 0.1.22`, `sw.js` 캐시 `padremote-v0.1.22`, `APP_VERSION 0.1.22`. 권한 정확히 4개·기존 서명키(`f6f996…19d2`) v3-only·순수 단색 배경·접이식 설정·6개 언어 README·용량 표기 `KB`/`MB`/`GB` 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.22 additions` · 이 항목 · `docs/releases/v0.1.22.md` 갱신.

## 변경점 (v0.1.21) — 다운로드 검증 · 서명 지문 · 릴리스 노트 접기 · 심층 감사 (31번째 릴리스)

**업데이트 다운로드 URL·HTML 태그 경로 검증을 강화하고, 업데이트 카드에 긴 릴리스 노트 접기/펼치기 · 서명 키 지문 요약 · `[릴리스 페이지 열기]` · 십진 용량 경계 승격을 더했으며, 하단바 드래그 시작 이중 햅틱 · 숫자 초안 정리 · 위젯 대상/만료 상태 · 중복 탭 · `SINGLE_TOP` 위젯 Intent · PC 서버 `--host "[::1]"` 바인드 버그를 수정한 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·프로토콜은 그대로입니다.

### 1) `AppUpdater` 다운로드·HTML 태그 검증 강화 · 서명 지문 · 릴리스 노트 접기 (PadCTS v1.3.2 · PadGuard v0.2.7 교차 패치)
- **`isAllowedDownloadUrl` 강화**: 앞뒤 공백 불일치·2,048자 초과 거부, `hasUrlSafeChars`(제어·공백·역슬래시·FORMAT 거부), `hasSafePath`(점 세그먼트 `..`/`.`, `%2e` 퍼센트 인코딩 거부). `github.com`은 `/WaraGe/PadRemote/releases/download/…`만, `api.github.com`은 `/repos/WaraGe/PadRemote…`만 허용하고 `*.githubusercontent.com` 자산 URL도 경로 리터럴을 검사합니다(`.apk.sha256` 포함).
- **`downloadBytes(url, allowed)` + `MAX_REDIRECT_HOPS`(5홉)**: 주입한 홉 정책을 첫 URL과 모든 리다이렉트 `Location`에서 연결 전에 검사합니다. 로컬 HTTP 서버로 허용/상대 리다이렉트/금지 경로/`file://`/5홉 루프/무연결 차단을 검증합니다. `fetchLatestApi`·`downloadToPartFile`도 같은 상수를 사용합니다.
- **HTML 태그 경로 변형 구멍 수정**: `tagFromMetaUrl`과 링크 스캐너(`isAllowedTagUrlPrefix`)가 이 저장소의 경로(`/releases/tag/…`, `/WaraGe/PadRemote/releases/tag/…`, `https://github.com/WaraGe/PadRemote/releases/tag/…`)만 채택합니다. 이전에는 다른 저장소·다른 호스트의 절대 URL이 `//`만 아니면 최신 태그로 채택될 수 있었습니다. `isAllowedCheckUrl`·`isAllowedTagLocation`은 앞뒤 공백 불일치도 거부합니다.
- **`shortFingerprint`**: 64-hex SHA-256을 앞 8자리 `…` 뒤 6자리로 요약하고 아니면 `""`. 업데이트 카드에 설치된 앱·대기 APK의 서명 키 지문을 표시합니다(`UpdateCenter.installedSignerFingerprint`/`pendingSignerFingerprint`).
- **`notesCollapsible`/`notesFull`**: 정제된 릴리스 노트가 140자 요약보다 길면 `더 보기`/`접기` 버튼을 표시하고 펼치면 여러 줄 노트(최대 4,000자)를 보여 줍니다. 펼침 상태는 `UpdateCenter.notesExpanded`에 저장합니다.
- **`formatBytes` 경계 승격**: 999,999 B가 `1000.00 KB`로 보이던 문제를 고쳐 반올림이 1000.00이면 단위를 올립니다(`1.00 MB`). 십진 `B/KB/MB/GB/TB`만 사용합니다.
- **`[릴리스 페이지 열기]`**: `AppUpdater.releasePageUrl`/`isAllowedReleasePageUrl`이 이 저장소의 https 릴리스 페이지만 허용하고, 열 수 없으면 주소를 클립보드에 복사합니다.

### 2) 하단바 · 숫자 입력 교차 패치
- **`LiquidGlassTabBar`**: 드래그를 시작하는 첫 `ACTION_MOVE`에서 `ACTION_DOWN` 햅틱 위에 경계 햅틱이 겹치던 이중 진동을 `wasDragging`으로 막았고, NaN뿐 아니라 무한대 좌표도 거부합니다.
- **`NumberRules`**: 초안 글자를 `draftText`로 숫자·빼기·공백만 남기고 **공백을 제거한 뒤** 12자로 자릅니다. `MainActivity.NumField`도 정리된 글자를 저장합니다. `-0`/`-000` 같은 부호 있는 0은 `not_number`로 거부되어 0으로 적용되지 않습니다.

### 3) 홈 화면 위젯 안정화 · 위젯 Intent
- **`HomeWidget.targetIdentity`**: 프로필 id + 호스트 + 포트 + 토큰 다이제스트와 저장 시각을 기록해 위젯 PC 변경·주소/토큰 수정 뒤 이전 PC의 상태·핑이 남지 않고, 요청 도중 대상이 바뀌면 늦게 온 응답을 버립니다.
- **만료 진행 상태**: 프로세스가 요청 도중 종료되어 `전송 중…`/`확인 중…`이 남는 문제를 `IN_FLIGHT_STALE_MS`(60초)로 해결했습니다.
- **중복 탭 방어**: 미디어 위젯은 전송 중 두 번째 탭(예: 재생/일시정지 두 번)을 버립니다. 상태 위젯도 확인을 겹쳐 보내지 않습니다.
- **위젯 Intent**: 상태 위젯 탭에 전용 action `HomeWidget.ACTION_OPEN_SETTINGS`과 `FLAG_ACTIVITY_SINGLE_TOP`을 넣어 앱이 열려 있으면 `onNewIntent`로 연결·설정 탭만 전환합니다. `MainActivity`는 action과 extra가 모두 맞을 때만 처리합니다. 미디어 위젯 앱 열기도 `SINGLE_TOP`을 씁니다. 새 권한 0.

### 4) PC 서버(Python) `--host "[::1]"` 바인드 수정
- `make_server`가 `core.canonical_bind_host(host)`(대괄호 제거, IPv6 압축)로 바인드해 `[::1]`이 `Name or service not known`으로 실패하던 문제를 고쳤습니다. AccessPlan·배너·`/setup`·QR 주소는 그대로입니다.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.21`, `AppUpdater.USER_AGENT PadRemote/0.1.21`, manifest `versionCode 31`/`versionName 0.1.21`, `padremote_core.py VERSION 0.1.21`, `sw.js` 캐시 `padremote-v0.1.21`, `APP_VERSION 0.1.21`. 권한 정확히 4개·기존 서명키(`f6f996…19d2`) v3-only·순수 단색 배경·접이식 설정·6개 언어 README·용량 표기 `KB`/`MB`/`GB` 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.21 additions` · 이 항목 · `docs/releases/v0.1.21.md` 갱신.

## 변경점 (v0.1.20) — 1×1 연결 상태 위젯 · 숫자 초안 보존 · 하단바 교차 패치 · 업데이트 카드 요약 (30번째 릴리스)

**홈 화면 1×1 연결 상태 위젯(`/api/status` 핑 ms · `연결 확인 필요`, 탭하면 앱 연결·설정)을 추가하고, 입력 중/범위 밖 숫자 초안 보존, 하단바 탭·멀티터치·햅틱·NaN 교차 패치, 업데이트 카드 릴리스 노트 요약·APK 크기·대기 APK 메타, 짧은 6자리 페어링 코드 명시 오류를 반영한 릴리스입니다.** 4개 권한·기존 서명키(v3-only)·프로토콜은 그대로입니다.

### 1) 1×1 홈 화면 연결 상태 위젯 (Android · `HomeWidget` · `StatusWidgetProvider`)
- **1×1 표시**: 고른 PC 한 대의 `/api/status` 응답 시간(`12 ms`) 또는 응답이 없으면 `연결 확인 필요`, 미선택 `위젯 PC를 선택하세요`, 삭제/토큰 없음 `PC를 다시 설정하세요`. 대상 PC는 미디어 위젯과 같은 `홈 화면 위젯 PC`(프로필 id)라 앱의 현재 연결이 바뀌어도 따라가지 않습니다.
- **탭하면 앱 연결·설정으로 이동**: 1×1 탭은 `MainActivity`를 연결·설정 탭으로 열고(`EXTRA_OPEN_SETTINGS`), 앱이 한 번의 `/api/status` 확인(`StatusWidgetProvider.checkAll`)을 요청해 위젯을 새로 고칩니다. 위젯 배치/업데이트 때도 한 번 확인하며, 대기열·재시도는 없습니다(다음 시도는 다음 탭).
- 새 권한 0(비공개 `receiver`, 기존 `INTERNET`/`ACCESS_NETWORK_STATE`만 사용), 레이아웃 `res/layout/padremote_status_widget.xml`, `res/xml/padremote_status_widget_info.xml`(targetCellWidth/Height 1, min 40dp, updatePeriodMillis 0), 6개 언어 문자열.

### 2) 숫자 입력 초안(`NumberRules.Draft`) 보존 · NumberPicker 조용한 클램프 차단
- 입력 중이거나 범위 밖인 글자(빈 칸·`70000` 등)와 인라인 오류를 `onPause`, 화면 재생성(테마·회전), 언어 전환(`render`) 뒤에도 그대로 복원합니다. 초안은 `numDrafts`(필드 id: `port_conn`, `cursor_sens`, `scroll_sens`, `volume`, `dock_opacity`, `card_opacity`)에 저장되고 유효해지는 순간(직접 입력·±1·피커·슬라이더) 지워지며, 유효하지 않으면 절대 적용되지 않습니다. `onSaveInstanceState`에도 `numDraft:*`로 실려 프로세스 종료 뒤에도 유지됩니다.
- `NumberPicker` 내부 EditText가 포커스를 잃을 때 범위 밖 값이 조용히 클램프(예: `70000` → `65535`)되던 것 → 기존 포커스 리스너를 감싸 거부된 값은 글자와 오류를 유지하도록 수정.

### 3) 교차 패치 (PadCTS v1.3.0 · PadFont v1.3.0 · SmoothOS v0.3.9)
- **하단바 `LiquidGlassTabBarModel`**: `isTapWithin`(바 밖에서 손을 떼거나 슬롭을 넘긴 탭은 선택하지 않음), `scaleRectInside`/`scaledIndicatorRect`(1.07× 확대 알약을 캡슐 안으로 클리핑), `crossedBoundary`(같은 칸 안 이동 1.1→1.9는 경계가 아니라 햅틱 없음 — PadFont v1.3.0 수정), `BOUNDARY_HAPTIC_MIN_MS`(45ms 스로틀), `indexAtX` NaN/0폭 → −1, `emphasisScale(NaN)` → 1. `LiquidGlassTabBar`는 `ACTION_POINTER_UP`에서 누름을 취소하고(`suppressTap`), 드래그 경계 햅틱과 클리핑된 알약 스케일을 적용합니다.
- **`AppUpdater`**: `isAllowedCheckUrl` 경로를 이 저장소(`/repos/WaraGe/PadRemote/…`, `/WaraGe/PadRemote/…`)로 제한하고 `hasSafePath`(점 세그먼트 `..`/`.`·비허용 문자 거부) 추가, `isAllowedTagLocation`은 루트 상대/`https://github.com` 모두 `/WaraGe/PadRemote/releases/tag/…`만 허용(다른 저장소 경로·protocol-relative `//evil` 차단), HTML 메타 URL의 `//host`도 거부.
- **업데이트 카드**: `AppUpdater.summarizeLine`(정제된 릴리스 노트를 ` · ` 한 줄로, 서로게이트 안전 절단), `AppUpdater.formatBytes`(십진 `B/KB/MB/GB/TB`만), `UpdateCenter.latestApkSize`(체크 성공 시 APK 자산 크기 저장), `UpdateCenter.PendingMeta`/`pendingMeta`(`getPackageArchiveInfo`로 대기 APK의 버전·버전 코드·minSdk·크기). 카드에 릴리스 노트 요약(최대 140자)·`최신 APK 크기`·`대기 APK: v… · 버전 코드 … · minSdk … · … MB` 표시.

### 4) 짧은 6자리 페어링 코드 검증/안내 (프로토콜 범위 밖 → 명시 오류)
- 6자리 짧은 코드 페어링 교환은 일회용 코드 발급·만료·시도 제한이 필요한 새 프로토콜이라 이번 릴리스 범위 밖으로 두고, **대신 명시적 오류로 안내**합니다: 앱 `RemoteLink.tokenProblem`(6자리 이하 숫자 코드 → `token_err_short_code`, 16자 미만 `too_short`, 128자 초과 `too_long`, `-_.~` 밖 `chars`)과 PC 서버 `core.token_problem`/`--token` 검증(`Short numeric pairing codes are not supported yet … 6-digit …`, 종료 코드 2). 토큰은 끝까지 문자열로만 다뤄 `012345` 같은 **앞자리 0을 유지**합니다.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.20`, `AppUpdater.USER_AGENT PadRemote/0.1.20`, manifest `versionCode 30`/`versionName 0.1.20`, `padremote_core.py VERSION 0.1.20`, `sw.js` 캐시 `padremote-v0.1.20`, `APP_VERSION 0.1.20`. 권한 정확히 4개·기존 서명키(`f6f996…19d2`) v3-only·순수 단색 배경·접이식 설정·6개 언어 README·용량 표기 `KB`/`MB`/`GB` 유지.
- 6개 언어 README · `pc-server/README.md`의 `## v0.1.20 additions` · 이 문서 · `docs/releases/v0.1.20.md` 갱신. 새 파일: `StatusWidgetProvider.java`, `res/layout/padremote_status_widget.xml`, `res/xml/padremote_status_widget_info.xml`.

## 변경점 (v0.1.19) — 홈 화면 미디어 위젯 · 숫자 입력칸 통일(피커·−/+·직접 입력·범위 오류) · 교차 감사 (29번째 릴리스)

**안드로이드 홈 화면에 미디어 위젯(이전 · 재생/일시정지 · 다음 — 고른 PC 한 대만)을 추가하고, 앱 안의 모든 숫자 입력칸(포트·커서/스크롤 감도·볼륨·리퀴드 글래스 투명도)을 같은 방식으로 통일한 릴리스입니다.** 각 칸은 ① 눌러서 피커(NumberPicker 휠 또는 선택 대화상자) ② −/+ 1단위 스텝(휠 포함) ③ 숫자를 탭해 숫자 키패드로 직접 입력·편집할 수 있고, 허용 범위를 벗어난 값은 조용히 잘라 넣지 않고 **`잘못된 값입니다 (허용 범위: 1~65535)`** 처럼 즉시 안내한 뒤 고칠 때까지 적용·확인·연결을 막습니다. PadCTS/PadFont v1.2.8 교차 감사 항목(크리스탈 유리 `setAlpha` 알파 배율, `AppUpdater` 리다이렉트·`html_url`·릴리스 본문 정제, 가로모드 상단 바 정렬, 큰 글꼴 줄바꿈)도 함께 수정했습니다. 기능·4개 권한·기존 서명키(v3-only)·프로토콜은 그대로입니다.

### 1) 홈 화면 미디어 위젯 (Android · `HomeWidget` · `MediaWidgetProvider`)
- **2×1 미디어 카드**: 대상 PC 이름 + 상태 줄 + 세 버튼(이전 · 재생/일시정지 · 다음). 화면 잠금·종료·클립보드는 위젯에 넣지 않았고 새 서버 명령도 없습니다(기존 `/api/media` 그대로).
- **PC 한 대를 명시적으로 선택**: 연결 · 설정 → 저장된 PC 안의 `홈 화면 위젯 PC`에서 고르고 프로필 id로 저장합니다. 앱에서 다른 PC를 연결해도 위젯 대상은 바뀌지 않으며, 프로필이 삭제되거나 토큰이 사라지면 다른 PC로 넘어가지 않고 `PC를 다시 설정하세요`를 보여 줍니다.
- **연결 확인 필요**: 위젯을 누르면 한 번만 요청하고, 응답이 없거나 실패하면 `연결 확인 필요`로 바뀝니다. 대기열·재시도가 없어 연결이 돌아와도 실패했던 키를 뒤늦게 보내지 않습니다.
- **6개 언어**: 위젯 버튼·상태·대상 안내 문자열을 앱과 같은 6개 언어 표로 제공합니다.

### 2) 모든 숫자 입력칸 통일 (`NumberRules` · `NumField` · `showNumberPicker`)
- **점검/적용한 칸**: ① 연결 그룹 **포트**(1~65535) ② PC 프로필 편집 대화상자의 **포트** ③ 트랙패드 **커서 감도**(20~300%) ④ **스크롤 감도**(20~300%) ⑤ 미디어 탭 **볼륨**(0~100%) ⑥ 리퀴드 글래스 **하단 바 투명도**(0~100%) ⑦ **카드 투명도**(0~100%) — 날짜·시간 칸은 이 앱에 없습니다.
- **세 가지 입력 방식**: 모든 칸이 `[−] [숫자 입력칸] (단위) [+] [선택]` 줄로 바뀌었습니다. −/+는 1단위, 숫자 입력칸은 탭하면 숫자 키패드가 열리고(select-all), `선택`은 `NumberPicker` 휠 대화상자를 엽니다. 휠의 숫자 자체도 `FOCUS_AFTER_DESCENDANTS`로 직접 편집할 수 있고(차단 없음), 대화상자에는 −/+, 직접 입력칸, `취소`/`확인`이 있습니다.
- **명시적 범위 오류**: `NumberRules.parse`는 ASCII 숫자만 허용하고 빈 값·숫자 아님·범위 초과를 구분해 `값을 입력하세요` / `숫자만 입력하세요` / `잘못된 값입니다 (허용 범위: 1~65535)`를 6개 언어로 표시합니다(인라인 오류 줄은 `ACCESSIBILITY_LIVE_REGION_POLITE`). 범위 밖 값은 절대 조용히 클램프되지 않으며, 직접 입력칸·`NumberPicker` 내부 EditText·`확인` 버튼 모두에서 검증하고 유효해질 때까지 적용하지 않습니다. 포트가 잘못되면 연결·연결 테스트·원터치 복구가 같은 안내와 함께 막히고, 예전의 조용한 `8765` 폴백은 없어졌습니다.
- **PWA 동일 적용**: 포트·감도(트랙패드/설정 두 곳)·볼륨·투명도 슬라이더(step 1)마다 `−`/숫자 입력칸/`+`/`선택` 줄과 인라인 오류를 넣었고, 선택 대화상자(스텝·직접 입력·확인)를 추가했습니다. 포트가 범위 밖이면 `잘못된 값입니다 (허용 범위: 1~65535)`를 보여 주고 연결·연결 테스트·원터치 복구·실행 명령 복사를 막습니다.

### 3) 교차 감사 수정 (PadCTS/PadFont v1.2.8 · PadRemote 추가 발굴)
- **`LiquidGlassDrawable.setAlpha()` 알파 덮어쓰기**: 모든 Paint에 `setAlpha(alpha)`를 그대로 넣어 반투명 유리 채움(0x24/0x3D)·림·렌즈·헤어라인 알파를 255로 덮어쓰던 버그 → 이제 `UiSpec.scaleAlpha`/`scaleColorAlpha`로 기본 알파에 **곱하는 배수**로 동작합니다. `setAlpha(255)`로 되돌리면 원래 반투명 값이 정확히 복원되고, 그림자 레이어 알파와 소프트웨어 렌더링 불투명 폴백도 같은 배율을 따릅니다.
- **`AppUpdater` URL·리다이렉트 검증**: 새 `isAllowedCheckUrl`(https + `api.github.com`/`github.com`, user-info·비표준 포트·백슬래시·제어/포맷 문자 거부), `fetchLatestApi`의 수동 5홉 리다이렉트 추적(각 홉 검증, 위반 시 `blocked redirect`, 5홉 초과 `too many redirects`), `fetchLatestTag`의 `isAllowedTagLocation`(루트 상대 또는 https GitHub `/releases/tag/…`만), `parseReleaseJson`의 `html_url` 필터, `UpdateCenter.latestUrl()` 읽기 재검증, `isAllowedDownloadUrl`(GitHub 릴리스 호스트만, 데스크톱 테스트용 loopback 예외)로 `downloadBytes`·`downloadToPartFile`의 모든 홉 검증.
- **릴리스 본문 정제**: `TextLimits.clean`(ANSI/VT 이스케이프 고정점 제거, C0/DEL/C1, `Character.FORMAT` 전부 — bidi/제로폭/워드조이너/소프트하이픈/BOM, U+2028/U+2029 공백 접기, 서로게이트 페어 유지)을 `AppUpdater.summarizeBody`가 줄마다 적용하고 서로게이트 안전 절단을 유지합니다. `TextLimits.cut(max<=0)`·`ConnectionDiagnostics.oneLine(max<=0)`은 빈 문자열을 돌려줌을 회귀 고정했습니다(PadCTS `tail` 변형과 같은 뿌리의 점검).
- **가로모드 상단 바 정렬**: `NarrowLayout.contentLeftDp`(1280dp → 188dp, 800 → 28, 360 → 16)와 `Views.clamped`를 추가해 Android 상단 바를 페이지와 같은 960dp 가운데 정렬 컬럼 + 페이지 좌우 패딩으로 맞췄고, PWA는 `.topbar-inner`(max-width 960px)로 같은 시작선을 씁니다.
- **큰 글꼴 잘림**: 설정 아코디언 제목 3줄 허용, 좁은 STATUS 행 라벨 1.3× 초과에서 3줄, 가로배치 언어/테마 셀 1.3× 초과에서 2줄 줄바꿈(`UiScale.isLargeFont`). (`?` 도움말 버튼은 PadRemote에 없는 기능이라 해당 없음 — `자세히 보기` 행의 펼침/접힘 설명과 제목 표시는 유지.)

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.19`, `AppUpdater.USER_AGENT PadRemote/0.1.19`, manifest `versionCode 29`/`versionName 0.1.19`, `padremote_core.py VERSION 0.1.19`, `sw.js` 캐시 `padremote-v0.1.19`, `APP_VERSION 0.1.19`. 권한 정확히 4개·기존 서명키(`f6f996…19d2`) v3-only·순수 단색 배경·접이식 설정·6개 언어 README·용량 표기 `KB`/`MB`/`GB` 유지.
- 6개 언어 README · `pc-server/README.md` · 이 문서 · `docs/releases/v0.1.19.md` 갱신. 새 파일: `HomeWidget.java`, `MediaWidgetProvider.java`, `NumberRules.java`, 아이콘 외 위젯 레이아웃(`res/layout/padremote_widget.xml`, `res/xml/padremote_widget_info.xml`, 위젯 drawable 2개).

## 변경점 (v0.1.18) — 리퀴드 글래스 크리스탈 하단바 · 릴스 1·2탄 9대 공식 · 미니멀 리모트 · 심층 감사 (28번째 릴리스)

**v0.1.17의 뉴트럴 UI를 사용자 실기기 피드백에 맞춰 “서리 블러 0%의 선명한 반투명 크리스탈 유리 하단바 + Apple TV 리모트 · Things 3 · Raycast 풍 미니멀 리모트”로 전면 개편하고, 실제 버그 3건을 감사·수정한 릴리스입니다.** 기능·4개 권한·기존 서명키(v3-only)·프로토콜은 100% 그대로입니다.

### 1) 하단 플로팅 탭바 — 선명한 반투명 크리스탈 유리 (서리 블러 제거 · 불투명 선택 알약 제거)
- **사용자 피드백**: “블러 빼고 선명한 반투명 유리 + 쨍한 선택 알약, 아이폰 유리 특유의 반짝이는 테두리/렌즈 느낌” → 이어서 “선택 알약까지 전체 다 반투명으로 가자(불투명 흰/검 반전 알약 금지)”.
- **`RenderEffect` 서리 블러 0%**: Android `GlassDock`의 백드롭 RenderNode/블러와 PWA `backdrop-filter`를 모두 제거. 하드웨어 가속에서는 크리스탈 유리, 소프트웨어 렌더링에서는 불투명 폴백, 투명도 100%에서는 테두리만 남는 완전 투명(`UiSpec.glassTier` 3단계).
- **바깥 캡슐**: 낮은 알파 반투명 유리 + 1.25 dp 스펙큘러 림(상단 흰빛 1.5 dp) + 유리 조각에만 한정된 미세 렌즈 글린트.
- **선택 알약**: 불투명 반전이 아닌 한 단계 또렷한 반투명 유리(라이트 `0x24000000` / 다크 `0x3DFFFFFF`) + 흰빛 림 + 상단 렌즈 하이라이트. 선택 탭은 선명한 단색 잉크(라이트 `#111111`, 다크 `#FFFFFF`), 비선택 탭은 약 55% 알파.
- **기하·모션**: 동심원 28 − 4 = 24 dp 알약, 바 72 dp · 하단 16 dp · 최대 440 dp, 드래그 1.07× 확대(1.06–1.08 범위), 스프링(stiffness 220 · damping 16 · mass 0.8) 스냅, 탭 근처 아이콘 6% 탄력 강조, 햅틱 틱. 순수 Android Java 네이티브 `LiquidGlassTabBar`(외부 라이브러리 0) + `LiquidGlassTabBarModel`(JVM 테스트). PWA에도 같은 드래그·1.07×·오버슈트 스냅·햅틱.
- **그라데이션 0%**: 앱 배경 순수 `#FFFFFF`/`#000000`, 카드 평면 단색(라이트 `#F5F6F8` / 다크 `#141414`) + 1 dp 헤어라인. `LinearGradient` 셰이더·카드 광택·트랙 그라데이션·장식 오브 전부 제거.

### 2) 릴스 1·2탄 9대 공식 전면 적용 (`UiSpec`)
- 동심원(`안쪽 = 바깥 − 패딩`: 28−4=24, 24−16=8) · 그림자 0 dp/4 dp 두 단계 · 강조색은 핵심 CTA 1곳(`primaryButton`)만(선택 옵션은 `selectedButton` 외곽선, 키보드 타자·복구 버튼은 톤 버튼) · 아이콘 1세트(24 dp 벡터).
- 여백은 8 · 16 · 24 dp만(같은 묶음 8 dp, 묶음 사이 24 dp), 왼쪽 시작선 하나, 모든 버튼·키·프리셋·칩·선택 셀·입력란 최소 48 × 48 dp, 인접 버튼 8 dp 간격. Android와 PWA CSS를 함께 정렬.

### 3) 미니멀 리모트 전면 리디자인 (기능 100% 보존)
- **첫 화면**: 로고·큰 제목·요약문·중첩 배지 카드를 없애고 **1줄 상태 헤더(색 점 + 상태 알약 + PC 이름 · 지연 ms)** 아래에 화면 높이 약 52%(360–560 dp)의 넓은 단일 유리 터치패드, 그 아래 48 dp 알약 컨트롤 3개(좌클릭·스크롤·우클릭).
- **`자세히 보기` 아코디언**: 트랙패드의 연결 품질·원터치 복구·드래그 잠금·감도 슬라이더, 미디어 탭의 PC 전원·빠른 URL 칩·최근 보낸 항목·단축키 칩, 설정의 연결 그룹 세부(저장된 PC·MAC/WOL·상태·진단·백업·안내)를 모두 접이식으로 수납. 연결 그룹은 **IP·포트·토큰 + 연결 버튼**이 먼저 보입니다.
- **테두리 없는 섹션**: 미디어 탭의 카드 테두리·오버라인·장황한 설명문을 제거하고 알약/아이콘 그리드 중심으로 정리. 설정 그룹의 요약문 제거(그룹 아코디언 유지).
- **PWA 동일 정렬**: 상태 1줄 → 52vh 유리 트랙패드 → 알약 3버튼 → `자세히 보기`, 테두리 없는 미디어 섹션, 전원 `자세히 보기`, 연결 그룹 재배치, 순수 `#FFFFFF/#000000` + 크리스탈 도크.

### 4) 심층 버그·보안 감사 — 실제 수정 3건
- **`is_valid_bind_host` 비ASCII 우회**: `str.isalnum()`이 `"한글"`·전각 `"１２７.０.０.１"`을 통과시켰지만 `/setup` Host 가드(ASCII 전용)가 403을 내고 QR에 비ASCII가 실렸습니다. 이제 호스트 이름 라벨은 ASCII `A-Z a-z 0-9 -`만 허용(IDN은 punycode).
- **Windows 어댑터 탐지 PowerShell 오류**: `Get-NetIPAddress -AddressFamily IPv4,IPv6`는 단일 값만 받아 항상 실패→호스트 이름 폴백이었습니다. `Get-NetIPAddress | Select-Object InterfaceAlias,IPAddress,AddressState | ConvertTo-Json -Compress`로 수정.
- **`Authorization`/`Proxy-Authorization` 마스킹 누락**: `Token`/`Digest` 같은 비-Bearer 스킴에서 스킴 단어만 가리고 자격 증명을 노출하던 문제를 Android `DiagnosticReport.AUTH_HEADER`와 PWA `REPORT_AUTH_HEADER`로 줄 끝까지 `[REDACTED]` 처리(동등 수정).

### 5) 다음 버전(v0.1.19) 후보
- AI 코딩 세션 허용/거절 원탭 버튼(`ersinkoc/phonebox`, MIT 개념 참고) · USB/Wi-Fi 자동 폴백(KDE Connect 등) · 홈 화면 위젯 카드 레이아웃(1×1 연결 토글, 2×1 미디어 카드).

### 6) 버전·문서
- `RemoteProtocol.VERSION 0.1.18`, `AppUpdater.USER_AGENT PadRemote/0.1.18`, manifest `versionCode 28`/`versionName 0.1.18`, `padremote_core.py VERSION 0.1.18`, `sw.js` 캐시 `padremote-v0.1.18`, `APP_VERSION 0.1.18`. 권한 정확히 4개·기존 서명키(v3-only)·접이식 설정·6개 언어 README·용량 표기 `KB`/`MB`/`GB` 유지.
- 6개 언어 README · `pc-server/README.md` · 이 문서 · `docs/releases/v0.1.18.md` 갱신.

## 변경점 (v0.1.17) — 주소계획·마스킹 심층 감사 + 연결 중 화면 켜짐 유지 (27번째 릴리스)

**v0.1.16의 `AccessPlan`/루프백 QR 숨김을 가장자리까지 다시 감사하고, PadGuard v0.2.2에서 확인된 실제 마스킹 우회(줄바꿈·유니코드 공백·대소문자/숫자 접미 비밀 키)를 PadRemote의 Android·PWA 진단 보고서에 그대로 막았습니다.** `--host`의 IPv6 축약·존 ID·대소문자·앞뒤 공백을 정규화하고 잘못된 존(`%`, `%12/../x`)은 거부하며, `/setup`에 `/api/*`와 같은 Host/Origin/Sec-Fetch-Site 가드를 적용해 DNS 리바인딩이나 이 PC의 로컬 프록시가 루프백 피어로 토큰을 읽어 가지 못하게 했어요. `0.0.0.0`/`::`에서 Docker·WSL·VMware·Tailscale·VPN 같은 가상 어댑터가 라우팅 우선으로 잡혀도 물리 Wi‑Fi/Ethernet IPv4 뒤로 낮추고, 너무 긴 주소로 QR을 만들지 못하는 경우 `/setup`이 500 대신 주소를 보여 주며 QR만 숨기게 했어요. 연결 중에는 화면이 꺼지지 않도록 "연결 중 화면 켜짐 유지" 토글(PWA Screen Wake Lock · Android `FLAG_KEEP_SCREEN_ON`)을 추가했어요 — KDE Connect "Keep screen on while using the presenter plugin" 벤치마크입니다.

### 1) `AccessPlan`·루프백 QR 숨김 심층 감사
- **`classify_bind_host` / `canonical_bind_host`**: IPv6 전체/축약/대문자, 대괄호, IPv4-mapped(`::ffff:127.0.0.1`, `::ffff:7f00:1`), 존 ID(`fe80::1%12`), `LOCALHOST`·`localhost.`·앞뒤 공백을 모두 같은 규칙으로 분류·정규화합니다. `is_valid_bind_host`는 IPv6에만 존을 허용하고 존이 비었거나 `/`·`]`·`%`·제어 문자를 담으면(`fe80::1%`, `fe80::1%12/../x`) 거부합니다.
- **`/setup` Host/Origin 가드 (프록시·리바인딩 우회 수정)**: v0.1.16의 `/setup`은 피어 주소(`is_same_pc`)만 확인해, 이 PC에서 도는 리버스 프록시/터널이 127.0.0.1에서 연결하면 외부로 토큰 페이지가 열렸고, DNS 리바인딩 페이지는 Host 헤더가 공격자 도메인이어도 루프백 피어로 통과했어요. 이제 `_is_setup_allowed`가 `/api/*`의 `_api_guard`(Host 허용 목록·Origin 일치·`Sec-Fetch-Site: cross-site` 거부)를 먼저 통과해야 합니다. 이 PC 브라우저가 `http://127.0.0.1:<port>/setup`을 직접 여는 것은 그대로 200입니다.
- **`is_same_pc` 경계**: 대괄호·공백을 정리하고 IP가 아닌 문자열이나 빈 주소는 same-PC로 보지 않습니다. IPv4-mapped IPv6(`::ffff:192.168.0.12`)가 이 PC의 LAN 주소와 같으면 허용하는 동작은 유지합니다.
- **가상 어댑터 우선순위**: `is_virtual_adapter()`가 Docker(`docker0`, `br-…`, `veth…`), Hyper-V/WSL(`vEthernet (WSL)`, `Default Switch`), VMware/VirtualBox, Tailscale/ZeroTier/WireGuard/OpenVPN(`tun*`, `utun*`, `wg*`, `ppp*`), Teredo/ISATAP/Loopback Pseudo, 가상/터널 어댑터를 알아보고, `lan_addresses()`가 물리 어댑터를 먼저 정렬하며, `resolve_access` `0.0.0.0`/`::`에서 라우팅 우선 주소가 가상 어댑터면 물리 IPv4를 기본 주소로 고릅니다(가상 어댑터는 "다른 주소"로 남고 `/setup`·배너에 가상 어댑터 표시). 지정 `--host`는 사용자가 고른 주소이므로 그대로 씁니다.
- **QR 용량 초과 안전**: 호스트 이름·수기 토큰이 길어 페어링 URL이 QR 최대 용량(213바이트, 버전 10-M)을 넘기면 `_setup_html`이 `ValueError`로 500이 나던 것을 잡아 주소를 그대로 보여 주고 `#qrTooLong` 안내와 함께 QR만 숨깁니다. 콘솔 배너도 "Scan to pair" 머리글만 떠 있지 않게 먼저 QR을 만든 뒤 출력합니다.

### 2) 비밀 값 마스킹 심층 감사 (Android `DiagnosticReport`·`ConnectionDiagnostics` · PWA `reportRedactSecrets`)
- **줄바꿈 우회**: `DiagnosticReport.safeText`·PWA `buildDiagnosticReport`/`buildConnectionDiagnostics`가 마스킹을 먼저 하고 한 줄로 접던 순서를 **먼저 한 줄로 접고 그다음 마스킹**으로 바꿔, `token\n=abc`가 `token =abc`로 노출되던 경로를 막았습니다.
- **유니코드 공백**: 비밀 키와 구분자 사이/`Bearer`·`Basic` 뒤의 NBSP(U+00A0)·U+1680·U+180E·U+2000–U+200D·U+202F·U+205F·U+3000·U+FEFF를 수평 공백으로 인식합니다(`Cookie` + NBSP + `:` 포함). 줄바꿈은 일부러 넘지 않아 다음 줄을 삼키지 않습니다.
- **대소문자·숫자 접미·붙여 쓴 비밀 키**: `accesstoken`·`authtoken`·`refreshtoken`·`clientsecret`·`userpassword`·`idtoken`·`sessiontoken`(소문자·대문자), `token2`·`password1`·`access_token2`·`apiKey2`·`myAccessToken2`·`access_token_v2`·`client_secret_key`·`x-api-key-v2`·`token[]`, PascalCase(`AccessToken`·`XApiKey`)를 가립니다. `mytoken=5`·`MYTOKEN=5`·`tokenize`·`Secretary`·`PasswordManager`·`SessionIdle`·`privacy key note`·`session timeout`·`cookie recipe`는 그대로 둡니다.
- **공백·이스케이프 포함 따옴표 값**: `password="my secret pass"`, `token='a b c'`, 닫히지 않은 `password="abc`까지 가리고 따옴표는 유지합니다. `Cookie:`/`Set-Cookie:` 헤더는 `Cookie`와 `:` 사이에 유니코드 수평 공백을 허용하되 줄을 넘지 않습니다.
- **`ConnectionDiagnostics.build` 라벨 마스킹**: 기존 "연결 진단 복사"의 자유 입력 PC 라벨에도 같은 `redactSecrets`를 적용합니다(토큰 인자는 여전히 없음).

### 3) `AppUpdater` 엄격 파서 추가 점검
- `JsonParser.ws()`가 RFC 8259에 없는 U+FEFF를 토큰 사이 공백으로 받아주던 것을 고쳐, 문서 맨 처음 BOM 하나만 허용하고 `{"tag_name"` + U+FEFF + `:"v1"}` 같은 중간 BOM은 거부합니다.
- 같은 JSON 객체의 중복 키(`{"tag_name":"v0.1.17","tag_name":"v9.9.9"}`)를 마지막 값으로 덮어쓰지 않고 거부합니다.
- `ConnectionQuality`·`ShortcutPresets`·`RemoteProtocol`·`sw.js`를 재점검했고 기존 경계·캐시 규칙은 유지했습니다.

### 4) 자체 발굴 — 연결 중 화면 켜짐 유지 (KDE Connect 벤치마크)
- 출처: KDE Connect Bug 520877 "[Presentation remote] Keep screen on option" / commit `a0b714e0` "Keep screen on while using the presenter plugin" — Android `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`으로 발표 리모컨 사용 중 화면이 꺼지지 않게 함.
- **Android**: `RemotePrefs.KEY_KEEP_AWAKE`(기본 ON)와 `MainActivity.applyKeepAwake()` — 연결되고 화면에 있을 때만 `FLAG_KEEP_SCREEN_ON`을 붙이고, 연결 해제·앱 이탈·토글 OFF에서 지우는 새 권한 없는 토글 "연결 중 화면 켜짐 유지"를 설정 → 트랙패드 동작에 추가(6개 언어).
- **PWA**: `settings.keepAwake`(기본 ON) 토글 `#setKeepAwake` + `navigator.wakeLock.request("screen")` (Screen Wake Lock API, 추가 권한 없음) — 연결 중이고 탭이 보일 때만 잡고, 연결 해제·탭 숨김·토글 OFF에서 `release()`; `visibilitychange`에서 다시 잡습니다. 미지원 브라우저에서는 조용히 아무 일도 하지 않습니다.

### 5) 버전·문서
- `RemoteProtocol.VERSION 0.1.17`, `AppUpdater.USER_AGENT PadRemote/0.1.17`, manifest `versionCode 27`/`versionName 0.1.17`, `padremote_core.py VERSION 0.1.17`, `sw.js` 캐시 `padremote-v0.1.17`, `APP_VERSION 0.1.17`. 권한 정확히 4개(`INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지, 순수 단색 배경·접이식 설정·글꼴 배율 상한·실시간 리핏 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.17.md` 갱신 (JVM 7,200체크 + Python 332테스트).

## 변경점 (v0.1.16) — 실제 접속 가능한 주소만 안내 + 루프백 QR 숨김 (26번째 릴리스)

**PC 서버가 콘솔 배너·`/setup` 페이지·페어링 QR·브라우저 자동 열기에 서로 다른 주소를 쓰던 문제를 하나의 주소 결정(`AccessPlan`)으로 통일하고, 실제로 접속할 수 없는 주소는 안내하지 않게 한 릴리스입니다.** `--host 127.0.0.1`·`::1` 같은 루프백 전용 바인딩에서는 자동 감지된 LAN IP를 배너/QR에 내보내던 것(이슈 #1)을 고쳐 **"이 PC에서만 접속 가능"** 안내만 표시하고 원격 페어링 QR을 숨겸니다(LAN 접속 가능 문구 없음). `--host <LAN IP>`처럼 특정 인터페이스를 지정하면 자동 감지된 다른 IP 대신 그 주소를 우선 사용하고, `0.0.0.0`/`::` 전체 인터페이스에서는 경로 우선 LAN 주소를 골라 여러 어댑터(Wi-Fi·이더넷·VPN 등)를 이름과 함께 구분해 보여 줍니다. 설정 페이지는 이 PC의 주소로 열리는 경우(자기 자신의 LAN IP)에도 허용되도록 했으며, 토큰·`/api/*` 경로·Android 클라이언트 호환은 그대로 유지합니다.

### 1) 주소 결정 통일 (`padremote_core.AccessPlan`)
- **새 `classify_bind_host`·`resolve_access`·`AccessPlan`**: `--host`를 `loopback`(127.0.0.0/8, ::1, localhost) / `any`(0.0.0.0, ::) / `specific`(지정 주소·호스트 이름)으로 분류하고, 배너·`/setup`·QR·브라우저 자동 열기가 모두 같은 계획의 `local_url`·`remote_url`·`setup_url`을 읽어요.
- **루프백 전용 바인딩**: `remote_host`가 없어 페어링 URL·QR을 만들지 않고, 배너와 `/setup`은 "이 PC에서만 접속 가능"과 이 PC 전용 URL(`http://127.0.0.1:port/?token=…` / `http://[::1]:port/?token=…`)만 보여 줘요. `qr.qr_svg`·`qr.qr_console` 호출 자체를 하지 않고(LAN IP·"LAN only" 문구 없음), 설정 페이지 도움말도 `--host 0.0.0.0` 또는 PC Wi-Fi 주소로 다시 실행하는 안내로 바뀝니다.
- **특정 인터페이스 지정**: `--host 192.168.0.5`(또는 `fe80::1%12`)를 주면 자동 감지 LAN IP가 달라도 그 주소가 Listening·Pairing URL·QR·Host/Port·setup URL에 모두 사용되고, 다른 어댑터 주소는 "다른 주소"로만 나열돼요.
- **전체 인터페이스(0.0.0.0 / ::)**: `padremote_win.lan_addresses()`(Windows `Get-NetIPAddress` PowerShell JSON, Linux/macOS `socket.if_nameindex`+ioctl+/proc/net/if_inet6, 실패 시 호스트 이름 조회)로 어댑터 이름과 주소를 모으고, 라우팅이 고른 IPv4(`local_ip()`)를 우선 선택해 IPv4 우선으로 나머지 주소를 나열해요. LAN 주소를 하나도 못 찾으면 v0.1.9의 "LAN IP를 찾지 못했어요" 경고를 유지하면서 QR을 숨겁니다.
- **여러 어댑터 구분**: 배너의 `Network addresses` 줄과 `/setup`의 "이 PC의 네트워크 주소 (N개)" 목록이 각 주소의 페어링 URL·어댑터 이름·역할(기본 주소 / 다른 주소)을 함께 보여 줘요(360px에서도 줄바꿈, `.setup-addresses`).
- **설정 페이지 접근**: `/setup`은 이제 루프백 피어뿐 아니라 **이 PC 자신의 주소**(`AccessPlan.is_same_pc`: 바인딩 주소·어댑터 주소)에서도 열려요 — `--host <LAN IP>`에서 브라우저 자동 열기가 실제로 그 주소(`plan.setup_url`)로 열리면 연결 원본 주소가 PC의 LAN IP가 되기 때문이에요. 같은 Wi-Fi의 휴대폰 주소는 계속 403 `loopback only`입니다.
- **브라우저 자동 열기**: `webbrowser.open` 대상이 하드코딩된 `http://127.0.0.1:<port>/setup`에서 `plan.setup_url(port)`로 바뀌어 바인딩 주소(`::1`, 지정 LAN IP, 또는 0.0.0.0 → 127.0.0.1)에 맞춰요.

### 2) 버전·문서와 호환
- `RemoteProtocol.VERSION 0.1.16`, `AppUpdater.USER_AGENT PadRemote/0.1.16`, manifest `versionCode 26`/`versionName 0.1.16`, `padremote_core.py VERSION 0.1.16`, `sw.js` 캐시 `padremote-v0.1.16`, `APP_VERSION 0.1.16`. 권한 정확히 4개(`INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지.
- **호환 유지**: 토큰 형식·설정 파일·`/?token=` 페어링 URL 형식·`/api/*` 요청/응답·Android 클라이언트 `RemoteLink`/`RemoteProtocol`은 바뀌지 않았어요. 기존 `print_banner(host, …)`·`make_server()` 호출은 호스트 문자열을 받아 같은 계획으로 변환합니다.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.16.md` 갱신.

## 변경점 (v0.1.15) — 지연 범위·고정 단축키 칩 관리 + 교차 보안 감사 (25번째 릴리스)

**PC 연결 품질 줄이 최근 성공 표본의 최소~최대 지연 범위와 흔들림(지터)·표본 수를 함께 보여 주고, 고정한 내 단축키 칩을 한눈에 보고 원탭으로 해제하거나 전체 초기화하는 릴리스입니다.** `평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)`처럼 최근 5회 표본의 범위·흔들림·개수를 덧붙이고(표본 2개 미만일 때는 요약만 유지, Remotle 연결 통계 Jitter 벤치마크), 내 단축키 칩 위에 `고정한 단축키 3/8 · 순서: Enter → Esc → Ctrl+C` 상태 줄과 `칩 편집 (원탭 해제)`·`전체 초기화`(불투명 확인 창) 흐름을 넣었어요(Android·PWA). 교차 보안 감사로 진단 보고서가 `accessToken=`·`refreshToken=`·`clientSecret=`·`idToken=`·`myPassword=`·`sessionId=`·`xApiKey=`·`privateKey=` 같은 lowerCamelCase 비밀 키를 가리고(`mytoken=`·`privacy key`는 유지), `AppUpdater`가 숫자 없는 태그(`"v"`·`"vv"`·`"v-"`·`"v."`)를 거부하며(`isVersionToken`), `RemoteProtocol.serverVersion`도 같은 검증으로 가짜 서버 버전을 `COMPAT_OK`로 오보고하지 않아요. 추가 발굴로 `ConnectionQuality.addSample`이 잘못된 RTT에서 오래된 표본을 잃던 버그, PWA `qualityValidSamples`의 `null`→0ms 변환, PWA `api()`/`recoveryProbe` RTT 타이밍이 UI 작업까지 포함하던 문제를 고쳤어요.

### 1) 고정 단축키 칩 관리 개선 (Android · PWA)
- **상태 줄**: `chips_key_status` — `고정한 단축키 {1}/{2} · 순서: {3}`(6개 언어). Android는 `Views.caption`(줄바꿈 안전, 말줄임 없음), PWA는 `#keyChipStatus`(`overflow-wrap: anywhere`).
- **원탭 해제 편집 모드**: Android `chipEditMode`(인스턴스 상태 저장)·`removeKeyChipOneTap`·`칩 편집 (원탭 해제)`/`편집 끝내기` 버튼, 편집 모드에서 칩은 `✕ 이름`(위험 색)으로 바뀌어 누르면 확인 없이 바로 해제돼요. PWA는 칩의 `×` 버튼이 이미 원탭 해제로 동작해요.
- **전체 초기화**: Android `confirmResetKeyChips`(불투명 확인 창, `QuickChips.clearKeys`로 단축키 칩만 제거·URL 칩 유지), PWA `#keyChipReset` → 공용 확인 모달 `openConfirmDialog`(PC 전원 확인과 같은 불투명 `#confirmBackdrop`).
- **배치**: Android `Views.actions`(폰 세로 스택 / 태블릿 가로 420dp 행), PWA `.chip-manage` + 360px 규칙(버튼 `flex: 1 1 auto`).

### 2) PC 연결 품질 기록 확장 — 지연 범위·흔들림·표본 수 (Android · PWA)
- `ConnectionQuality.minMs`·`maxMs`·`sampleCount`·`jitterMs` 추가, `baselineNote`가 `평소 12ms (8~19ms · 흔들림 3ms · 표본 5개)` / 스파이크 `평소보다 느림 (평소 13ms · 12~14ms · 흔들림 2ms · 표본 3개)`를 돌려줘요(`quality_typical_range`·`quality_spike_range`, 6개 언어). 표본 2개 미만은 요약만.
- PWA `qualityMin`·`qualityMax`·`qualityJitter`·`qualityBaselineNote` 같은 규칙. 벤치마크: Remotle Connection Status의 "Delay … with its typical value"와 "Jitter — how much the delay varies, in milliseconds".

### 3) 교차 보안·파서 정밀 감사
- **`DiagnosticReport.CAMEL_SECRET_PAIR` / PWA `REPORT_CAMEL_SECRET`**: 대소문자 구분 규칙을 `KEY_VALUE_SECRET`보다 먼저 적용해 `accessToken=`·`refreshToken=`·`clientSecret=`·`idToken=`·`myPassword=`·`sessionId=`·`xApiKey=`·`privateKey=`(JSON 따옴표 키 포함)를 `[REDACTED]`로 가려요. `mytoken=5`·`privacy key note`·`tokenize` 같은 평범한 소문자 말은 그대로 둬요. PWA는 lookbehind 없이 앞 문자를 캡처해 되돌려요(구형 Safari 안전).
- **`AppUpdater.isVersionToken`**: 정규화한 버전이 비지 않고 64자 이하, 릴리스 태그 문자(`a-z A-Z 0-9 . _ - +`)만 쓰며 ASCII 숫자를 1개 이상 포함해야 해요. `parseReleaseJson`·`fallbackRelease`·`apkFileName`(빈 문자열 반환)·`pickApkAsset`이 `"v"`·`"vv"`·`"v-"`·`"v."`·`"v+"`를 거부해요.
- **`RemoteProtocol.serverVersion` / `serverCompatibility`**: `isVersionToken`로 검증하고 앞 `v`를 떼어 정규화해요 — 숫자 없는 서버 버전이 `COMPAT_OK`로 오보고되던 것 수정. PWA `noteServerVersion`도 `isServerVersionToken`으로 같은 검증.
- **Android `ConnectionQuality.addSample`(추가 발굴)**: 음수 RTT를 받을 때 새 표본을 넣지 않으면서 오래된 표본을 지워 5→4개로 줄이던 버그를 고쳤어요.
- **PWA `qualityValidSamples` / `recordRttSample`(추가 발굴)**: `Number(null)`·`Number("")`·`Number(false)`가 0/1ms 표본이 되던 타입 변환을 막아 실제 `number`만 받아요(Android와 동일).
- **PWA RTT 측정(추가 발굴)**: `api()`가 fetch+JSON 왕복만 재어 돌려주는 `r.ms`를 `pingNow`·`testConnection`·`connConnect`가 사용하고, `recoveryProbe`는 스스로 타이밍해 `runOneTapRecovery`가 `s.ms`만 사용해요 — UI 저장·렌더 시간이 RTT에 섞이지 않아요.

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.15`, `AppUpdater.USER_AGENT PadRemote/0.1.15`, manifest `versionCode 25`/`versionName 0.1.15`, `padremote_core.py VERSION 0.1.15`, `sw.js` 캐시 `padremote-v0.1.15`, `APP_VERSION 0.1.15`. 권한 정확히 4개(INTERNET·ACCESS_NETWORK_STATE·VIBRATE·REQUEST_INSTALL_PACKAGES) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지, 순수 단색 배경·불투명 다이얼로그·앱 아이콘 5종·접이식 설정 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.15.md` 갱신.

## 변경점 (v0.1.14) — PC 연결 품질 한 줄 요약·빠른 재연결 + 교차 보안·파서 감사 (24번째 릴리스)

**연결 상태 배지 아래에 지금 연결이 얼마나 빠른지 한 줄로 보여 주는 릴리스입니다.** `12ms · 양호` / `85ms · 보통` / `210ms · 느림`처럼 현재 지연을 품질 말로 정리하고, 최근 성공 5회의 중앙값과 비교해 `평소 12ms` 또는 `평소보다 느림`을 덧붙여요. 연결에 실패하면 가장 흔한 원인(토큰 확인 필요 · 응답 없음(PC 절전·방화벽) · 연결 거부 · 주소 확인 · 서버 오류)을 한 줄로 알려 주고 바로 아래 `빠른 재연결` 버튼으로 원터치 복구를 실행해요(Android·PWA, 360dp 줄바꿈 안전). 교차 보안·파서 감사로 진단 보고서가 `access_token=`·`refresh_token=`·`client_secret=`·`id_token=`·`my_password=`·`x-api-key`·`x-session-id` 같은 접두사 붙은 비밀 키를 가리고, `AppUpdater` JSON은 비문자열 `tag_name`·자산 필드, 비불리언 `prerelease`/`draft`, `1e999`(Infinity)를 거부하며, `RemoteBackup`·`RemoteProtocol`도 비유한 숫자와 잘못된 쉼표 문법을 거부해요. PWA 원터치 복구의 지연 표시가 `/api/status` 한 왕복만 재도록 고쳤어요.

### 1) PC 연결 품질 한 줄 요약 · 빠른 재연결 (Android · PWA)
- **새 `ConnectionQuality`(순수 Java)**: 지연을 `0–40ms 양호` / `41–120ms 보통` / `121ms+ 느림`으로 분류하고(음수 RTT는 숫자를 지어내지 않고 `측정 중…`), `addSample`이 최근 성공 5회를 유지해 `typicalMs`(중앙값, 최소 2회)와 비교합니다. 현재 지연이 평소의 2배 이상이면서 40ms 이상 느리면 `slowerThanUsual`로 스파이크를 표시해요 — RustDesk 품질 모니터(`Delay`)와 Remotle의 "delay … typically" 패턴 벤치마크예요.
- **Android `MainActivity`**: 트랙패드 연결 배지 카드에 품질 한 줄(`badgeQualityView`, `setMaxLines(3)`으로 360dp에서도 줄바꿈, `singleLine`/말줄임 없음)과 실패 시 `빠른 재연결` 버튼(`quality_retry_btn` → `runOneTapRecovery`)을 두고, PC 연결 카드에도 같은 줄(`connQualityView`)을 표시해요. 성공한 지연은 `recordRttSample`이 모아 회전·재생성(`onSaveInstanceState`의 `rttSamples`)에도 유지되고, 수동 `해제` 시 샘플을 비워요. 연결되지 않았고 오류도 없는(수동 해제) 상태에서는 품질 줄을 숨겨요.
- **PWA (`padremote-v0.1.14`)**: `app.js`에 같은 규칙의 `qualityBucket`·`qualitySummary`·`qualityTypical`·`qualitySlowerThanUsual`·`qualityBaselineNote`·`qualityHint`·`qualityLine`·`recordRttSample`을 두고, 트랙패드 상태 카드 아래 `#padQualityRow`(`#padQuality`, `#padQuickRetry`)와 PC 연결 카드의 `#connQuality`에 표시해요. `.quality-line`은 `overflow-wrap: anywhere`로 줄바꿈되고 360px 규칙에서 버튼을 압축해요. `빠른 재연결`은 `runOneTapRecovery()`를 그대로 실행해요.
- **실패 원인 힌트(6개 언어)**: `unauthorized` → 토큰 확인, `timeout` → 응답 없음(PC 절전·방화벽·같은 Wi‑Fi), `refused` → 연결 거부(서버 실행·방화벽), `unknown_host` → 주소 확인, `http*`/`too_many*` → 서버 오류·재시도, 그 밖의 `network` → 같은 Wi‑Fi·PC 절전·방화벽 확인.

### 2) 교차 보안·파서 정밀 감사
- **`DiagnosticReport` / PWA `reportRedactSecrets` 접두사 비밀 키**: `\b` 경계는 `_`·`-`를 단어 문자로 봐서 `access_token=`·`refresh_token=`·`client_secret=`·`id_token=`·`my_password=`·`x-api-key`·`x-session-id`가 빠졌어요 → 경계를 "앞 글자가 `[A-Za-z0-9]`가 아님"으로 바꾸고 `foo_`/`foo-` 접두사를 허용해 키 전체를 보존한 채 값을 `[REDACTED]`로 가려요(따옴표 유지). 키/값 구분자 주변은 공백·탭만 허용해 다음 줄을 삼키지 않아요. PWA는 구형 Safari 호환을 위해 lookbehind 없이 앞 문자를 캡처해 되돌려요.
- **`AppUpdater` JSON 엄격화**: `String.valueOf`로 숫자·배열·불리언을 문자열로 바꿔 받던 `tag_name`·`name`/`body`/`html_url`·자산 `name`/`browser_download_url`/`digest`를 타입 검사하고, `"v"`처럼 정규화 후 빈 버전도 거부해요. `prerelease:"true"`·`draft:1` 같은 비불리언은 거부(불리언/없음/null만). 자산 `size`는 유한한 음이 아닌 정수 JSON 숫자만 받아요. `1e999`(Infinity)·400자리 정수 넘침·`NaN`/`Infinity` 리터럴을 거부해요.
- **`RemoteBackup`·`RemoteProtocol`**: 엄격 객체 쉼표 문법(`{"a":1 "b":2}`, `{"a":1,}`, 배열 `[1,]`)이 이미 거부됨을 회귀 테스트로 고정하고, 같은 `1e999`·넘침 Infinity를 세 파서 모두에서 거부해요(추가 발굴).
- **PWA 원터치 복구 RTT(추가 발굴)**: 성공 시 표시 지연이 `/api/ping`+`/api/status` 두 왕복의 합으로 측정되던 것을 `/api/status` 한 왕복만 재도록 고쳤어요(Android와 동일). `testConnection`·`connConnect` 성공 직후에도 지연을 즉시 측정해요.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.14`, `AppUpdater.USER_AGENT PadRemote/0.1.14`, manifest `versionCode 24`/`versionName 0.1.14`, `padremote_core.py VERSION 0.1.14`, `sw.js` 캐시 `padremote-v0.1.14`, `APP_VERSION 0.1.14`. 권한 정확히 4개(INTERNET·ACCESS_NETWORK_STATE·VIBRATE·REQUEST_INSTALL_PACKAGES) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지, 순수 단색 배경·불투명 다이얼로그·앱 아이콘 5종·접이식 설정 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.14.md` 갱신, 새 파일 `src/dev/warage/padremote/ConnectionQuality.java`.

## 변경점 (v0.1.13) — 단축키 프리셋·멀티 모니터 전환 + 교차 보안·파서 감사 (23번째 릴리스)

**키보드 카드 맨 위에 한 줄 컴팩트 단축키 프리셋과 멀티 모니터 프리셋을 더한 실용 릴리스입니다.** `Alt+Tab` 창 전환, `Win+Shift+S` 캡처, `Ctrl+C`/`Ctrl+V`, `Win+D` 바탕 화면, 미디어 이전/재생/다음과 함께 `Win+Shift+←/→` 현재 창 이동 · `Win+P` 화면 모드를 한 번에 눌러요. 모든 조합은 PC 서버가 이미 허용하는 키 표(`padremote_core.parse_combo_action`) 안에서만 보내고, 360dp 폰에서는 가로로 스크롤되고 태블릿 가로모드에서는 한 줄에 다 들어가요. 프리셋을 길게 누르면 `내 단축키 칩`으로 고정돼요(Unified Remote Quick Actions 벤치마크). 교차 감사로 `AppUpdater`·`RemoteBackup`·`RemoteProtocol` JSON 파서가 RFC 8259 숫자 문법(`01`·`-01`·`1.`·`.5`·`+1` 거부)과 잘못된 escape·날것 제어 문자·뒤따라오는 쓰레기를 거부하고, 진단 보고서(Android·PWA)가 따옴표로 닫힌 비밀 키-값(`"password":"…"`, `"token": "…"`, `"cookie":"…"`, `session_id`)과 `Cookie:`/`Set-Cookie:` 헤더를 가려요. 버전 비교는 아랍어·전각 숫자를 차단하고 아주 긴 숫자도 넘침 없이 비교하며(`compareNumeric`), `beta.2 < beta.10` 프리릴리스 순서를 고쳤습니다.

### 1) 자주 쓰는 단축키 프리셋 · 멀티 모니터 전환 (Android · PWA · PC 서버 확인)
- **새 `ShortcutPresets`(순수 Java)**: 한 줄 빠른 프리셋 8개(`Alt+Tab` → `alt_tab`, `Win+Shift+S 캡처` → `combo:shift+win+s`, `Ctrl+C`, `Ctrl+V`, `바탕 화면` → `show_desktop`, 미디어 `prev`/`play_pause`/`next`)와 멀티 모니터 프리셋 3개(`Win+Shift+←` → `combo:shift+win+left`, `Win+Shift+→` → `combo:shift+win+right`, `Win+P 화면 모드` → `combo:win+p`). 키 프리셋은 `RemoteProtocol.key()`(`KEY_ACTIONS` 검증), 미디어는 `RemoteProtocol.media()`(`MEDIA_ACTIONS` 검증)로만 요청을 만들고, 네 조합은 `RemoteProtocol.KEY_ACTIONS`에 정식 등록돼 칩·백업에서도 검증돼요.
- **Android `MainActivity`**: 키보드 카드 맨 위에 `presetStrip()`(가로 `HorizontalScrollView`, 줄바꿈·잘림 없음) 2줄을 놓고 각 프리셋은 36dp(`UiScale.PRESET_HEIGHT_DP`)·12sp(1.2배 상한)·`WRAP_CONTENT` 알약 버튼(`addPresetButton`)으로 그려요. 360dp 폰에서는 옆으로 스크롤, 태블릿 가로모드에서는 한 줄에 다 보여요. 누르면 `presetTap()`이 수정 키 잠금을 같은 안내와 함께 풀고 바로 보내며, 키 프리셋을 길게 누르면 `pinKeyChip()`으로 내 단축키 칩에 고정해요(Unified Remote "Quick Actions" 벤치마크).
- **PWA (`padremote-v0.1.13`)**: `index.html` 키보드 카드에 같은 두 줄(`#quickPresets`, `#monitorPresets`, `.preset-strip`)을 두고 `.btn.preset`은 36px 알약·`white-space: nowrap`·`flex: 0 0 auto`로 360px에서도 줄바꿈·오버플로 없이 가로 스크롤돼요. `app.js`의 `SHORTCUT_PRESETS`·`sendPreset()`·`wireShortcutPresets()`가 짧게 누르면 전송, 키 프리셋을 550ms 길게 누르면 `pinPresetChip()`으로 칩에 고정하고, `KEY_ACTIONS`·`KEY_LABELS`에도 네 조합을 등록했어요.
- **PC 서버 확인**: 네 조합은 모두 `padremote_core.parse_combo_action`(수정 키 ctrl/shift/alt/win + 기본 키 a-z·left/right 등)을 통과하고 `/api/key`가 그대로 `backend.key("combo:…")`로 전달해요. 서버 라우트·허용 표·토큰 경계는 바뀌지 않았어요.

### 2) 교차 보안·파서 정밀 감사
- **`AppUpdater`·`RemoteBackup` JSON 숫자 문법 (RFC 8259 §6)**: 문자 종류만 훑고 `Long.parseLong`/`Double.parseDouble`에 넘기던 것 → `["-"] ("0" | [1-9][0-9]*) ("." [0-9]+)? ([eE] [+-]? [0-9]+)?`만 허용해 `01`·`-01`·`1.`·`.5`·`+1`을 거부해요. 64비트를 넘는 정수는 double로 보관하고, `AppUpdater.parseReleaseJson`은 루트 값 뒤의 쓰레기(`{…} x`)도 거부해요(`parseDocument()`).
- **`RemoteProtocol` 서버 응답 파서(추가 발굴)**: 같은 비표준 숫자(`01`·`.5`·`+1`), `\u+123`·`\u１２３４` 같은 이스케이프, `\q` 같은 없는 escape, 문자열 안 날것 제어 문자, 값 뒤 쓰레기를 모두 거부해요.
- **`RemoteBackup` 잘못된 escape(추가 발굴)**: `\q`·`\x`를 글자 그대로 받아주던 기본 분기를 RFC 8259의 8개 escape만 허용하도록 고쳤어요.
- **`DiagnosticReport.redactSecrets` / PWA `reportRedactSecrets`**: 키 뒤 닫는 따옴표 때문에 `{"password":"hunter2"}`가 통째로 남던 것 → `KEY_VALUE_SECRET`이 따옴표로 닫힌 키·값(`"password":"…"`, `"token": "…"`, `"cookie":"…"`, `session_id`, `private_key`, `access_token`, `refresh_token`)을 가리고 값의 따옴표를 유지해요(`"password":"[REDACTED]"`). `Cookie:`/`Set-Cookie:` 헤더는 줄 끝까지 `[REDACTED]`(`COOKIE_HEADER`). OpenPGP 개인 키 블록(`-----BEGIN PGP PRIVATE KEY BLOCK-----`)은 v0.1.12의 `PRIVATE_KEY_BLOCK`/`REPORT_PEM_KEY`가 이미 가리며 회귀 테스트로 고정했어요.
- **`AppUpdater` 버전 비교**: `Character.isDigit`+`Integer.parseInt`가 아랍어 숫자(`١.٢.٠`)·전각 숫자(`１.２.０`)를 1.2.0으로 읽고 `Integer.MAX_VALUE`를 넘는 조각을 0으로 돌리던 것 → ASCII 숫자만(`asciiDigit`), `compareNumeric()`이 앞자리 0을 지우고 길이→사전순으로 임의 길이 숫자를 넘침 없이 비교해요. 프리릴리스 식별자도 SemVer 2.0대로 숫자로 비교해 `beta.2 < beta.10`이에요.
- **`SettingsGroups.updateSubtitle`(Android 설정 부제) 확인**: PadRemote에는 별도 클래스가 없고 `MainActivity.settingsGroupSubtitle("update")`가 `UpdateCenter.available(this)`(내부에서 `AppUpdater.isNewer(current, latest)`로 확인하고 오래된 저장 버전이면 플래그를 지움)를 거친 뒤에만 `grp_update_new`를 보여 줘요. 현재보다 오래된 저장 버전에 "새 버전"이 뜨지 않음을 회귀 테스트로 고정했어요.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.13`, `AppUpdater.USER_AGENT PadRemote/0.1.13`, manifest `versionCode 23`/`versionName 0.1.13`, `padremote_core.py VERSION 0.1.13`, `sw.js` 캐시 `padremote-v0.1.13`, `APP_VERSION 0.1.13`. 권한 정확히 4개(INTERNET·ACCESS_NETWORK_STATE·VIBRATE·REQUEST_INSTALL_PACKAGES) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지, 순수 단색 배경·불투명 다이얼로그·앱 아이콘 5종 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.13.md` 갱신, 새 파일 `src/dev/warage/padremote/ShortcutPresets.java`.

## 변경점 (v0.1.12) — 교차 감사·라이브 리핏·보안 마감 (22번째 릴리스)

**NextStop v0.1.13이 잡은 실제 결함을 PadRemote(Android·PWA·PC 서버)에 교차 적용한 보안·파서 마감 릴리스입니다.** 업데이터 JSON 파서가 문자열 안의 날것 제어 문자(U+0000..U+001F)를 RFC 8259대로 거부하고, 진단 보고서가 PEM 개인 키 블록(`-----BEGIN … PRIVATE KEY-----`, 잘린 블록·PGP 포함)을 `[REDACTED]`로 가리며 짝 없는 서로게이트를 먼저 버립니다. 다운로드 진행률은 `done*100` Long 넘침 없이 99%로 계산하고(`AppUpdater.progressPercent`), APK 제공자 projection에서 NBSP·전각 공백·BOM·제로폭 같은 보이지 않는 열 이름을 버립니다. 태블릿(≥600dp)의 세로 카드·팝업 버튼은 내용 폭 알약(`WRAP_CONTENT`)으로 바뀌고, 팝업이 열린 채 시스템 글꼴 크기·화면 밀도를 바꾸면 팝업 글자를 1.25/1.2배 상한으로 다시 계산해 창을 다시 잽니다(`refitActiveDialogText`·`resizeActiveDialog`). 회전·멀티윈도우 크기 변경 때도 팝업 폭이 새 화면을 따라가고, `GlassDock`의 접근성 조회를 null-safe로 바꿨습니다. PWA는 진단 보고서의 PEM 가림·13자리 이상 hex MAC 완전 마스킹·넓은 화면 `.btn.full` 알약을 Android와 맞췄습니다.

### 1) 파서·진단·진행률·제공자 보안 마감
- **`AppUpdater` JSON 파서**: 문자열 안의 escapes 없는 LF/CR/TAB/NUL/U+001F를 그대로 받아들이던 것 → `c < 0x20`이면 `IllegalArgumentException("control char in string")`으로 거절(RFC 8259 §7). 정상 escapes(`\n` `\t` `\u0041`)와 DEL(U+007F)·토큰 사이 공백/개행은 그대로 허용.
- **`DiagnosticReport.redactSecrets`**: PEM 개인 키 블록(헤더만 있는 조각, `END`가 없는 잘린 블록은 문자열 끝까지, PGP `PRIVATE KEY BLOCK`, 소문자·`RSA`/`EC`/`OPENSSH`/`ENCRYPTED`/`PRIVATE KEY`)을 **가장 먼저** `[REDACTED]`로 가림(`PRIVATE_KEY_BLOCK`). 같은 함수에서 짝 없는 서로게이트를 먼저 제거(새 `TextLimits.stripLoneSurrogates`).
- **`AppUpdater.summarizeBody`**: 짝 없는 서로게이트(잘린 `\uD83D` 이스케이프 등)를 먼저 버려 업데이트 팝업에 깨진 글자가 남지 않음. 인라인 `**`·백틱 정리와 표·구분선 정리(v0.1.11)는 유지.
- **`AppUpdater.progressPercent(done, total)`**: `done > Long.MAX_VALUE / 100`에서 `done * 100`이 음수로 넘쳐 0%를 돌려주던 것(`progressPercent(Long.MAX_VALUE-1, Long.MAX_VALUE)` = 0) → 넘칠 수 있으면 실수 비율로 계산해 **99**, 알 수 없는 total은 -1, 100 초과 없음. `progressText`와 `UpdateCenter` 스로틀 리스너가 모두 이 함수를 씀.
- **`AppUpdater.sanitizeProjection` / `isBlankColumn`** (`UpdateProvider.query`): `trim()`이 지우지 못하는 NBSP(U+00A0)·전각 공백(U+3000)·BOM(U+FEFF)·너비 0 문자(U+200B–U+200D·U+2060)만으로 된 열 이름이 통과하던 것 → 빈 이름으로 보고 버림(전부 비면 `[_display_name, _size]`). 안쪽에 공백이 있는 진짜 이름(`my col`)은 유지.

### 2) 화면·팝업 실시간 리핏 (Android · PWA)
- **태블릿 세로 버튼 알약**: `Views.styledButton`의 세로 분기가 항상 `MATCH_PARENT`로 카드 폭(800dp+) 전체를 가로지르던 것 → `UiScale.verticalButtonWidthSpec(wide)`: **≥600dp `WRAP_CONTENT` 알약**, 폰(`<600dp`)은 누르기 쉬운 전체 폭 유지. 가로 줄의 `weight 1`·8dp 간격은 그대로.
- **열려 있는 팝업 글꼴·밀도 실시간 재계산**: manifest `configChanges`에 `fontScale|density`가 있어 재생성 없이 `onConfigurationChanged`만 오는데, 팝업 글자는 만들 때 px(`COMPLEX_UNIT_PX`) 그대로였음 → `dialogTextSizes`(제목·본문·버튼·입력칸·라벨의 view·sp·상한) + `refitActiveDialogText()`가 새 배율로 다시 칠하고(팝업 1.25배·입력칸/라벨 1.2배 상한 유지) `resizeActiveDialog()`로 창을 다시 잼. `configSignature`에 `UiScale.scaleKey`/`densityKey`를 넣어 페이지도 글꼴·밀도 변경 때 한 번 다시 그림(포커스·키보드 복원 유지). 다이얼로그 종료·재오픈 때 목록을 비움.
- **회전·크기 변경 때 팝업 폭 재조정**: `showDialogFrame`이 만든 `min(520dp, 화면−32dp)` 폭을 `dialogWidthPx()` 하나로 모으고 `resizeActiveDialog()`가 `onConfigurationChanged`마다 창 폭을 새 화면에 맞춰 다시 설정·requestLayout.
- **`GlassDock` null-safe 접근성**: `getSystemService(AccessibilityManager.class).isTouchExplorationEnabled()`를 바로 쓰던 것 → `GlassDock.touchExplorationEnabled(context)`(null 확인 + `RuntimeException` → false). 서비스가 없는 기기에서 스크롤마다 NPE가 나던 경로 제거.
- **PWA**: ① 진단 보고서 `reportRedactSecrets`가 짝 없는 서로게이트를 먼저 버리고 PEM 개인 키 블록(잘린 블록 포함)을 `[REDACTED]`로 가림(`REPORT_PEM_KEY`) ② `reportMaskMac`이 12자리에서 멈춰 13자리 이상 hex의 앞 6자리가 노출되던 것을 Android v0.1.11과 같게 모든 문자가 hex/구분자이고 정확히 12자리일 때만 마스킹, 아니면 `••••` ③ `@media (min-width: 700px)`에서 `.btn.full`(카드 단독 전체폭 버튼)을 내용 폭 알약(`width: fit-content; min-width: 120px; max-width: 480px`)으로.
- **PC 서버 코어**: `POST /api/clipboard` `op:get`이 PC 클립보드 텍스트의 짝 없는 서로게이트 코드포인트를 JSON 인코딩 전에 버림(`_drop_lone_surrogates`).

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.12`, `AppUpdater.USER_AGENT PadRemote/0.1.12`, manifest `versionCode 22`/`versionName 0.1.12`, `padremote_core.py VERSION 0.1.12`, `sw.js` 캐시 `padremote-v0.1.12`, `APP_VERSION 0.1.12`. 권한 정확히 4개(INTERNET·ACCESS_NETWORK_STATE·VIBRATE·REQUEST_INSTALL_PACKAGES) 유지, 기존 서명키(`f6f996…19d2`) v3-only 유지, 순수 단색 배경·불투명 다이얼로그·앱 아이콘 5종 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.12.md` 갱신.

## 변경점 (v0.1.11) — 버튼·팝업 글자 크기 전수 감사·보안 감사 (21번째 릴리스)

**"버튼이 너무 크거나 업데이트 팝업 내 글자가 너무 커서 글씨가 안 보인다"는 신고로 Android 앱·PWA·PC `/setup`의 모든 버튼·다이얼로그·입력칸 크기를 계산으로 전수 점검하고 컴팩트하게 정리했습니다.** 팝업 제목 20→17sp·본문 15→14sp·버튼 15sp/50dp→14sp/40dp·여백 28→20dp, 페이지 버튼 50→40dp, 키 그리드 버튼 48→40dp(12sp), 선택 칸 46→40dp, 시스템 글꼴 배율은 팝업 1.25배·버튼/머리줄 1.2배 상한(`UiScale`·`Views.cappedText`·`sizeDialogText`). 업데이트 팝업 요약은 화면에 보이는 만큼만(폰 ≈ 320자 · 1.25배 192자 · 태블릿 480자 상한, 고정 700자 제거) 자르고, 태블릿 가로 액션 줄은 420dp로 묶습니다(`CappedRow`). 설정 8묶음 머리줄은 360dp에서 제목 14sp 두 줄 줄바꿈 + 상태 11sp 아래 줄로 바꿔 긴 러시아어·태국어 제목이 잘리지 않게 했고, PWA 확인 창은 화면 85% 상한·스크롤 본문·20px 여백·17/14px 글자로 바꿨습니다. 감사에서 `summarizeBody`의 마크다운 표 구분선(\`|---|---|\`)·가로줄 정리, `DiagnosticReport.maskMac`의 13자리 이상 hex 부분 노출 차단, PWA 마지막 연결의 DST 날짜 계산, 연결 테스트 성공 시 배지 미갱신, 업데이트 진행률 마지막 100% 누락까지 고쳤습니다.

### 1) 화면 크기 모델 `UiScale`(순수 Java) + Android 전수 감사
- **타입 스케일**: 페이지 22/18/16/14/12/11sp(예전 26/20/17/15/13/12) · 팝업 제목 **17** · 본문 **14** · 버튼 **14** · 오류 13 · 캡션 12sp · 키 그리드 버튼 **12sp** · 입력칸 **14sp** · 트랙패드 안내 13sp. 14sp를 넘는 버튼 글자는 없습니다.
- **높이·간격**: 기본 버튼 **40dp**(예전 50) · 키 그리드 **40dp**(예전 48) · 팝업 버튼 40dp · 선택 칸 **40dp**(예전 46) · 아이콘 칸 84dp(예전 88) · 입력칸 44dp · 토글 48dp · 상태 줄 36dp · 히스토리 44dp · 간격 8dp · 좌우 패딩 16dp · 모서리 12dp.
- **글꼴 배율 상한**: `Views.cappedText`가 `TypedValue.COMPLEX_UNIT_PX`로 `UiScale.cappedPx`를 적용해 팝업은 1.25배, 버튼·입력칸·설정 머리줄·트랙패드 안내는 1.2배까지만 시스템 글꼴 배율을 따릅니다(예전에는 2.0배 글꼴에서 팝업 제목이 40sp가 되어 상자를 넘쳤습니다).
- **다이얼로그 3종**: `startDialogFrame(title)` 하나로 통일해 안쪽 여백 26/28 → **20dp**(`UiScale.DIALOG_PAD_DP`, 360dp 안쪽 폭 272→**288dp**), 제목 17sp·본문 14sp·버튼 14sp/40dp 전부 `sizeDialogText`(1.25배 상한).
- **늘어난 버튼 방지**: `Views.actions`와 `MainActivity.hrow`(미디어·볼륨·전원·키 그리드·칩 줄)가 `CappedRow`로 최대 **420dp**로 묶여 태블릿 카드에서 버튼이 카드 폭 전체(200~280dp씩)로 늘어나지 않습니다.
- **업데이트 팝업 요약**: `UiScale.popupSummaryLimit(폭, 높이, 글꼴 배율)`만큼만 `AppUpdater.summarizeBody`로 자릅니다 — 360×640dp@1.0 **320자**, 1.25배 글꼴 **192자**, 960×540dp@1.0 **480자 상한**, 800×480dp@1.0 **408자**. 진행/대기 줄도 1.2배 상한.
- **예산 매트릭스**: 6화면(360×640 · 960×540 · 800×480 · 600×480 · 360×360 · 480×320) × 글꼴 배율 1.0/1.3/1.5/2.0 × 밀도 1.0/2.0/2.5/3.0에서 고정 영역(패딩 40 + 제목 23~31 + 여백 16 + 버튼 줄 48/96~120) < 85% 예산, 스크롤 > 0을 검증. 실측: 360×640dp@1.0 고정 177dp·예산 544dp·스크롤 **367dp**; 960×540dp@1.0 고정 129dp·스크롤 **330dp**; 800×480dp@1.0 스크롤 **279dp**; 360×640dp@2.0배 글꼴 → 1.25배 상한·스크롤 **361dp**·요약 192자.
- **설정 8묶음 머리줄**: 제목 14sp(1.2배 상한) · 최대 두 줄 줄바꿈 · 부제 11sp · 최소 높이 **52dp**. 좁은 화면(<600dp)에서는 제목 아래 줄에 상태를 놓아서 360dp에서도 "Прозрачность Liquid Glass"·"ความโปร่งใสของ Liquid Glass" 같은 긴 제목이 말줄임 없이 두 줄로 끝까지 보입니다(태블릿에서는 한 줄).
- **트랙패드 안내 문구**: `TrackpadView`의 단일 `drawText` 안내가 시스템 글꼴 배율을 1.2배까지만 따라 캔버스 밖으로 밀리지 않습니다.

### 2) PWA · PC `/setup` 컴팩트 감사 + 85% 스크롤 확인 창
- **PWA 버튼·칸**: `.btn` 50→**40px**/15→**14px**/radius 16→12, `.action-bar .btn` 54→40px, `.btn.key` 48→**40px**/12.5→12px, `.choice` 48→40px, `.toggle-row` 52→48px, `.history li` 48→44px, `.disclosure summary` 44→40px, `.chip-main` 40→36px, `.status-row` 44→36px, `.status-card` 56→48px, `.badge` 15→13px, 페이지 제목 26→22px, 본문 15→14px, 캡션 13→12px. 입력칸은 iOS 확대 방지를 위해 16px 유지.
- **PWA 확인 다이얼로그**: `.modal`을 column flex + `max-height: 85vh/85dvh` + `overflow: hidden`으로 바꾸고 여백 20px·모서리 24px·제목 17px·본문 14px(`overflow-y: auto`)·버튼 줄 12px 간격 `flex: none` — 짧은 가로 화면에서도 버튼이 화면 안에 남고 본문이 스크롤됩니다. `@media (max-height: 420px)`로 상단·다이얼로그 여백을 더 줄이고, `@media (min-width: 700px)`에서 버튼 그리드를 480px로 묶습니다.
- **PWA 설정 그룹 머리줄**: 52px, 제목 14px 두 줄 줄바꿈, 상태 11px(최대 50%), 화살표 14px.
- **PC `/setup`**: 제목 24px·본문 14px·QR 220px, 560px 이하·500px 이하 화면 규칙 추가.

### 3) 로직·보안 감사에서 고친 것
- `AppUpdater.summarizeBody`: 릴리스 노트의 마크다운 표 구분선(`|---|---|`)·가로줄(`---`, `***`)이 업데이트 팝업에 그대로 보이던 것 → `isMarkdownRule`로 건너뛰고 `| a | b |` → `a · b`(`tableRow`).
- `DiagnosticReport.maskMac`: 12자리에서 읽기를 멈춰 **13자리 이상 hex 문자열(예: MAC 칸에 붙여넣은 토큰)의 앞 6자리가 그대로 노출**되던 것 → 모든 문자가 hex/구분자(: - . 공백)이고 hex가 정확히 12자리일 때만 마스킹, 아니면 `••••`. 점 표기 MAC(`AABB.CCDD.EEFF`)은 계속 지원.
- PWA `lastConnectedText`: 지역 자정끼리 빼고 24시간으로 나눠 DST 23/25시간 날에 하루가 어긋나던 것을 UTC 날짜 부품 비교로 수정.
- PWA `testConnection`: `conn.connected`를 미리 true로 둔 탓에 성공 시 `setConnState`가 변경 없음으로 보고 배지·필을 다시 그리지 않을 수 있던 것 → 성공 시 `renderConnUI()` 명시 호출.
- `UpdateCenter` 다운로드 진행률: 150ms 스로틀 때문에 스트림 끝의 마지막 100% 갱신이 누락될 수 있던 것 → `done >= total`인 마지막 콜백은 항상 전달.
- 재확인(결함 없음): `SecretMask`, `ConnectionRecovery` 상태 기계, `RemoteBackup.validate`(스키마·버전·타입·크기·깊이 거부, 부분 적용 없음), `RemoteProtocol`, `padremote_core.py`(상수 시간 토큰·AuthThrottle·URL 검증·파싱 경계), `padremote_server.py`(Origin/Host/CSRF·요청 밀수·기한), `sw.js`(네트워크 우선·`/api` 비캐시).

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.11`, `AppUpdater.USER_AGENT PadRemote/0.1.11`, manifest `versionCode 21`/`versionName 0.1.11`, `padremote_core.py VERSION 0.1.11`, `sw.js` 캐시 `padremote-v0.1.11`, `APP_VERSION 0.1.11`. 권한 4개(INTERNET·ACCESS_NETWORK_STATE·VIBRATE·REQUEST_INSTALL_PACKAGES) 유지, 서명키 동일(v3-only).
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.11.md` 갱신, 새 파일 `src/dev/warage/padremote/UiScale.java`.

## 변경점 (v0.1.10) — 토큰 마스킹·원터치 복구·진단 보고서·업데이트 개선 (20번째 릴리스)

**연동 코드(토큰)가 기본으로 가려지고, 연결이 실패하면 원터치 복구가 가장 분명한 다음 단계를 알려 주며, 진단 로그는 토큰·인증 헤더·MAC·IP를 가린 채 내보내고, 백업은 적용 전에 스키마·버전·타입·크기·중첩을 엄격히 검증합니다.** Android 앱 업데이트는 `.part` 파일로 스트리밍하며 진행률을 보여 주고, 크기·SHA‑256 검증 전에는 기존 APK를 바꾸지 않으며 실패하면 `다시 시도`를 제공합니다.

### 1) 실용 개선 — 토큰 마스킹 · 마지막 연결 · 원터치 복구 · 진단 보고서 · 업데이트 진행률
- **토큰 기본 마스킹 (Android·PWA)**: token 칸이 기본 `••••`(Android `TYPE_TEXT_VARIATION_PASSWORD`, PWA `type="password"`)로 가려지고 `보기`/`숨기기`·`토큰 복사`(`✓ 복사됨`) 버튼을 더했습니다. 미리보기는 `ab••••yz`/`a••••`/`••••`/`토큰 없음`(새 `SecretMask`, PWA `maskToken`), 저장된 PC 프로필 요약 토큰도 가려지며, 페어링 URL을 붙여넣으면 가려진 토큰 칸으로 옮기고 IP 칸에는 호스트만 남깁니다.
- **마지막 연결 + 원터치 복구 (Android·PWA)**: `마지막 연결 · 오늘 01:20` / `어제 23:05` / 날짜 / `연결 기록 없음`을 표시하고, 실패 시 `원터치 복구`가 오래된 오류·백오프를 지우고 `/api/ping` → `/api/status`를 확인해 `토큰 확인 필요`(토큰 칸 포커스) · `같은 Wi‑Fi · 방화벽 확인` · `PC 깨우기(WOL)`(MAC 저장 시) · `다시 시도`를 안내합니다(새 `ConnectionRecovery`).
- **진단 로그 내보내기 (Android·PWA)**: 새 `DiagnosticReport`가 앱/서버 버전, RTT, 마지막 오류 코드, 마지막 연결, 네트워크 상태, 저장된 PC·칩 수, 마스킹된 MAC만 담고 토큰·페어링 URL 비밀·인증 헤더·Bearer·긴 hex/토큰 열은 `[REDACTED]`, MAC은 `AA:BB:CC:••:••:••`, IPv4는 `192.168.•.•`, IPv6는 첫 그룹만 남깁니다. 빌더에 토큰 인자가 없습니다.
- **업데이트 진행률 + `.part` 검증·재시도 (Android)**: `.part`로 스트리밍하며 `다운로드 중 42% · 0.4 / 1.0 MB`(Content-Length 없으면 `0.4 MB`)를 표시하고, 크기·SHA‑256(파일 재계산)·APK 구조를 검증한 뒤 원자적으로 교체합니다. 실패 시 `.part`만 지우고 기존 APK를 보존하며 `다시 시도` 버튼을 띄웁니다.

### 2) 보안·검증 강화
- **백업 유효성 검사 (Android·PWA)**: `RemoteBackup.validate` / `validateBackupText`가 `schema`·`version`·`app`·`exportedAt`·`includeTokens`·`profiles`/`urlChips`/`keyChips`·`settings.*` 타입, 256 KiB 크기, 중첩 깊이를 엄격히 검사하고 거부 시 정확한 필드 이름과 이유를 보여 주며 아무것도 쓰지 않습니다(부분 적용 없음). 숫자 설정은 20–300으로 클램프합니다.
- **진단 보고서**: `DiagnosticReport.Info`에 토큰 필드가 없고, 자유 텍스트에도 `redactSecrets`를 통과시켜 비밀값이 보고서에 실릴 수 없게 했습니다.
- **업데이트**: `downloadToPartFile`은 https(또는 루프백)만 리다이렉트로 따라가고 선언 크기 상한·0바이트 스트림 정지 가드·`.part` 심볼릭 링크/디렉터리 거부를 적용하며, `commitVerifiedPart`는 검증 실패 시 `.part`만 지우고 기존 APK를 건드리지 않습니다.

### 3) 설정 탭 컴팩트 개편 + 전수 감사
- **접이식 설정 그룹 (Android 8개·PWA 5개)**: PC 연결 · 트랙패드 · 테마 · 리퀴드 글래스 · 언어 · 앱 아이콘 · 앱 업데이트 · 앱 정보(Android), PC 연결 · 트랙패드 동작 · 화면·테마 · 리퀴드 글래스 · 홈 화면에 설치(PWA). 기본 모두 접힘, 헤더 오른쪽에 실시간 상태 부제(`연결됨 · 12ms`, `감도 100/100%`, `하단 50% · 카드 20%`, `v0.1.10 · 권한 4개` 등), 한 번에 한 그룹만 펼침(다시 탭하면 접힘), 접근성 상태 안내. 기능은 모두 그대로 유지.
- **잘못된 문구 수정**: 업데이트 권한 안내("감시 권한 3개·총 5개·훅" → 실제 4개 권한), 서명 불일치 안내(KernelSU 언급 제거 → 삭제 시 프로필 소실·백업 권장), PWA 설정 소개의 Android 전용 항목 제거.
- **조용한 무시 제거**: 수정 키 잠금 중 조합 대상이 없는 키를 누르면 안내 토스트, 업데이트 진행 중 테마 전환 시 안내 토스트.

### 4) 버전·문서
- `RemoteProtocol.VERSION 0.1.10`, `AppUpdater.USER_AGENT PadRemote/0.1.10`, manifest `versionCode 20`/`versionName 0.1.10`, `padremote_core.py VERSION 0.1.10`, `sw.js` 캐시 `padremote-v0.1.10`, `APP_VERSION 0.1.10`. 권한 4개 유지.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.10.md` 갱신.

## 변경점 (v0.1.9) — 실사용 화면·Windows·PWA 전수 감사 (19번째 릴리스)

**Android의 세 다이얼로그(이름·프로필 편집·확인)가 제목 + 스크롤 본문 + 고정 하단 버튼 틀로 바뀌고 화면 높이의 85 %를 넘지 않습니다(`ScreenFit`).** 360 dp 폰을 가로로 돌리거나 키보드가 올라온 상태에서도 취소/저장/확인 버튼이 화면 안에 남고, 긴 업데이트 안내도 스크롤됩니다. **엣지 투 엔드(`setDecorFitsSystemWindows(false)`) 화면에 빠져 있던 키보드(IME) 인셋 패딩을 더해** IP·포트·토큰·MAC·클립보드·키보드 입력 칸이 키보드 위로 올라오며, 화면을 다시 그린 뒤에도 **편집 중인 칸의 포커스와 키보드가 유지**됩니다. **Windows `setup-windows.ps1`의 `python` 단독 설치 역순 범위(`1..0`) 인자 버그와 `start-windows.bat`의 괄호 블록 오류·`py` 우선 감지를 고쳤고**, 방화벽 규칙 포트 확인·교체, LAN IP 없음 경고, `/setup` 연결 확인 체크리스트를 더했습니다. PWA는 **가로 회전 노치 Safe Area**와 **수동 테마의 `theme-color` 메타**를 고쳤습니다. `versionCode 19`·`versionName 0.1.9`.**

### 1) 실용 개선 — 다이얼로그 스크롤·85 % 상한·키보드 회피 (Android)
- **다이얼로그 틀**: `startDialogFrame` / `showDialogFrame`이 불투명 상자 + 제목 + `CappedScrollView` 본문 + 스크롤 밖 고정 버튼 줄을 만듭니다. `DialogColumn.onMeasure`는 패딩·제목·버튼 줄(고정 크롬)을 먼저 재고, `ScreenFit.dialogBudgetPx(화면 높이, 창 가용 높이)`에서 크롬을 뺀 만큼만 본문 스크롤에 줍니다. 예산은 **화면의 85 %** 와 **키보드 때문에 줄어든 창 가용 높이** 중 작은 쪽입니다. 다이얼로그 창에는 `SOFT_INPUT_ADJUST_RESIZE`를 설정하고 제목을 `setAccessibilityPaneTitle`로 노출합니다.
- **키보드 인셋·포커스 유지**: API 30+ 인셋 리스너가 `WindowInsets.Type.ime()` 아래 인셋을 포함해 `max(systemBars, ime)`로 프레임을 패딩하고(`ScreenFit.imeBottomPadding`), 키보드가 열리면 포커스된 입력 칸을 `requestRectangleOnScreen`으로 16 dp 여유를 두고 위로 스크롤합니다. `render()`는 `imeShown && hasWindowFocus()`일 때 편집 중이던 칸을 기억해 새 뷰에 포커스·커서·키보드를 되돌립니다.
- **PWA**: `style.css`의 640 px 이상 `.pages` 고정 28 px 패딩을 `max(28px, env(safe-area-inset-left/right, 0px))`로 바꾸고 확인 모달 배경 패딩도 네 방향 Safe Area를 반영합니다. `applyTheme`이 모든 `meta[name="theme-color"]`를 현재 테마 색으로 맞춥니다.
- **Windows 첫 실행 안내**: LAN IP를 못 찾으면(`127.0.0.1`) 콘솔 배너와 `/setup`에 경고를 띄우고, `/setup`에 연결이 안 될 때 확인 체크리스트(같은 Wi‑Fi·방화벽 개인 네트워크 + `setup-windows.ps1 -Firewall`·Android PAIRING URL 붙여넣기·iPhone 홈 화면 추가)를 추가했습니다. 콘솔 체크리스트에도 같은 방화벽 한 줄 명령을 넣었습니다.

### 2) 실제 버그 재현·수정

#### Android (`MainActivity.java`, `ScreenFit.java`)
- **다이얼로그 높이 무제한**: 세 다이얼로그가 `LinearLayout` + `WRAP_CONTENT`뿐이라 360 dp 가로 화면(≈360 dp 높이)이나 키보드가 열린 폰에서 프로필 편집 다이얼로그(제목 + 라벨 3 + 입력 3 + 버튼 2 ≈ 443 dp)와 긴 업데이트 안내의 하단 버튼이 화면 밖으로 잘렸습니다 → `DialogColumn` + `CappedScrollView` + `ScreenFit` 85 % 상한·고정 버튼 줄로 수정(재현 시나리오를 JVM 테스트로 고정: 1080 px 가로 예산 918→스크롤 258, 키보드 열린 700 px 창→스크롤 40, 태블릿 1600 px→상한 1360).
- **엣지 투 엔드 키보드 가림**: `setDecorFitsSystemWindows(false)`인데 인셋 패딩이 시스템 바만 고려해 `adjustResize`가 창을 줄이지 않았고, IP/포트/토큰/MAC·클립보드·키보드 입력 칸이 키보드 뒤에 남았습니다 → `ime()` 인셋 패딩 + 키보드가 열릴 때 포커스 칸 스크롤로 수정.
- **한 글자 보내고 키보드가 닫힘**: `PC로 보내기` 성공 후 히스토리 갱신 `render()`, 수정 키 잠금 토글, 글자 키 조합 전송 뒤 뷰가 통째로 다시 만들어져 편집 중인 입력 칸이 사라지고 키보드가 내려갔습니다 → `render()`가 편집 중인 칸의 태그를 기억해 포커스·커서를 되돌리고 키보드를 다시 엽니다(다이얼로그에 포커스가 있으면 `hasWindowFocus()`가 거짓이라 동작하지 않음).
- **다이얼로그 접근성**: 제목이 별도 뷰로만 있어 TalkBack이 창 이름을 읽지 않았습니다 → `setAccessibilityPaneTitle(titleText)`.

#### Windows 스크립트 (`setup-windows.ps1`, `start-windows.bat`)
- **`setup-windows.ps1` 역순 범위 인자 버그**: `python`만 찾은 경우(배열 길이 1) `$python[1..($python.Length - 1)]`은 PowerShell에서 `1..0`(역순)이라 `$null, 'python'`이 그대로 인자로 넘어가 `python "" python padremote_server.py …` → `can't open file ''`로 멈췄습니다 → `$pyPrefix = @($python | Select-Object -Skip 1)` + `& $python[0] @($pyPrefix + $argsList)`로 수정.
- **`-Firewall` 기존 규칙 오판**: 다른 포트로 이미 있는 규칙을 그대로 두고 "허용됨"이라고 출력했습니다 → `Get-NetFirewallPortFilter`로 `LocalPort`를 확인하고 다르면 `Remove-NetFirewallRule` 후 새 포트로 다시 만듭니다.
- **`start-windows.bat` 탐지·문법**: `where py`가 성공하면 버전을 확인하기 전에 `PY=py -3`으로 정해 `py`런처에 Python 3가 없거나 Store `python`만 있으면 실패했습니다 → 각 실행 파일에 직접 `sys.version_info >= (3, 9)` 검사를 붙이고 차례로 시도합니다. 또 Python이 없을 때 출력하는 `echo … (tick "Add python.exe to PATH")`의 이스케이프 안 된 `)`가 `if not defined PY ( … )` 블록을 조기에 닫았습니다 → `^(`·`^)`로 이스케이프.

#### PC 서버 (`padremote_server.py`, `setup.css`)
- LAN IP를 못 찾으면 `lan_ip`가 `127.0.0.1`이라 페어링 URL·QR이 휴대폰에서 열 수 없는 주소인데도 안내가 없었습니다 → 배너와 `/setup`에 경고. `/setup` 하단에 연결이 안 될 때 확인 체크리스트 섹션(`setup-help`)을 추가했습니다.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.9`, `AppUpdater.USER_AGENT PadRemote/0.1.9`, manifest `versionCode 19`/`versionName 0.1.9`, `padremote_core.py VERSION 0.1.9`, `sw.js` 캐시 `padremote-v0.1.9`, `APP_VERSION 0.1.9`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.9.md` 갱신. 권한 4개 유지.

## 변경점 (v0.1.8) — HTML5 태그 열기·전체 태그 이름·ASCII rel 폴딩·Host/Origin OWS·선택 상태 접근성 감사 (18번째 릴리스)

**앱 업데이터의 HTML 링크 스캐너가 이제 HTML5 토크나이저처럼 태그를 엽니다 — `<` 뒤에 ASCII 영문자가 와야 태그이고(`<3 <link …>`의 `<3`은 글자), 태그 이름은 공백·`/`·`>`까지의 전체 범위를 비교해(`<link<link …>`·`<link2 <link …>`·`</link <link …>`·`<script<x>`) 이름이 더 긴 가짜 `<link>`가 canonical을 가로채지 못하며, `</3 …>`는 첫 `>`까지의 보그스 주석, `</>`는 아무것도 아닌 것으로 건너뜁니다.** `rel` 토큰은 ASCII 화이트스페이스로만 나누고 **`asciiEqualsIgnoreCase`**로 접어 터키어 `ı`/`İ`·켈빈 기호 `K`(U+212A)의 유니코드 폴딩과 끝의 세로 탭·C0 제어문자 제거를 막았고, HTML5 공백에서 세로 탭(U+000B)을 뺐습니다. **PC 서버는 `Host`/`Origin`의 SP·HTAB만 OWS로 다듬고(`U+00A0`·`U+0085`·`U+000B` 거부), `Host` 포트는 1~5자리 ASCII 숫자 1~65535만 받으며, 허용 호스트 이름은 ASCII만·점 하나까지만 허용하고, `AuthThrottle`은 NaN/무한대 시계에도 잠금을 유지합니다.** 실용 개선으로 **선택 상태 접근성**(Android `setSelected` + TalkBack `(선택됨)`, PWA 테마 `aria-pressed`·칩 그룹)을 보강했습니다. `versionCode 18`·`versionName 0.1.8`.**

### 1) 실용 개선 — 선택 상태 접근성 (Android · PWA)
- **Android**: `Views.langChoiceCell`(저장된 PC 프로필·테마·언어 선택 칸), `MainActivity.bottomNav`의 현재 탭, 켜진 수정 키 잠금 버튼(`mb.setSelected(on)`)에 `setSelected(selected)`를 실어 `AccessibilityNodeInfo.isSelected`로 선택 상태가 전달됩니다. 기존 콘텐츠 설명의 `(선택됨)`(6개 언어 `a11y_*_selected`)과 함께 TalkBack·Switch Access가 활성 항목을 선택된 것으로 읽어요.
- **PWA**: `applyTheme`이 `#themeChoices .choice`와 `자동 (기기 설정)` 버튼에 `aria-pressed="true|false"`를 설정하고, `index.html`의 테마 버튼은 초기 `aria-pressed="false"`와 `role="group" aria-label="테마 선택"`을 가집니다. URL·단축키 칩 줄은 `role="group"` + `aria-label`(빠른 URL 칩 / 빠른 단축키 칩)로 이름 붙였어요.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### `AppUpdater` — HTML5 태그 열기·전체 태그 이름·보그스 주석·`</>`·ASCII rel 폴딩
- **HTML5 태그 열기**: `extractPriorityTag`가 `<` 뒤 ASCII 영문자일 때만 시작 태그를 읽습니다. `<3 <link rel="canonical" …>`는 `<3`을 글자로 두고 뒤의 `<link>`를 canonical로 인정하고(이전에도 맞았지만 전체 태그 이름 수정과 함께 전 컷 고정), `<` 뒤 비영문자는 이전처럼 `i++`로 다시 스캔합니다. `scanHtmlTagBytes`의 폴백 스캐너도 `</` 뒤 영문자가 아닌 `</3 …>`를 HTML5 보그스 주석으로 처리해 첫 `>`까지 건너뜁니다(이전에는 `</3 <a href="/releases/tag/v9.9.9">`의 링크를 읽어 실제로 canonical을 빼앗을 수 있었음 — 재현·수정). `</>`는 아무것도 내지 않고 다음 링크를 유지합니다.
- **전체 태그 이름 범위**: `extractPriorityTag`는 태그 이름을 공백·`/`·`>`까지 읽어 전체 범위를 `equalsAsciiIgnoreCase`로 비교합니다. 이전에는 영문자만 이름으로 보고 다음 문자가 구분자가 아니면 `i++`로 다시 스캔해, `<link<link rel="canonical" href="/releases/tag/v9.9.9">`의 안쪽 `<link`를 진짜 `<link>`로 오인했고 `<link2 <link …>`도 같았습니다(재현·수정). 이제 `findTagEnd`로 태그 전체를 건너뛰고, 원시 텍스트 이름(`script`·`style` 등)은 이름 뒤 구분자가 있을 때만 적용합니다. 끝 태그 `</link <link rel="canonical" …>`는 `findTagEnd`로 통째로 건너뛰어 속성 안의 `<link>`를 요소로 보지 않습니다.
- **헤드 토크나이저**: `scanHeadClose`의 `</>`(HTML5는 무시)와 태그 이름 뒤 비구분자(`<script<x>`는 이름이 `script<x`인 보통 요소로 원시 텍스트가 아님, `st[14] = 3`)를 처리합니다. 1바이트 컷부터 전 구간이 한 번에 읽은 결과와 같습니다.
- **`asciiEqualsIgnoreCase`**: `hasRelToken`이 `rel.trim().split("[ \t\n\r\f]+")` + `String.equalsIgnoreCase`를 쓰던 것을 ASCII 화이트스페이스 분할 + `asciiEqualsIgnoreCase`로 바꿨습니다. `String.trim()`은 U+0020 이하를 모두 지워 끝의 세로 탭/제어문자(`canonical\u000B`, `\u0001canonical`)를 없앴고, `equalsIgnoreCase`는 `canonıcal`(U+0131)·`CANONİCAL`(U+0130)·켈빈 기호 U+212A를 `i`/`k`로 접었습니다(모두 재현·수정). `decodeHtmlEntities`의 엔티티 이름 비교와 `<meta property>` 키 비교도 ASCII 전용입니다.
- **HTML5 공백에서 세로 탭 제외**: `isHtmlSpace`·`isTagDelimiter`에서 U+000B를 뺐습니다. `<link\vrel="canonical" …>`는 이름이 `link\vrel=…`인 태그이지 `<link>`가 아니고, URL 태그 런 뒤의 세로 탭은 구분자가 아닙니다. 폼피드(0x0C)·탭·개행은 계속 HTML5 공백입니다.

#### PC 서버 (`pc-server/padremote_server.py`) · 코어 (`padremote_core.py`)
- **Host/Origin OWS만 다듬기**: `_strip_ows`가 SP·HTAB만 지웁니다. `str.strip()`은 U+00A0(NBSP)·U+0085(NEL)·U+000B·U+3000 같은 유니코드 공백까지 지워 `Host: 127.0.0.1:8765\xa0`·`Origin: http://…\x85`가 200으로 통과하던 것을 실제 소켓으로 재현·수정(403 `forbidden_host`/`forbidden_origin`). `Sec-Fetch-Site`도 같은 규칙입니다.
- **Host 포트·호스트 이름**: `_valid_port_text`가 1~5자리 ASCII 숫자 1~65535만 받습니다(전각 숫자 `８７６５`, `0`, 20자리 숫자 런, `+8765`, 공백 포함 거부). `_is_allowed_host_name`은 `_ascii_lower`와 ASCII 문자 집합만 쓰고, 끝점은 하나까지만 벗깁니다 — `localhost..`(이전 `rstrip(".")`로 `localhost`가 됨)·`.local`(빈 레이블)·전각/켈빈 호스트를 거부합니다. Origin 비교는 `http://host` 소문자 ASCII 비교에 슬래시 꼬리는 최대 하나만 허용합니다(`…//` 403).
- **`parse_port_arg`**: `str.strip(" \t")`로 바꿔 `\u00a08765`·`\u30008765` 같은 유니코드 공백을 거부하고, 기존 `" 8765 "` 허용은 유지합니다.
- **`AuthThrottle._now` 단조성**: NaN/±inf 시계 판독을 마지막 정상 시각으로 대체합니다. NaN은 `now - t < window`를 항상 거짓으로 만들어 실패 기록이 매번 지워지고 잠금이 절대 걸리지 않았으며, +inf는 `until - now`가 NaN이 되어 `check()`/`begin()`이 계속 0.0을 돌려줬습니다(재현·수정). 유한 시계의 고수위 오프셋·역행 보정은 그대로이고, 64스레드 동시 `begin()+finish(True)`에서 시도 한도 5가 지켜짐을 다시 고정했습니다.
- **`_drain_leftover`·`_reject_busy` 재확인**: 0.25초 한 기한 공유, 비차단 503, 64 상한, `shutdown_request` 단일 슬롯 반환은 그대로입니다.

#### Android / PWA — `RestoreDelta`·`MAX_AT_MS`·`backupSignature`·C1·회전 재확인
- `MAX_AT_MS = 253402250399999`(UTC+14 `9999-12-31 23:59`, UTC `09:59`), `clampAtMs` 경계, `backupSignature` 토큰 무관·라벨 변경 감지, `PcProfiles`/`QuickChips`의 C1 정리, `RemoteBackup.quote`의 C1/U+2028·U+2029 `\uXXXX`, `RestoreDelta`의 동일/내용 변경 문장과 `backupNotice` 회전 보존을 JVM 테스트로 다시 고정했습니다. PWA `restoreDeltaText`·`BACKUP_MAX_AT_MS`·캐시 `padremote-v0.1.8`도 확인했습니다.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.8`, `AppUpdater.USER_AGENT PadRemote/0.1.8`, manifest `versionCode 18`/`versionName 0.1.8`, `padremote_core.py VERSION 0.1.8`, `sw.js` 캐시 `padremote-v0.1.8`, `APP_VERSION 0.1.8`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.8.md` 갱신. 권한 4개 유지.

## 변경점 (v0.1.7) — TOCTOU 방어·MAX_AT_MS·C1 제어문자·복원 차이 요약 감사 (17번째 릴리스)

**업데이트 APK를 내어 주는 `UpdateProvider.openFile`이 경로를 다시 열어 심볼릭 링크를 따라가던 TOCTOU를 `O_NOFOLLOW` + `fstat` `S_ISREG` + `ParcelFileDescriptor.dup`으로 없앴고, `storeVerifiedApk`는 남아 있던 `.part`(다른 파일과 하드 링크된 `.part` 포함)를 먼저 지우고 새 파일로 만든 뒤 연 직후 다시 확인하며, `apkFileIntact`는 `NOFOLLOW_LINKS` `FileChannel` 한 번 열기로 같은 채널에서 읽습니다.** 백업 JSON의 `exportedAt`에는 **`MAX_AT_MS` 시각 상한**(UTC+14에서도 9999년·16자)과 **C1 제어문자(U+0080–U+009F)** 정리·이스케이프를 넣었고, PC 서버의 잔여 바이트 드레인은 **0.25초 한 기한**을 공유하며 64개 초과 연결의 503 거절은 **비차단**으로 보냅니다. 실용 개선으로 **백업 복원 완료 요약**(복원 전 이 기기와 달라진 점)을 Android·PWA에 더했습니다. `versionCode 17`·`versionName 0.1.7`.**

### 1) 실용 개선 — 백업 복원 완료 요약 `RestoreDelta` (Android · PWA)
- **Android**: `RestoreDelta.summaryBlock(복원 전 스냅샷, 복원한 백업, 복원 후 스냅샷)`이 복원 결과 카드 아래에 `복원 전 이 기기: PC 1대 · URL 칩 2개 · 단축키 칩 0개` / `달라진 점: PC 1 → 2대 (+1) · URL 칩 2 → 3개 (+1)`을 붙입니다. 개수가 모두 같으면 내용 지문(`backupSignature`)을 비교해 `없음 — 복원 전 이 기기와 내용이 같습니다.` 또는 `개수는 같지만 내용이 달라졌습니다`. 복원한 파일에 `exportedAt`이 있으면 `이번에 복원한 백업: 2026-12-26 15:40 · PC 2대 · URL 칩 3개 · 단축키 칩 0개` 한 줄을 더합니다(16자 날짜). `MainActivity.applyBackup`은 병합 전에 `currentBackup()` 스냅샷을 잡고 `backupNotice`에 요약을 붙이며, 그 값은 `onSaveInstanceState`로 회전에도 보존됩니다.
- **PWA**: `applyBackupObject`가 복원 전 `buildBackupJson(false)`을 캡처해 `restoreDeltaText(beforeDoc, obj, afterDoc, restoredCounts)`로 같은 문장을 만들고 `#backupResult`에 결과 요약과 함께 표시합니다(`backupExportedAtLabel`·`BACKUP_MAX_AT_MS = 253402250399999`).
- **6개 언어**: `backup_delta_counts`·`backup_delta_before`·`backup_delta_changed`·`backup_delta_none`·`backup_delta_content`·`backup_delta_pc`·`backup_delta_url`·`backup_delta_key`·`backup_delta_restored` 추가.
- **360dp·회전**: `lastBackupLine`·복원 요약 줄의 가장 긴 공백 없는 토큰이 6개 언어 모두 24자 이하이고(줄바꿈 가능), 캡션·콜아웃은 `Views.styled`의 일반 TextView로 감싸 자유롭게 줄바꿈됩니다. PWA `.backup-result`는 `white-space: pre-line`·`overflow-wrap: anywhere`·360px 규칙 유지.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### `UpdateProvider` · `AppUpdater` — TOCTOU·하드 링크·단일 NOFOLLOW 열기
- **`UpdateProvider.openFile`**: `Os.open(f.getPath(), O_RDONLY | O_NOFOLLOW | O_CLOEXEC, 0)`으로 한 번에 열고, `Os.fstat(fd).st_mode`가 `S_ISREG`일 때만 `ParcelFileDescriptor.dup(fd)`로 넘긴 뒤 확인한 fd를 닫습니다(링크로 바뀐 항목은 여는 순간 `ELOOP`, 디렉터리·특수 파일은 `S_ISREG`로 거절).
- **`storeVerifiedApk` 하드 링크 `.part` 선삭제·재확인**: 남아 있던 `.part`를 그 자리에서 `O_TRUNC`로 열면 다른 파일과 하드 링크된 `.part`가 그 파일까지 잘랐습니다(재현). 이제 남은 `.part`(링크·일반 파일)는 먼저 `Files.delete`로 지우고, 지운 뒤에도 남아 있으면 `unsafe part file`로 거절하며(디렉터리도 거절), 연 직후에도 `isSymlink(tmp) || !isRegularNoFollow(tmp)`면 쓰기 전에 거절합니다. 링크된 `.part`의 대상 파일은 그대로입니다.
- **`apkFileIntact` 단일 `NOFOLLOW_LINKS` 열기**: `FileChannel.open(file.toPath(), READ, LinkOption.NOFOLLOW_LINKS)`로 한 번만 열고 연 직후 일반 파일을 다시 확인한 뒤, 크기(`ch.size()`)와 머리 4바이트·EOCD 꼬리 창을 같은 채널의 위치 지정 읽기(`readAt`)로 읽습니다(길이 상한 `MAX_APK_BYTES` 포함, `RandomAccessFile` 제거).
- **한글 제목 1400자 코드 포인트 예산 재확인**: 1400자(4,200바이트)·4200자(12,600바이트) 한글 제목을 속성·`<title>`에 넣은 canonical/og:url 페이지를 `readHtmlTag`·`tagFromReleasePage`·`extractPriorityTag`와 1·2·7·4200·4204·4205·4212바이트 청크로 고정했습니다(태그별 바이트 창 없음 — 2 MB 바이트 예산 하나).

#### `RemoteBackup` — `MAX_AT_MS`·C1 제어문자
- `MAX_AT_MS = 253402250399999`(UTC+14:00 기준 `9999-12-31 23:59`). `parse`는 `exportedAt`이 `MAX_AT_MS`를 넘거나 16자리 이상 시각(다섯~여덟 자리 연도)이면 0으로 무시하고, `exportJson`은 0~`MAX_AT_MS`로 보정합니다. `exportedAtLabel`은 UTC(`9999-12-31 09:59`)·KST(`18:59`)·UTC+14(`23:59`)·UTC−12·뉴욕 모두 16자 `yyyy-MM-dd HH:mm`입니다.
- **C1 정리·이스케이프**: `TextLimits.isControlChar`(C0·DEL·C1·U+2028/U+2029)·`stripControls`를 추가하고 `PcProfiles.cleanLabel`·`QuickChips.cleanLabel`이 C1을 공백으로 바꿔 다듬습니다. `RemoteBackup.quote`는 C1·DEL·U+2028/U+2029를 `\uXXXX`로 이스케이프합니다. PWA는 `cleanLabelText`·`backupJsonText`로 같은 규칙을 적용합니다.

#### PC 서버 · Win32
- **드레인 기한 0.25초**: `_drain_leftover`가 `deadline = time.monotonic() + DRAIN_TIMEOUT_S` 하나를 공유해 남은 시간만큼만 읽습니다 — 한 바이트씩 흘려 보내는 클라이언트도 드레인을 늘리지 못합니다(실제 소켓으로 1초 이내 종료 확인).
- **503 비차단**: `_reject_busy`가 `request.setblocking(False)`로 즉시 503을 쓰고(실패하면 0.1초 대체) 닫습니다. `MAX_CONCURRENT_CONNECTIONS = 64`.
- `sanitize_log_path`가 C1(U+0080–U+009F) 32종 모두를 `?`로 바꾸는지, `config.json` 심링크 거부·`O_EXCL`·fsync·`os.replace` 원자적 쓰기, Win32 `BaseException`·`GlobalAlloc`/`GlobalLock`을 재확인했습니다. `VERSION = "0.1.7"`.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.7`, `AppUpdater.USER_AGENT PadRemote/0.1.7`, manifest `versionCode 17`/`versionName 0.1.7`, `padremote_core.py VERSION 0.1.7`, `sw.js` 캐시 `padremote-v0.1.7`, `APP_VERSION 0.1.7`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.7.md` 갱신. 권한 4개 유지.

## 변경점 (v0.1.6) — 태그 속성 주석 인식·다중 rel·HTML5 문자 참조·백업 변경 감지 감사 (16번째 릴리스)

**앱 업데이터의 폴백 링크 스캐너가 이제 태그 안의 따옴표 속성 값을 인식합니다. `<div title="<!--">`처럼 속성 값 안에 적힌 `<!--`·`<![CDATA[`·`<!DOCTYPE`·`<?`는 HTML5에서 텍스트이므로 주석/CDATA를 열어 뒤따르는 진짜 `/releases/tag/` 링크를 가리지 않고(같은 태그의 `href` 안 링크는 그대로 읽음, 어떤 청크 경계에서도 동일), 다중 토큰 `rel`(`canonical alternate`·`alternate canonical` 등)과 HTML5 숫자 문자 참조(U+0000·서로게이트·범위 초과는 `U+FFFD`, C1은 windows-1252)를 브라우저처럼 처리합니다. 백업 카드의 `마지막 JSON 백업` 한 줄에는 마지막 내보내기 내용(PC·칩·설정)과 지금을 비교한 `지금과 같음` / `이후 변경됨` 힌트가 붙습니다. `versionCode 16`·`versionName 0.1.6`.**

### 1) 실용 개선 — 백업 카드 변경 감지 힌트 `지금과 같음` / `이후 변경됨` (Android · PWA)
- **Android**: `RemoteBackup.backupSignature(Backup)`이 백업이 실제로 담는 내용 — `exportJson`이 쓰는 것과 같은 검증·상한을 거친 PC 프로필(개수·id·라벨·호스트·포트·MAC), URL 칩, 단축키 칩, 트랙패드 설정 5개 — 의 SHA-256 지문을 만듭니다(페어링 토큰과 내보낸 시각은 제외). 내보내기가 파일 쓰기를 마치면 `RemoteBackup.parse(json)`으로 되읽은 문서의 지문을 `RemotePrefs.KEY_LAST_BACKUP_SIG`(`last_backup_sig`, `SafePrefs.getString`으로만 읽음)에 저장하고, 백업 카드 줄은 `RemoteBackup.backupChangeState(저장된 지문, currentBackup())`으로 `지금과 같음`(`BACKUP_CHANGE_SAME`) 또는 `이후 변경됨`(`BACKUP_CHANGE_CHANGED`)을 덧붙입니다. 지문이 없는 이전 버전 내보내기(시각만 저장)는 힌트 없이 기존 줄 그대로입니다.
- **PWA**: `backupSignature(doc)`이 같은 내용의 텍스트 지문을 만들고, 내보내기 성공 시 `localStorage["padremote.lastBackupSig"]`에 저장합니다. `renderBackupLast()`가 현재 `buildBackupJson(false)`와 비교해 ` · 지금과 같음` / ` · 이후 변경됨`을 붙이며, 연결 변경(`renderConnUI`)·칩 추가/삭제(`renderUrlChips`·`renderKeyChips`)·설정 변경(`saveSettings`) 때마다 갱신됩니다.
- **6개 언어**: `backup_same_now`(`지금과 같음` / `same as now` / `与现在相同` / `現在と同じ` / `совпадает с текущим` / `ตรงกับตอนนี้`), `backup_changed_since`(`이후 변경됨` / `changed since` / `之后有变更` / `その後変更あり` / `изменено после` / `มีการเปลี่ยนแปลงภายหลัง`) 추가.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### `AppUpdater` — 태그 속성 값 안의 주석·CDATA, 다중 토큰 `rel`, HTML5 숫자 문자 참조
- **폴백 스캐너의 속성 값 오인 수정**: `readHtmlTag`가 `<head>` 종료 뒤 또는 헤드가 없는 문서에서 쓰는 `scanHtmlTagBytes`(그리고 `tagFromReleasePage`의 폴백)는 `<`를 만나면 무조건 다음 태그/주석 열기로 봤습니다. 그래서 `<body><div title="<!--"><a href="/releases/tag/v0.1.6">`처럼 따옴표 속성 값 안에 닫히지 않은 `<!--`나 `<!DOCTYPE`·`<?…`가 있으면 그 뒤 문서 전체가 주석이 되어 실제 링크를 찾지 못했고(`null`), `<a title="<![CDATA[x" href="/releases/tag/…">`도 `]]>`가 없으면 같은 결과였습니다. 이제 일반 시작/종료 태그는 재개 가능한 **mode 5**(따옴표 인식 태그 헤더)로 들어가 `'`·`"` 값 안에서는 `>`와 `<`가 모두 텍스트이고(값 안의 `/releases/tag/…` 마커는 계속 읽음), 따옴표는 `=` 뒤에서만 열리며(HTML5: 인용 없는 값 안의 `'`는 보통 문자) 태그는 따옴표 밖 첫 `>`에서 끝납니다. 1바이트부터 문서 길이까지 모든 청크 컷에서 한 번에 읽은 결과와 같습니다.
- **다중 토큰 `rel` 재확인**: `isCanonicalElement`/`hasRelToken`이 ASCII 공백(탭·개행·폼피드 포함)으로 나눈 토큰 목록에서 `canonical`을 찾고, 엔티티로 적은 구분자(`alternate&#9;canonical`, `&#x20;`)와 `&#99;anonical`도 디코딩 뒤 토큰으로 인정합니다. `notcanonical`·NBSP·전각 공백·수직 탭(`canonical<VT>x`, HTML5 공백 아님)·쉼표·슬래시·전각 문자·두 번째 `rel` 속성은 canonical이 아닙니다. 다른 속성 값에 `rel='canonical'`이 적혀 있어도, 값에 `>`나 `<!--`가 있어도 링크 자체의 `rel`을 읽습니다.
- **HTML5 숫자 문자 참조**: `decodeHtmlEntities`가 `&#0;`·서로게이트(`&#xD800;`·`&#xDFFF;`)·`&#x110000;` 이상을 `U+FFFD`로 바꾸고(이전에는 0을 버리고 서로게이트를 고립된 char로 남겼음), C1(0x80~0x9F)은 windows-1252로 매핑합니다(`&#x80;` → `€`). `&#x2F;`·`&#47;`로 조립한 `/releases/tag/v0.1.6`이 canonical로 인정되고, `U+FFFD`가 섞인 태그는 거부됨을 테스트로 고정했습니다.
- **`isSymlink`/`updatesDirSafe`/고아 `.part` 6시간 경계 재확인**: 정확히 6시간 된 `.part`는 남고 1ms 지나면 지워지며, `.part` 자리에 심어 둔 심볼릭 링크는 나이와 무관하게 즉시 풀리고(대상 파일은 그대로), 링크된 디렉터리는 거부됨을 다시 고정했습니다.

#### PC 서버 (`pc-server/padremote_server.py`) · Win32 (`padremote_win.py`) — 경계 재점검
- **프레이밍·가드**: `Transfer-Encoding`(빈 값 포함) 400 + 연결 종료, 중복 `Content-Length` 400 + 종료, 중복 `Host`/`Origin` 403, 외부 `Origin`·`Sec-Fetch-Site: cross-site` 403, 본문 있는 `GET`은 200 응답에 `Connection: close`를 붙이고 잔여 바이트를 드레인, CORS 헤더 없음, 정상 요청은 거절 뒤에도 200 `serverVersion: 0.1.6` — 실제 HTTP 소켓으로 재확인.
- **로그·`config.json`**: `sanitize_log_path`가 `U+2028`/`U+2029`·CRLF를 `?`로 평탄화하고, `config.json`이 심볼릭 링크면 대상을 읽지도 바꾸지도 않은 채 새 토큰을 원자적으로(`O_EXCL` 임시 파일 → `os.replace`) 발급합니다.
- **Win32**: `BaseException` 해제 정리와 `_volume_lock`/`_input_lock` 직렬화를 소스 불변식으로 재확인. `VERSION = "0.1.6"`.

#### Android / PWA — SafePrefs·상태 일관성 재확인
- **`SafePrefs` 전수 0건**: 모든 소스 파일 정적 스캔에서 `SafePrefs.java` 밖 원시 SharedPreferences getter는 0건이고, 새 `last_backup_sig`도 `snap(c).getString(...)`으로만 읽습니다.
- **상태 일관성**: 회전·백그라운드 복귀 때 복사 피드백 복원, 백업 지문 비교는 `buildSettingsPage`가 현재 상태로 계산하므로 화면 재구성 뒤에도 최신입니다. PWA는 연결·칩·설정 변경 때마다 백업 카드 힌트를 다시 그립니다.
- `APP_VERSION = "0.1.6"`, `sw.js` 캐시 `padremote-v0.1.6`(네트워크 우선 유지, `/setup.js` 제외, 이전 캐시 삭제), `MIN_SERVER_COMPAT 0.0.6` 유지.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.6`, `AppUpdater.USER_AGENT PadRemote/0.1.6`, manifest `versionCode 16`/`versionName 0.1.6`, `padremote_core.py VERSION 0.1.6`, `sw.js` 캐시 `padremote-v0.1.6`, `APP_VERSION 0.1.6`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.6.md` 갱신.

## 변경점 (v0.1.5) — HTML5 따옴표 인식 canonical 파서·헤드 토크나이저·파이프라인 요청 기한·백업 스탬프 감사 (15번째 릴리스)

**앱 업데이터가 이제 HTML5 토크나이저처럼 태그와 속성을 읽습니다. 다른 속성 값이나 `<script>`·`<style>`·`<title>`·`<textarea>` 내용 안의 가짜 `rel='canonical'` 링크와, 주석·속성 값·스크립트 문자열 안의 가짜 `</head>`는 더 이상 페이지의 진짜 canonical 링크를 이기지 못하고, 어떤 청크 경계에서 읽어도 결과가 같습니다. PC 서버의 요청 기한 리더는 버퍼에 이미 들어온 파이프라인 요청도 요청 시작부터 5초 시계를 돌리고, 동시 연결 상한 계산은 스레드 시작 실패 때 다른 연결의 슬롯을 두 번 놓지 않으며, 로그 경로의 U+2028/U+2029도 `?`로 바꿉니다. 연결 진단·라벨·칩·히스토리 자르기는 이모지(서로게이트 쌍)를 반으로 자르지 않고, Android·PWA의 `✓ 복사됨` 피드백은 백그라운드·회전·탭 숨김에서 즉시 복원되며, PC 연결 카드의 백업 영역에 `마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 2대` 한 줄이 표시됩니다. `versionCode 15`·`versionName 0.1.5`.**

### 1) 실용 개선 — 백업 카드의 `마지막 JSON 백업` 한 줄 (Android · PWA)
- **Android**: 연결 · 설정의 PC 연결 카드 백업 영역에 `마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 2대` 한 줄을 표시합니다. 내보내기가 실제로 파일에 쓰기를 마치면 시각을 `RemotePrefs.KEY_LAST_BACKUP`(`last_backup_ms`, `SafePrefs.getLong`으로만 읽음)에 `long`으로 저장하고, 아직 내보낸 적 없으면 `마지막 JSON 백업: 아직 없음 · 저장된 PC N대`를 보여 줍니다. 시각은 활성 언어의 `M월 d일 HH:mm`(영어 `MMM d, HH:mm` 등) 형식에 상대 나이(`방금 전`, `3분 전`…)를 괄호로 덧붙입니다(`RemoteBackup.lastBackupLine`, `localStamp`).
- **PWA**: PC 연결 카드의 백업 영역에 `마지막 JSON 백업: 12월 26일 16:05 (방금 전) · 저장된 PC 1대`(또는 `0대`) 한 줄을 표시합니다(`#backupLast`). 내보내기 버튼의 저장이 성공하면 `localStorage["padremote.lastBackupAt"]`에 시각을 기록하고, 연결 정보가 바뀌면(`renderConnUI`) 함께 갱신합니다.
- **6개 언어**: `backup_last_line`, `backup_last_never` 추가.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### `AppUpdater` — HTML5 canonical 파서 · 헤드 토크나이저
- **가짜 `rel='canonical'` 차단**: 이전 `extractPriorityTag`는 `<link>`·`<meta>`가 아닌 태그에서 다음 바이트로만 넘어가서, `<div title="<link rel='canonical' href='/releases/tag/v9.9.9'>">`처럼 다른 요소의 속성 값 안에 적힌 가짜 링크나 `<script>`·`<style>`·`<title>`·`<textarea>` 문자열 안의 가짜 링크를 실제 요소로 착각해 진짜 canonical보다 먼저 채택했습니다. 이제 비-`<link>`/`<meta>` 요소는 인용 부호를 인식하는 HTML5 속성 파서(`findTagEnd`)로 태그 끝까지 건너뛰고, `script`·`style`·`textarea`·`title`·`xmp`·`iframe`·`noembed`·`noframes`·`noscript`는 짝이 맞는 종료 태그까지(대소문자 무시, `</scriptx>` 같은 접두는 제외) 내용을 건너뜁니다. `isCanonicalElement(data, from, tagEnd)`가 요소의 `rel` 토큰 목록에 `canonical`이 있는지 판정하며, 다른 속성 값 안의 `rel='canonical'` 텍스트·`data-rel`·중복 `rel`(HTML5처럼 첫 값 우선)에 속지 않습니다.
- **가짜 `</head>` 차단**: 이전 헤드 종료 찾기는 바이트 검색이라 주석·속성 값·스크립트 문자열 안의 `</head>`에서 헤드를 일찍 닫았고, 그러면 앞선 `extractPriorityTag`가 잘린 지점에서 열린 주석/태그를 만나 `null`을 돌려주어 폴백 스캔이 먼저 나오는 alternate 링크(v9.9.9)를 집었습니다. 이제 `scanHeadClose`가 HTML5처럼 헤드를 토큰화합니다 — 주석(`<!-->`·`<!--->`·`--!>` 포함), DOCTYPE(따옴표 안 `>` 무시), CDATA, 처리 명령/보그스 주석, 따옴표 인식 태그, raw text — 상태가 `st`에 남아 1바이트씩 읽어도 전체 버퍼 한 번 읽기와 같은 결과를 냅니다. `</HEAD >`, `</head foo=">">`도 처리합니다.
- **혼합 매트릭스 청크 경계**: 주석·DOCTYPE·CDATA·PI·보그스 주석·인용 속성(`>` 포함)·`script`/`style`/`title`/`textarea`·가짜 canonical·가짜 `</head>`·abrupt comment·진짜 alternate·진짜 canonical을 한 문서에 섞은 페이지를 **1바이트부터 문서 길이까지 모든 컷**으로 읽어 `v0.1.5`가 나오는지 회귀 테스트로 고정했습니다.
- **`updatesDirSafe` 부모 심링크**: 정규화 경로 비교만으로는 양쪽이 모두 정규화되어 `updates`의 바로 위 부모가 심볼릭 링크인 경우를 잡지 못했습니다. 이제 `dir.getAbsoluteFile().getParentFile()`이 링크면 거부합니다(`cleanupStaleApks`·`storeVerifiedApk`·`apkFileIntact` 모두 같은 검사 사용).
- **고아 `.part` 6시간 경계 재확인**: 실제 파일 mtime으로 정확히 6시간이면 남고 1ms 지나면 지워지는지 `cleanupStaleApks(…, nowMs)`로 고정했습니다.

#### PC 서버 (`pc-server/padremote_server.py`)
- **파이프라인 버퍼 요청의 기한 누락 수정**: 첫 요청과 함께 다음 요청의 첫 바이트 1개를 보내면 그 바이트는 첫 요청의 `recv`에 함께 들어와 버퍼에 남습니다. `begin_request()`가 `_deadline`을 `None`으로 되돌리므로 다음 요청은 추가 `recv`가 돌아올 때까지 5초 기한 없이 30초 유휴 타임아웃을 기다렸습니다(테스트로 확인). 이제 버퍼에 요청 바이트가 있으면 `begin_request()` 시점에 5초 기한을 시작하고 소켓 타임아웃도 남은 시간으로 맞춥니다. 빈 유휴 keep-alive 연결은 기존대로 첫 바이트 전까지 기한이 없습니다.
- **동시 연결 슬롯 이중 감소 수정**: `process_request()`가 슬롯을 잡은 뒤 워커 스레드 시작이 실패하면 `except`에서 한 번 감소시키고 다시 던졌고, socketserver의 `_handle_request_noblock`이 `shutdown_request()`를 호출해 한 번 더 감소시켰습니다. 다른 연결이 살아 있을 때 이 이중 감소는 상한보다 1개 더 허용하는 결과로 이어집니다. 이제 슬롯은 `shutdown_request()` 한 곳에서만 반환합니다.
- **로그 줄 위조 방어 보강**: `sanitize_log_path()`가 C0/C1 제어문자와 함께 U+2028/U+2029도 `?`로 바꿉니다.
- **클라이언트 연결 리셋 조용히 종료**: `_RequestDeadlineReader._recv_more`가 `ConnectionResetError` 같은 `OSError`를 EOF로 다뤄, 탭을 닫거나 Wi-Fi가 끊긴 폰의 리셋마다 socketserver가 트레이스백을 찍지 않습니다(시간 초과는 기존대로 기한 판정).
- **긴 URL·헤더·비UTF-8 요청**: 70,000자 URL은 414 `Request-URI Too Long`, 70,000자 헤더는 431과 `Connection: close`, 비UTF-8 경로 `/ÿþ`는 404, 비UTF-8 메서드는 501, 비UTF-8 헤더가 붙은 정상 API 요청은 200으로 처리되고 서버가 계속 정상 동작함을 HTTP 테스트로 고정했습니다.
- `VERSION = "0.1.5"`.

#### Win32 (`pc-server/padremote_win.py`)
- `_try_keyup`·`_try_mouse_up`이 `Exception`만 잡아 해제 도중 `KeyboardInterrupt` 같은 `BaseException`이 나오면 같은 정리 루프의 나머지 키/버튼 해제가 건너뛰어질 수 있었습니다. 이제 `BaseException`까지 삼킵니다.
- `clipboard_set()`의 `GlobalAlloc`·`GlobalLock`·`memmove` 예외가 그대로 전파되던 것을 `BackendError`로 매핑하고, `GlobalLock` 실패 시 `GlobalFree`로 핸들을 해제하는 동작은 그대로 유지합니다.

#### Android — 서로게이트 쌍 절단 안전 · 복사 피드백 상태 일관성
- **`TextLimits` 신규**: `cut(s, maxChars)`가 UTF-16 서로게이트 쌍(이모지) 사이를 자르려 하면 한 칸 앞으로 물러납니다. `AppUpdater.summarizeBody`(릴리스 노트 말줄임), `RemoteProtocol.typeText`/`clipboardSet`(MAX_TEXT 200,000), `ClipHistory.clean`(MAX_ENTRY 400), `PcProfiles` 라벨/복제 라벨, `QuickChips` 라벨/hostOf, `MainActivity` 프로필 이름 자르기가 모두 이 함수를 씁니다.
- **연결 진단 `oneLine`**: 서로게이트 쌍은 두 char가 모두 예산 안에 들어갈 때만 유지하고, 예산에 반만 들어가면 통째로 버리고, 짝 없는 서로게이트는 `?`로 바꿉니다. U+2028/U+2029는 공백 유지.
- **복사 피드백 상태 일관성**: `copyFromButton`은 새 복사 전에 `restoreCopyFeedback()`으로 이전 버튼을 먼저 복원합니다(한 번에 하나만 `✓ 복사됨`). `onPause()`·`onResume()`과 `render()`(회전·테마·언어 재구성) 앞에서도 즉시 복원하고 예약 콜백을 취소해, 백그라운드나 회전 뒤 `✓ 복사됨`·비활성 상태로 남지 않습니다. 지연 복원 콜백은 자신이 예약된 버튼일 때만 동작합니다.
- **`Lang.format` 단일 패스 재확인**: 치환값 안의 `{2}`는 다시 치환되지 않고, 같은 자리표시자 반복·범위 밖 `{3}`·`{0}`·닫히지 않은 `{1`는 리터럴로 남음을 테스트로 고정했습니다.

#### PWA (`pc-server/web/`)
- **서로게이트 쌍 절단 안전**: `cutUnits(s, max)`를 추가해 URL·단축키 칩 라벨(24), 호스트 폴백(24), 보낸 기록(400), PC 이름(40), 백업 프로필 라벨(40), 가져온 라벨(24), 호스트(253) 자르기에 사용합니다. `diagOneLine`도 쌍이 예산에 반만 들어가면 통째로 버리고 짝 없는 서로게이트는 `?`로 바꿉니다.
- **복사 피드백 상태 일관성**: `copyFromButton`이 원래 라벨을 버튼 요소(`__copyOriginal`)에 기억하고, `restoreCopyButton`/`restoreAllCopyFeedback`이 `visibilitychange`(숨김)과 `pagehide`에서 대기 중인 `✓ 복사됨` 버튼을 즉시 되돌립니다. `/setup`의 `setup.js`도 같은 방식으로 복원합니다.
- **백업 카드 한 줄**: `#backupLast`에 마지막 JSON 백업 시각·나이와 저장된 PC 수를 표시합니다(위 실용 개선).
- `APP_VERSION = "0.1.5"`, `sw.js` 캐시 `padremote-v0.1.5`(네트워크 우선 유지, `/setup.js` 제외, 이전 캐시 삭제), `MIN_SERVER_COMPAT 0.0.6` 유지. 360px 규칙·뉴트럴 팔레트 유지.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.5`, `AppUpdater.USER_AGENT PadRemote/0.1.5`, manifest `versionCode 15`/`versionName 0.1.5`, `padremote_core.py VERSION 0.1.5`, `sw.js` 캐시 `padremote-v0.1.5`, `APP_VERSION 0.1.5`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.5.md` 갱신.

## 변경점 (v0.1.4) — slowloris 5초 요청 기한·503 동시 연결 상한·config.json 심링크 방어·복사 ✓ 피드백 감사 (14번째 릴리스)

**PC 서버가 요청 첫 바이트부터 5초 안에 요청 전체(요청 줄·헤더·본문)를 받지 못하면 연결을 닫아 한 바이트씩 흘리는 slowloris를 막고, 동시 연결 상한(64)을 넘는 연결은 스레드를 만들지 않고 즉시 503 `server_busy`로 거절합니다. `config.json`은 심볼릭 링크를 따라 읽지 않고 배타적 임시 파일(`O_EXCL`·0600·fsync)을 원자적으로 교체하며, Win32 입력·클립보드·절전 예외는 안전하게 복구합니다. 앱 업데이터는 링크된 `updates` 디렉터리를 거부하고 6시간이 지난 고아 `.part`만 정리하며, 0바이트만 돌려주는 스트림에서 멈추지 않고, SHA-256 줄의 제어문자·BOM을 엄격히 거부합니다. Android·PWA의 복사 버튼과 PC `/setup` 페이지의 페어링 URL·토큰 복사 버튼은 복사 직후 버튼이 `✓ 복사됨`으로 바뀌고, 탭을 숨겼다 돌아와도 멈춘 핑·이동 루프와 실패한 수정 키 해제가 복구됩니다. `versionCode 14`·`versionName 0.1.4`.**

### 1) 실용 개선 — 복사 버튼의 명확한 `✓ 복사됨` 피드백 (Android · PWA · PC `/setup`)
- **Android**: 연결 · 설정의 `PC 서버 실행 명령 복사`·`연결 진단 복사` 버튼은 복사가 실제로 성공하면 1.8초(`COPY_FEEDBACK_MS = 1800`) 동안 버튼 글자가 `✓ 복사됨`으로 바뀌고(누르지 못하게 잠시 비활성) 끝나면 원래 글자로 돌아옵니다. 클립보드에 쓰지 못하면 성공 문구 대신 `복사하지 못했어요.`를 보여 줍니다(`copyToClipboard()`가 실제 성공 여부를 반환).
- **PWA**: 연결 · 설정의 같은 두 버튼이 복사 성공 시 `✓ 복사됨`으로 바뀌었다가 1.8초 뒤 원래 글자로 돌아오고(토스트도 함께), 실패하면 `복사하지 못했어요.`만 보여 주고 버튼 글자는 그대로 둡니다(`copyFromButton()`).
- **PC `/setup` 페이지**: `PAIRING URL`·`TOKEN` 옆에 `페어링 URL 복사`·`토큰 복사` 버튼을 추가했습니다(`web/setup.js`, CSP `script-src 'self'` 외부 스크립트). 누르면 `✓ 복사됨`, 실패하면 `복사 실패`로 바뀌었다가 1.8초 뒤 돌아옵니다. 토큰은 페이지에 이미 표시된 값을 DOM에서 읽기만 하고 어디에도 저장·전송하지 않습니다.
- **6개 언어**: `copy_done_label`(`✓ 복사됨` / `✓ Copied` / `✓ 已复制` / `✓ コピーしました` / `✓ Скопировано` / `✓ คัดลอกแล้ว`) 추가.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### PC 서버 (`pc-server/padremote_server.py`) — slowloris 기한 · 동시 연결 상한
- **slowloris 전체 요청 기한 5초**: 이전에는 소켓 타임아웃이 30초여서 한 바이트마다 타임아웃이 다시 시작됐고, 요청 줄·헤더를 조금씩 흘려 보내는 클라이언트 하나가 워커 스레드를 사실상 무한정 붙잡을 수 있었습니다. 이제 `Handler.setup()`이 소켓 리더를 `_RequestDeadlineReader`로 바꿔, 요청의 **첫 바이트가 도착한 순간**부터 5초(`REQUEST_DEADLINE_S = 5.0`)를 절대 기한으로 삼고 매 recv마다 남은 시간만 소켓 타임아웃으로 무장합니다. 요청 줄·헤더·본문(POST) 중 어느 단계든 기한을 넘기면 `TimeoutError`로 연결을 닫습니다. 유휴 keep-alive 연결은 첫 바이트 전까지 기존 30초 타임아웃을 그대로 쓰고, 요청이 끝나면 타임아웃을 30초로 되돌립니다. 파이프라인(한 번에 보낸 두 요청)과 keep-alive 재사용도 회귀 테스트로 확인했습니다.
- **503 동시 연결 상한(비차단 거절)**: `MAX_CONCURRENT_CONNECTIONS = 64`를 넘는 연결은 `process_request()`가 accept 스레드에서 스레드를 새로 만들지 않고 `HTTP/1.1 503 Service Unavailable`(`{"ok": false, "error": "server_busy"}`, `Retry-After: 1`, `Connection: close`)를 짧은 타임아웃(0.2초)으로 쓴 뒤 즉시 닫습니다. 슬롯은 연결이 실제로 끝날 때(`shutdown_request`)만 반환되고, `busy_rejections`로 거절 횟수를 셉니다. 상한을 넘겼다가 한 연결이 끝나면 다음 요청은 정상 200으로 처리됩니다.
- `VERSION = "0.1.4"`.

#### `config.json` 심볼릭 링크 방어 · 원자적 쓰기 (`pc-server/padremote_core.py`)
- **심볼릭 링크 방어**: `load_or_create_token()`은 `config.json`이 심볼릭 링크이면 그 대상을 읽지 않습니다(링크가 가리키는 다른 파일의 토큰을 재사용하던 문제). 링크는 손상된 설정으로 보고 새 토큰을 발급하며, `os.replace(tmp, config_path)`가 링크 자체를 새 정규 파일로 바꿉니다(링크 대상은 무변경). POSIX에서는 `O_NOFOLLOW`로 확인 후 열기 경쟁까지 막습니다.
- **원자적 쓰기**: 새 파일은 `O_WRONLY | O_CREAT | O_EXCL | O_NOFOLLOW`(0600)로 배타적으로 만들어 `flush`+`fsync` 후 `os.replace`로 교체합니다. 실패하면 `.tmp`를 지우고 `OSError`를 그대로 올려 `main()`이 경로와 함께 안내합니다. 성공 시 임시 파일이 남지 않고 권한은 0600입니다.

#### Win32 (`pc-server/padremote_win.py`) — 입력 · 클립보드 · 절전 예외 시 안전 복구
- **클릭 버튼 다운 고착 방지**: `click()`은 버튼 다운 뒤 홀드 중 예외나 짧은 `SendInput`(버튼 업 실패)이 나면 `_try_mouse_up()`으로 버튼 업을 한 번 더 시도한 뒤 예외를 그대로 올립니다. 버튼 다운 자체가 실패하면 업을 보내지 않습니다.
- **클립보드 직렬화·항상 닫기·오류 매핑**: `_clipboard_lock`으로 동시 요청 스레드의 클립보드 읽기/쓰기를 직렬화하고, `OpenClipboard`가 예외를 던져도 재시도합니다. `CloseClipboard`·`GlobalUnlock`·`GlobalFree`는 예외를 삼켜 원래 오류를 가리지 않으며, `GetClipboardData`/`GlobalLock`/`EmptyClipboard`/`SetClipboardData`의 예외는 `BackendError`로 매핑합니다(전역 핸들은 실패 시 항상 해제).
- **절전·전원 예외 매핑**: `lock`/`screen_off`/`sleep`/`restart`/`shutdown`의 ctypes·`OSError`·반환값 0을 모두 `BackendError`로 보고(API는 500 `backend_error`), 실패 후에도 서버가 정상 응답합니다.

#### `AppUpdater` / `UpdateProvider` / `UpdateCenter` (Android)
- **링크된 `updates` 디렉터리 거부**: `AppUpdater.updatesDirSafe()`가 `cache/updates` 자체가 심볼릭 링크이거나 링크를 통해 다른 곳으로 풀리면 거부합니다. `cleanupStaleApks`·`storeVerifiedApk`·`apkFileIntact`(부모가 링크면 거부)가 모두 이 검사를 쓰고, `UpdateProvider.safeUpdatesDir()`가 링크·비디렉터리·캐시 밖 경로를 거부하며 `resolveApk`·`pendingApk`·`signerState`·`launchInstall`·다운로드 저장이 모두 이를 통과해야 동작합니다. 링크를 통한 목록·쓰기·삭제가 링크 대상을 건드리지 않음을 테스트로 고정했습니다.
- **고아 `.part` 6시간 규칙**: `cleanupStaleApks`·`storeVerifiedApk`는 `PadRemote-*.apk.part` 정규 파일을 수정 시각이 6시간(`ORPHAN_PART_MAX_AGE_MS`)을 넘긴 고아일 때만 지웁니다(시각 모름·미래 시각·6시간 이내는 유지). 다운로드 스레드가 쓰는 중인 `.part`를 UI 스레드 정리가 지워 rename이 실패하던 경쟁을 막습니다. `.part` 심볼릭 링크는 나이와 무관하게 즉시 링크만 해제합니다.
- **멈춘 0바이트 스트림 방어**: `readText()`(릴리스 JSON)와 `readDownloadBody()`(APK 다운로드)가 `read()`의 0을 EOF로 오인해 잘린 본문을 성공으로 돌려주던 문제를 고쳤습니다. 연속 0 읽기 16회(`MAX_ZERO_READS`)까지는 허용하고 그 이상은 `IOException("empty read")`로 실패합니다.
- **`parseSha256File` 엄격화**: 파일 맨 앞의 UTF-8 BOM만(중복 포함) 벗기고, 줄 앞뒤 공백은 스페이스·탭만 자릅니다(`String.trim()`이 NUL·ESC 등을 삼키던 문제). 줄 안의 C0/DEL/C1 제어문자, U+2028/U+2029, 줄 중간의 U+FEFF는 그 줄을 무효로 합니다. 유효한 줄이 있으면 기존처럼 그 줄을 쓰고, 잘못된 줄은 무시합니다.

#### Android — `SafePrefs` 전수 0건 · 회전/백그라운드 상태 일관성
- **`SafePrefs` 전수 점검**: 남아 있던 원시 SharedPreferences getter(`Languages.saved/resolve`, `LauncherIcons.selected`, `ThemePreference.mode`)를 `getAll()` 스냅샷 기반 `SafePrefs`(신규 `contains()`)로 바꿔 `SafePrefs.java` 밖의 원시 getter를 0건으로 만들었고, 정규식 전수 스캔 테스트로 고정했습니다.
- **수정 키 해제 실패 재시도**: `sweepModifiersAsync()`가 `connected`가 아니어도 설정된 PC가 있으면 전송하고, 실패하면 `modsSweepPending`을 남겨 다음 성공 응답(`applyConnectionState`)에서 다시 보냅니다(드래그 잠금 해제 `dragReleasePending`과 같은 규칙).

#### PWA (`pc-server/web/`)
- **복사 ✓ 피드백**: 위 실용 개선. `copyFromButton()`은 성공 시 버튼을 `✓ 복사됨`으로 1.8초(`COPY_FEEDBACK_MS`) 바꾸고 실패 시 `복사하지 못했어요.`만 보여 줍니다.
- **탭 숨김/복귀 상태 일관성**: `pingSeq` 세대 번호로 숨김 전에 떠 있던 핑 응답을 버리고 복귀 시 `pingBusy`를 새로 시작해, 백그라운드에서 멈춘 핑이 복귀 핑을 영영 막던 문제를 고쳤습니다. `moveGen`/`scrollGen`으로 숨김 시 진행 중이던 이동·스크롤 루프를 무효화하고 `moveBusy`/`scrollBusy`를 내려, 복귀 후 첫 드래그가 먹히지 않던 문제를 고쳤습니다. `adoptStoredConnection()`은 다른 탭의 연결 정보를 채택하면 즉시 `renderConnUI()`로 배지를 갱신합니다.
- **수정 키 해제 재시도**: `clearMods(true)`는 연결 상태가 '연결됨'으로 보일 때만이 아니라 PC가 설정돼 있으면 `sendModSweep(true)`를 보내고, 실패하면 `modsSweepPending`을 남겨 다음 성공 요청에서 다시 보냅니다.
- `APP_VERSION = "0.1.4"`, `sw.js` 캐시 `padremote-v0.1.4`(네트워크 우선 유지, `/setup.js`는 캐시 제외, 이전 캐시 삭제), `MIN_SERVER_COMPAT 0.0.6` 유지. 360px 규칙·뉴트럴 팔레트 유지.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.4`, `AppUpdater.USER_AGENT PadRemote/0.1.4`, manifest `versionCode 14`/`versionName 0.1.4`, `padremote_core.py VERSION 0.1.4`, `sw.js` 캐시 `padremote-v0.1.4`, `APP_VERSION 0.1.4`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.4.md` 갱신.

## 변경점 (v0.1.3) — 요청 밀수·손상 config 복구·0바이트 스트림·심링크 keepName 감사 (13번째 릴리스)

**PC 서버가 중복 `Content-Length`(첫 줄이 0이어도)·값이 빈 `Transfer-Encoding` 헤더·중복 `Host`/`Origin`으로 밀수하지 못하게 막고 연결을 닫을 때 대기 바이트를 조용히 비우며(드레인), 손상된 `config.json`(BOM·과대/바이너리·URL에 안전하지 않은 토큰)을 새 토큰으로 복구하는 심층 감사 릴리스입니다. 앱 업데이터는 0바이트만 돌려주는 스트림에서 무한 루프하지 않고, `cleanupStaleApks`는 대기 APK 이름과 같은 심볼릭 링크도 남기지 않습니다. 연결 진단은 유니코드 줄 바꿈(U+2028/U+2029)으로 줄을 위조할 수 없고, `Lang.format`은 단일 패스 치환으로 바뀌었습니다. 연결 · 설정의 "마지막 성공" 줄이 지금 PC 서버의 버전과 핑 지연을 함께 보여 줍니다. `versionCode 13`·`versionName 0.1.3`.**

### 1) 실용 개선 — "마지막 성공" 줄에 PC 서버 버전 · 핑 지연 표시
- **Android**: PC 연결 카드의 "마지막 성공: …" 줄이 그 PC에서 기록한 PC 서버 버전과 `GET /api/ping` 왕복 지연을 함께 표시합니다(예: "마지막 성공: 방금 전 · v0.1.3 · 4ms"). `ProfileStatus.withServerInfo()`로 저장된 PC 상태 캡션과 같은 형식을 공유하고, `v` 접두가 중복되지 않게 정리합니다.
- **PWA**: 연결 · 설정 카드의 "마지막 성공: 방금 전 (14:50)" 줄에 `· v0.1.3`처럼 PC 서버 버전을 덧붙입니다.
- 서버 버전은 `GET /api/status`·`GET /api/ping`에서 이미 받아 기록하던 값이라 추가 요청은 없습니다.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### PC 서버 (`pc-server/`) — 요청 밀수 경계 · 잔여 바이트 드레인
- **중복 `Content-Length`로 인한 밀수**: `GET /api/status`에 `Content-Length: 0`과 `Content-Length: N`을 함께 보내면 이전 `_request_has_body()`는 첫 줄(0)만 읽어 "본문 없음"으로 판단하고 keep-alive 연결을 유지했습니다. 뒤따르는 N바이트가 다음 요청으로 파싱돼 두 번째 응답(200)까지 나왔습니다. 이제 모든 `Content-Length` 줄을 검사해 두 줄 이상이거나 값이 정확히 `0`이 아니면 "본문 있음"으로 보고 연결을 닫습니다(GET·HEAD·OPTIONS + POST 비 API 경로 404에 모두 적용).
- **값이 빈 `Transfer-Encoding` 헤더**: `Transfer-Encoding: `(빈 값)이면 `headers.get()`이 빈 문자열을 돌려줘 `if`에서 거짓이 되어 `Content-Length`와 함께 통과했습니다(POST 200). 이제 헤더의 **존재**(빈 값 포함)만으로도 거부합니다 — POST는 400 `bad_request`+연결 종료, GET/HEAD/OPTIONS는 본문 있음으로 보고 응답 뒤 종료.
- **중복 `Host`/`Origin` 헤더**: 같은 요청에 `Host`(또는 `Origin`) 헤더가 두 줄 이상이면 403 `forbidden_host`/`forbidden_origin`으로 거부합니다(프록시와 이 서버가 다른 authority를 볼 수 있는 요청).
- **잔여 바이트 드레인**: 본문을 읽지 않는 응답은 연결을 닫으므로(`Connection: close`), 읽지 않은 본문이 소켓에 남은 채 닫히면 커널이 TCP RST를 보내 아직 읽지 않은 응답을 잃을 수 있습니다. `Handler.finish()`가 연결을 닫을 때 이미 도착한 바이트만(select로 확인, 최대 64 KiB, 0.25초) 조용히 읽어 버립니다. 대기 바이트가 없는 정상 종료는 지연 없이 그대로 닫습니다.
- **손상된 `config.json` 복구**: 파일은 최대 64 KiB만 읽고(그보다 크면 손상으로 보고 재발급) 선두 UTF-8 BOM은 벗겨 유효한 토큰을 복구합니다. 토큰은 16~128자의 URL/헤더에 안전한 `A-Za-z0-9-_.~`만 재사용합니다(제어문자·공백·`&`·`#`·`%`·`+`·비ASCII·과대 토큰은 새 32자 hex로 재발급 — 이전에는 페어링 URL·콘솔 QR·헤더에 그대로 들어가 쿼리를 쪼개거나 콘솔 줄을 위조할 수 있었습니다). 비UTF-8·빈 파일도 새 토큰으로 복구합니다.
- `VERSION = "0.1.3"`.

#### `AppUpdater` (Android) — 0바이트 스트림 · DOCTYPE 내부 서브셋 · 심볼릭 링크
- **0바이트 스트림 무한 루프**: `readHtmlTag()`가 `in.read(buf)`의 반환값 0을 그대로 `continue`해, 0만 돌려주는 스트림(고장 난 래퍼)에서 예산이 차지 않아 영원히 돌던 문제를 고쳤습니다. 연속 0 읽기 16회(`MAX_ZERO_READS`)까지는 허용하고 그 이상은 `IOException("empty read")`로 끝냅니다. 몇 번의 0 읽기 뒤 정상 데이터가 오면 그대로 태그를 찾습니다.
- **DOCTYPE 내부 서브셋 선형 처리**: `<!DOCTYPE html [ <!ENTITY x "a>b"> … ]>`처럼 내부 서브셋의 따옴표 안에 `>`·`-->`·`</head>`가 들어 있어도 전체 스캔과 청크 스캐너 모두 같은 규칙으로 건너뜁니다. 2만 엔티티(~37만 자) 내부 서브셋을 7바이트씩 읽어도 선형(2초 미만)이며 1~24바이트 컷 모두 같은 canonical 태그를 돌려줍니다.
- **`cleanupStaleApks`가 심볼릭 링크를 keepName으로도 남기지 않음**: `keepName`(또는 `keepName + ".idsig"`)과 같은 이름의 심볼릭 링크가 "유지" 규칙에 걸려 남던 문제를 고쳐, 링크는 링크 자체만 삭제(대상 무변경)하고 정규 파일만 유지합니다.
- `PadRemote-` 접두 보호·`apkFileIntact`/`storeVerifiedApk`의 기존 심볼릭 링크 방어는 회귀 테스트로 재확인했습니다.

#### `ConnectionDiagnostics` · `Lang` · PWA
- **유니코드 줄 바꿈**: `ConnectionDiagnostics.oneLine()`과 PWA `diagOneLine()`이 U+2028/U+2029(줄/단락 구분자)도 공백으로 바꿔 PC 이름에 넣어도 진단 8줄 블록에 줄을 위조할 수 없습니다. 토큰 미포함은 그대로입니다.
- **`Lang.format` 단일 패스 치환**: 인자마다 `String.replace`를 반복하던 방식을 한 번의 왼쪽→오른쪽 스캔으로 바꿔, 값이 `{2}` 같은 자리표시자를 품어도 다른 인자로 다시 치환되지 않습니다. `{0}`·`{01}`·범위 밖·단어 자리표시자는 그대로 둡니다.
- **PWA 진단 타임스탬프 방어**: 저장된 `lastOkAt`/`lastFailAt`이 숫자가 아니면 "NaN일 전" 대신 "마지막 성공: 없음"/"?"로 표시합니다.
- **PWA 백업 상한을 UTF-8 바이트로**: `parseBackupText()`가 UTF-16 코드 단위가 아닌 UTF-8 바이트(최대 256 KiB)로 검사합니다(한글 9만 자 = 270 KB 거부, 같은 길이 ASCII 통과).
- **회전·탭 숨김 때 대기 중인 스크롤 버림**: `reanchorOnRotation()`과 `resetPointerGesture()`가 보내지 않은 스크롤 노치(`pendScroll`)·이동(`pendMove`)도 비웁니다.
- `APP_VERSION = "0.1.3"`, `sw.js` 캐시 `padremote-v0.1.3`(네트워크 우선 유지, 이전 캐시 삭제).

#### Win32 (재점검)
- 수정 키 해제(`release_modifiers`·`_combo`·`_hold`·`_tap`)의 예외 안전과 `_volume_lock`→`_input_lock` 잠금 순서, 볼륨·입력 스레드 직렬화를 회귀 테스트로 다시 확인했습니다(코드 변경 없음).

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.3`, `AppUpdater.USER_AGENT PadRemote/0.1.3`, manifest `versionCode 13`/`versionName 0.1.3`, `padremote_core.py VERSION 0.1.3`, `sw.js` 캐시 `padremote-v0.1.3`, `APP_VERSION 0.1.3`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.3.md` 갱신.

## 변경점 (v0.1.2) — HTML5 빈 주석·타입 안전·토큰 재발급 경계 감사 (12번째 릴리스)

**앱 업데이터의 HTML 스캐너가 HTML5 빈 주석(`<!-->`·`<!--->`)과 `--!>`·CDATA를 바로 처리하도록 고치고, `SharedPreferences`의 잘못된 타입 값으로 인한 `ClassCastException`을 `getAll()` 기반 `SafePrefs`로 막았으며, PC 서버 토큰 파일 재발급 경계(비객체 JSON·숫자 토큰·동시 첫 실행)와 IPv6 페어링 URL 대괄호를 보강한 심층 감사 릴리스입니다. 상태 배지가 401에서 '토큰 확인 필요'를 표시하고, 다른 탭이 저장한 새 토큰을 자동 반영하며, PWA는 화면 회전 중 커서 점프와 백그라운드 복귀 시 남은 제스처를 정리합니다. `versionCode 12`·`versionName 0.1.2`.**

### 1) 실용 개선 — 상태 배지 '토큰 확인 필요' · 다른 탭 토큰 자동 반영 · 회전 안전
- **Android 상태 배지**: `lastErrorTag`가 `unauthorized`이면 상태 텍스트가 '끊김' 대신 `conn_status_unauthorized`("토큰 확인 필요")를 표시하고, 부제가 `pad_unauthorized_hint`("토큰이 올바르지 않음 — 눌러서 연결 설정 열기")로 원인을 설명합니다(6개 언어 추가).
- **PWA 상태 배지**: `statusLabel()`이 `conn.error === "unauthorized"`에서 "토큰 확인 필요"를 반환합니다. 부제는 기존 "토큰이 올바르지 않음 — 눌러서 연결 설정 열기"와 같은 문구입니다.
- **토큰 재발급 뒤 다른 탭/재페어링 자동 반영 (PWA)**: PC 서버 토큰이 새로 발급돼 다른 탭이나 새 페어링 링크(`?token=새 토큰`)가 `localStorage`의 `conn`을 갱신했다면, 탭이 다시 보일 때 `adoptStoredConnection()`이 token/host/port를 읽어 401 상태를 풀고 새 토큰으로 즉시 핑합니다. 연결 필드 UI도 함께 갱신됩니다.
- **화면 회전 중 커서 점프 방지 (PWA)**: 드래그 중 뷰포트 가로/세로 방향이 바뀌면(`resize`/`orientationchange`) 다음 `touchmove`는 이동을 보내지 않고 새 좌표로 앵커만 다시 잡습니다(`gesture.reanchor`). 같은 방향의 주소창 높이 변화는 무시합니다. 두 손가락 거리/배율 누적도 초기화합니다.
- **백그라운드·포커스 이탈 정리 (PWA)**: 탭이 숨겨지거나 `pagehide`될 때 `resetPointerGesture()`로 진행 중 제스처와 마우스 드래그를 버려, 터치취소가 오지 않은 경우의 다음 탭 오작동/허공 클릭을 막습니다. 데스크톱 폴백은 창 `blur`에서 `mouseDown`을 해제합니다.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트)

#### `AppUpdater` (Android) — HTML5 주석·CDATA·DOCTYPE·PI
- **HTML5 빈 주석 `<!-->`·`<!--->`**: `<!-->`는 여는 즉시(`>`에서) 닫힌 HTML5의 abrupt empty comment이고 `<!--->`도 즉시 닫힙니다. 이전 `indexOfCommentEnd`/폴백 스캐너는 `--` 다음 `>`만 찾아 이 주석들을 문서 끝까지(또는 다음 `-->`까지) 열린 주석으로 삼켜, 뒤의 진짜 canonical 링크나 `/releases/tag/` 링크를 놓쳤습니다. 이제 전체 버퍼 스캔(`extractPriorityTag`)과 청크 스캐너(`scanHtmlTagBytes`, 모드 1)가 같은 6상태 기계(시작·시작 대시·내용·대시 1개·끝 `--`·끝 `--!`)를 써서 청크 경계와 무관하게 같은 결과를 냅니다.
- **`--!>` 종료와 `<!--!>` 비종료**: HTML5 comment end bang 상태(`--!>`)도 주석을 닫고, `<!--!>`·`--!->`는 닫지 않는 규칙을 그대로 따릅니다.
- **CDATA 섹션**: `<![CDATA[ … ]]>`는 `]]>`까지 건너뜁니다. 이전에는 선언 스캐너가 따옴표를 추적해 CDATA 안의 `'`(예: `it's`) 하나로 끝을 찾지 못하고 뒤 canonical을 잃거나, `>`가 든 CDATA 내용 뒤의 가짜 링크를 요소로 읽었습니다.
- **DOCTYPE·PI·기타 선언**: `<!DOCTYPE`(ASCII 대소문자 무시, 다음이 공백/`>`일 때)만 따옴표 밖 `>`까지이고, 그 밖의 `<!…`와 `<?…`는 HTML5 bogus comment처럼 첫 `>`까지 건너뜁니다. PI 안의 따옴표나 선언 안의 따옴표 하나가 뒤의 canonical 링크를 삼키지 않습니다.
- 회귀: 19개 축약 HTML 케이스를 1~24바이트 컷마다 전체 스트림과 같은 결과로 고정(가짜 주석 안 링크·`<svg>` CDATA·DOCTYPE `>`·bogus 선언·`<head><!-- </head> -->`), `tagFromReleasePage` 경로와 `<!-->` 2만 개를 3바이트씩 읽는 선형 시간(<2초)을 확인했습니다.

#### `SharedPreferences` 타입 안전성 — `SafePrefs`
- `SharedPreferences.getInt/getString/getBoolean/getLong`은 저장된 값이 다른 타입이면 `ClassCastException`을 던집니다(손상된 prefs XML, 복원/편집된 파일, 타입이 바뀐 키). `SafePrefs`는 `getAll()` 스냅샷을 받아 `instanceof`로 확인하고 타입이 다르면 기본값을 돌려주는 순수 Java 클래스입니다.
- 적용: `UpdateCenter`의 모든 업데이터 상태 읽기(`state(c)` — `prefs(c).get*` 직접 호출 제거), `RemotePrefs`의 연결·프로필·칩·상태·감도 읽기(`snap(c)`), `Views.disclosure`의 접기 상태(`open.<key>`), `LiquidGlassDrawable.uiPrefs`는 `getAll()` 예외 시 null(기본 투명도). `ThemePreference`·`Languages`·`LauncherIcons`의 기존 `RuntimeException` 가드는 유지됨을 소스 테스트로 확인했습니다.
- 회귀: `SafePrefs`에서 문자열↔정수↔불리언↔롱 타입 불일치 모두 기본값 반환, null 스냅샷/키·null 값 안전을 JVM 테스트로 고정했습니다.

#### PC 서버 (`pc-server/`)
- **토큰 파일 재발급 경계 (`load_or_create_token`)**: `config.json`이 `[]`·`"token"`·`42`·`null`처럼 유효한 JSON이지만 객체가 아니면 `AttributeError`로 서버가 시작조차 못 했고, 숫자 토큰은 그대로 토큰으로 받아들였습니다. 이제 JSON 객체의 문자열 `token`(16자 이상, 앞뒤 공백 제거)만 재사용하고 나머지는 새 32자 hex 토큰을 발급합니다. 새 파일은 프로세스별 임시 이름(`config.json.<pid>.<rand>.tmp`, 0600)으로 쓰고 원자적으로 교체해 동시 첫 실행의 쓰기 경합을 막으며, 실패 시 `.tmp`를 지웁니다. 쓰기 불가 폴더는 `main()`이 경로와 함께 오류(exit 1)로 안내합니다.
- **IPv6 페어링 URL**: `/setup` 페이지의 PAIRING URL·HOST/PORT와 콘솔 배너가 IPv6 LAN 주소를 `[fe80::1]`처럼 대괄호로 표시합니다(`format_host_for_url`). 이전에는 `http://fe80::1:8765/?token=…`로 잘못된 URL이었습니다.
- **IPv6/CORS 재점검**: `Host: [::1]:port` + `Origin: http://[::1]:port` 200, 다른 IPv6 포트/`https` Origin/cross-site 403, CORS 헤더 부재를 실제 HTTP로 다시 고정했습니다. `/api/*` Origin/Host/Sec-Fetch-Site/token/`AuthThrottle` 경계는 변경 없습니다.
- `VERSION = "0.1.2"`.

#### PWA (`pc-server/web/`)
- `APP_VERSION = "0.1.2"`, `sw.js` 캐시 `padremote-v0.1.2`(네트워크 우선 유지, 이전 캐시 삭제). `MIN_SERVER_COMPAT 0.0.6` 유지.

### 3) 버전·문서
- `RemoteProtocol.VERSION 0.1.2`, `AppUpdater.USER_AGENT PadRemote/0.1.2`, manifest `versionCode 12`/`versionName 0.1.2`, `padremote_core.py VERSION 0.1.2`, `sw.js` 캐시 `padremote-v0.1.2`, `APP_VERSION 0.1.2`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.2.md` 갱신.

## 변경점 (v0.1.1) — 스크롤 정수 노치 캐리 · 드래그 잠금 끊김 안전 · 서버·PWA·업데이터 심층 감사 (11번째 릴리스)

**느린 스크롤이 PC의 반올림에 사라지던 문제를 정수 노치 캐리로 고치고(Android·PWA), 드래그 잠금 해제가 끊김 중 실패해도 재연결 순간 PC 왼쪽 버튼을 자동으로 놓으며, 원격 열기 URL의 4중 이상 인코딩 우회·요청 밀수·Win32 수정 키 미해제·업데이터 `.part`/심볼릭 링크 경계를 재현·수정한 심층 감사 릴리스입니다. `versionCode 11`·`versionName 0.1.1`.**

### 1) 실용 개선 — 스크롤 정수 노치 캐리
- PC 서버의 `WindowsBackend.scroll`은 휠 델타를 `int(round(dy))`로 바꾸므로 0.5 미만의 델타(낮은 스크롤 감도에서 천천히 미는 0.3 노치 등)가 0으로 반올림되어 사라졌습니다.
- Android `TrackpadMath.carryWheel(remainder, delta)` → `{whole, remainder}`를 추가하고 `MainActivity.flushScroll()`가 정수 노치만 보내며 나머지를 `wheelRemX/Y`에 이월합니다(합 불변: 12×0.1 → 1노치·나머지 0.2).
- PWA `flushScroll()`도 `takeWheel()`로 정수 노치만 보내고 나머지를 `pendScroll`에 남깁니다(10×0.45 → 노치 1+4, 합 5; 이전에는 `round2(0.45)`가 PC에서 0으로 반올림).

### 2) 끊김 안전 — 드래그 잠금 해제 재시도
- PWA `releaseDragLock(send)`는 `connStatus() === "on"`일 때만 버튼 업을 보내, 타임아웃으로 연결이 "끊김"으로 바뀐 뒤 탭을 숨기거나 탭을 옮기면 PC 왼쪽 버튼을 누른 채 남았습니다. 이제 PC가 설정돼 있으면 항상 버튼 업을 보내고, 그 요청이 실패하면 `buttonUpPending`을 세워 다음 성공 요청(재연결 핑 포함) 때 자동으로 다시 보냅니다.
- Android도 `dragReleasePending`을 두어 `releaseButtonAsync()`의 버튼 업이 실패하면 `applyConnectionState`의 재연결 성공 시 자동으로 다시 놓습니다.

### 3) 심층 감사 · 수정 (재현 + 회귀 테스트)
- **원격 열기 URL 4중 인코딩 우회 (PC 서버 + PWA)**: `_decodes_to_control`의 4회 캡이 소진 시 `False`를 돌려줘 `%252525250a`(4중 인코딩 개행) 이상이 통과했습니다. `MAX_DECODE_ROUNDS = 8`까지 풀고, 상한에서도 계속 변하면 `True`(불안전, fail-closed)를 돌려줍니다. PWA `hasEncodedUnsafe`도 8회 fail-closed. 1~12중 인코딩 `%0a`·`%5c`·`\u200b` 등 거부, 7중 이하 정상 공백(`%20`)은 허용.
- **PC 서버 요청 밀수/경계**: ① 비-`/api` POST 404는 본문을 읽지 않으므로 `close_connection = True`(Connection: close)로 닫아 본문이 다음 요청으로 해석되지 않게 했습니다. ② 본문이 있는 OPTIONS(405)·GET/HEAD(정상 응답)도 연결을 닫습니다(`_request_has_body`). ③ `Host` 포트는 ASCII 숫자만 허용해 `localhost:８７６５`·`[::1]:８７６５`가 403 `forbidden_host`가 됩니다. ④ 20만 중첩 JSON은 400 `invalid_json` 후에도 서버가 정상 응답함을 HTTP로 고정했습니다.
- **Win32 수정 키 해제 예외 안전**: `_combo`의 해제 루프·`_hold`·`_tap`·`release_modifiers`가 `BackendError`만 잡아, Shift 키업에서 `OSError`가 나면 finally가 중단되어 Ctrl이 눌린 채 남았습니다(재현: 콤보 `ctrl+shift+t`에서 Ctrl 키업 0회). 이제 모든 `Exception`을 잡아 실패한 키는 한 번 더 시도하고 나머지 키를 전부 놓습니다.
- **AppUpdater `.part` 정리 범위**: `storeVerifiedApk`의 사후 정리가 `endsWith(".part")`라 다른 앱·무관한 `notes.part`까지 지웠습니다. `PadRemote-` 접두의 `.apk`·`.apk.part`·`.apk.idsig`만 지우고 하위 폴더·무관 파일을 보존합니다.
- **AppUpdater 심볼릭 링크**: `apkFileIntact`는 `Files.isSymbolicLink`면 false(링크는 대기 APK가 아님). `cleanupStaleApks`는 `PadRemote-` 이름의 링크(끊긴 링크·디렉터리 링크 포함)를 링크 자체만 해제하고 대상은 건드리지 않습니다. `storeVerifiedApk`는 `.part`/대상 자리에 심링크가 있으면 쓰기 전에 링크를 제거해 링크 대상을 덮어쓰지 않습니다.
- **열린 다이얼로그 테마 재색칠 재확인**: `onConfigurationChanged`가 `render()` 뒤 `restyleActiveDialog()`를 호출하고, 세 다이얼로그 빌더의 모든 색 적용이 `trackDialogText/Field/Background`·`dialogButton` 훅을 거쳐 야간/주간 전환 즉시 재색칠됨을 소스 테스트로 고정했습니다.
- **PC 서버 재확인**: `/api/*` Origin/Host/Sec-Fetch-Site·`AuthThrottle` 경계는 그대로이며, HEAD 무본문·고수위 시계·`parse_port_arg`·cp1252 콘솔 회귀 테스트가 계속 통과합니다.
- `RemoteProtocol.VERSION 0.1.1`, `AppUpdater.USER_AGENT PadRemote/0.1.1`, manifest `versionCode 11`/`versionName 0.1.1`, `padremote_core.py VERSION 0.1.1`, `sw.js` 캐시 `padremote-v0.1.1`, `APP_VERSION 0.1.1`.
- 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.1.1.md` 갱신.

## 변경점 (v0.1.0) — 앱 정보 카드·내보내기 결과 수치 · 최종 회귀 감사 (10번째 릴리스)

**연결 · 설정 맨 아래 `앱 정보` 카드(버전·권한 4개 칩·PC 서버 최소 호환·저장 PC 배지)와 백업 내보내기 결과의 PC/칩 수 표시를 추가하고, 0.0.x 시리즈를 마감하는 최종 회귀 감사(HTML 주석·DOCTYPE·PI 건너뛰기, 인용 속성 `>`, 선형 스캔, 예산 중단 조각 태그 차단, `\u` ASCII hex)를 마쳤습니다. 사용자 버전 규칙에 따른 10번째 릴리스로 `versionCode 10`·`versionName 0.1.0`입니다.**

### 1) 새 기능
- **앱 정보 카드 (Android)**: 연결 · 설정 맨 아래에 `앱 정보` 카드(`buildAppInfoCard`)를 추가했습니다. 앱 버전(`v0.1.0`), 요청 권한 4개(`AppFacts.PERMISSIONS` — `INTERNET`·`ACCESS_NETWORK_STATE`·`VIBRATE`·`REQUEST_INSTALL_PACKAGES`)를 `Views.chipFlow`(줄바꿈 `FlowLayout`) 칩으로, PC 서버 최소 호환(`v0.0.6 이상`, `RemoteProtocol.MIN_SERVER_COMPAT`)을 상태 행으로, 저장된 PC 수를 헤더 배지(`저장 PC N/12대`, `PcProfiles.MAX_PROFILES`)로 보여 줍니다. 순수 Java `AppFacts`가 매니페스트의 4개 권한과 일치함을 JVM 테스트로 고정했습니다.
- **백업 내보내기 결과 PC/칩 수 (Android + PWA)**: Android는 `RemoteBackup.countExport(Backup)`으로 `exportJson`이 실제로 쓴 프로필·URL 칩·단축키 칩 수를 세어(잘못된 항목·상한 초과는 제외) 토스트(`백업을 저장했어요: 파일 — PC N개 · 칩 M개`)와 결과 안내(`PC 프로필 N개 · 칩 M개를 저장했어요.`)에 함께 표시하고, 파일 선택 중 재생성돼도 수치가 유지되도록 `pendingBackupProfiles`/`pendingBackupChips`를 상태에 저장합니다. PWA 내보내기 토스트도 `PC N개 · 칩 M개`를 보여 줍니다.

### 2) 최종 회귀 감사 · 수정 (재현 + 회귀 테스트 추가)
- **`AppUpdater.readHtmlTag` HTML 주석·DOCTYPE·처리 명령어 건너뛰기**: `<!-- <link rel="canonical" href="…/v9.9.9"> -->` 뒤의 진짜 canonical이 밀리던 문제를 재현·수정했습니다. canonical/og:url/twitter:url 우선 스캔(`extractPriorityTag`)과 첫 링크 폴백(`scanHtmlTagBytes`), 본문 경로(`tagFromReleasePage`) 모두 주석(`<!-- … -->`)·선언(`<!DOCTYPE …>`)·처리 명령어(`<?…?>`)를 요소로 보지 않으며, 닫히지 않은 주석은 EOF까지 주석으로 처리합니다. 폴백 스캐너는 모드(0 일반 / 1 주석 / 2 선언)를 청크 사이에 유지해 `<!--`·`-->`가 읽기 경계에 걸쳐도 같은 결과입니다.
- **인용 속성 안 `>` 조기 종료 방어**: `<link rel="canonical" title="a>b" href="…/v0.1.0">`·`<meta data-x="1>2" property="og:url" …>`처럼 따옴표 안의 `>`가 요소를 잘라 앞 링크로 폴백하던 문제가 없음을 회귀 테스트로 재확인했습니다(`findTagEnd`는 `"`/`'` 밖의 `>`만 끝으로 봅니다).
- **적대적 비선형 스캔 선형화**: ① 속성 파서를 백트래킹 정규식(`HTML_ATTR`)에서 선형 바이트 스캐너(`elementAttr`)로 교체해, `=` 없는 400k자 속성 본문에서 2차 시간이 나던 문제를 고쳤습니다. ② `</head`가 있는데 `>`가 오지 않는 페이지를 청크마다 처음부터 다시 훑던 문제를 닫힘 태그 `>` 검색 위치 유지(`st[2]`/`st[3]`)로 선형화했습니다. 400k 속성·끝나지 않은 `</head`(1바이트 읽기)·2만 개 주석·2만 개 `<link>` 모두 2초 안에 끝남을 JVM 테스트로 고정했습니다.
- **예산 중단 조각 태그 방어 (PadGuard v0.1.0 · NextStop v0.0.9 발견 사항 재현·검증)**: 2 MB 스캔 예산이 `/releases/tag/v0.1.0` 한가운데서 끝나면 조각(`v0.1`, `v0.1.3` 등)을 반환하던 유형의 문제를 차단했습니다. 예산까지만 버퍼링해 "스트림 끝이 아님"으로 스캔하므로 구분자 없이 예산에 닿은 태그 런은 조각으로 인정되지 않고 `IOException("response too large")`로 끝납니다. 예산 1..60 이 경계마다 조각 0, 구분자까지 예산 안에 든 태그는 정상 반환, 본문이 예산을 넘어도 예산 안의 완전한 canonical 태그는 그 태그를 씁니다.
- **`\u` 이스케이프 4자리 ASCII hex**: `Character.digit`이 전각 숫자(`\u１２３４`)·아랍-인도 숫자(`\u١٢٣٤`)도 hex로 받던 것을 ASCII 4자리(`hexDigit`)만 허용하도록 `AppUpdater`·`RemoteBackup` 양쪽을 수정했습니다(부호 `\u+123` 거부 유지).
- **`parseSha256File` 엄격 형식·`cleanupStaleApks` `PadRemote-` 접두 보호 재확인**: sha256sum/BSD/`sha256:` 줄 형식만 허용(탭 구분·앞 공백 트림·비분리 공백 거부·BSD 뒤 잔여 텍스트 거부·65-hex 거부)하고, 정리 대상은 `PadRemote-` 접두의 `.apk`/`.apk.part`/`.apk.idsig`뿐임을 더 많은 파일명(`.apk.sha256`, `.APK`, 소문자, `OtherPadRemote-…`, `.apk.part.idsig`)으로 고정했습니다.
- **`RemoteBackup` & PWA `app.js`**: `schema: "PadRemote.backup.v1"` + `exportedAt`, 최상위 멤버 전용, 깊이 64 초과 거부, 짝 없는 서로게이트 UTF-8 왕복을 v0.1.0 회귀 테스트로 다시 고정했습니다. `ExportCounts`/`countExport`가 내보내기 결과와 일치함도 확인했습니다.
- **Python PC 서버 (`pc-server/`)**: `WindowsBackend._volume_lock`(호출 단위 직렬화, 락 순서 `_volume_lock` → `_input_lock`, 부분 실패 시 실제 보낸 탭만 반영)과 `_input_lock` 혼합 부하 무교착, `GET /api/ping`(`serverVersion` 0.1.0·쿼리 허용·`?token=` 401·`POST`/`OPTIONS` 405+CORS 없음), 모든 `HEAD` 라우트 무본문(200/401/403/404/405/429), `AuthThrottle` 고수위 시계·동시 잘못된 토큰, `parse_port_arg` ASCII 숫자 한정, cp1252/ASCII 콘솔을 0.1.0 회귀 테스트로 다시 고정했습니다. `/api/*` Origin/Host/Sec-Fetch-Site/토큰 경계 변화 없음. `VERSION = "0.1.0"`.
- **`ConnectionDiagnostics` 토큰 원천 차단 재확인**: Android는 12개 값 파라미터 static `build()`·소스에 인증 헤더/토큰 없음·`MainActivity` 호출부 토큰 미전달, PWA는 `buildConnectionDiagnostics(d)` 본문에 `conn.`/`token` 없음·클릭 핸들러 값만 전달을 정적+동적(6개 언어)으로 다시 확인했습니다.
- **PWA**: `sw.js` 캐시 `padremote-v0.1.0`, `APP_VERSION = "0.1.0"`, `MIN_SERVER_COMPAT` 0.0.6 유지. quickjs로 내보내기 토스트 수치·schema 왕복·깊이 64/65·최상위 멤버·서로게이트 왕복·진단 복사(토큰 제외)를 검증했고, 360px 규칙과 다크/라이트 WCAG 대비(텍스트 4.5:1 / 비텍스트 3:1)를 재확인했습니다.
- **문서**: 6개 언어 README(한국어 기본 + 6개 언어 전환 링크, H2 8개 구조 동일)·`pc-server/README.md`·`docs/releases/v0.1.0.md`를 0.1.0과 테스트 수치(3,528 / 163)로 갱신했습니다.
- `RemoteProtocol.VERSION 0.1.0`, `AppUpdater.USER_AGENT PadRemote/0.1.0`, manifest `versionCode 10`/`versionName 0.1.0`, `padremote_core.py VERSION 0.1.0`.
- **JVM 3,528체크**(+252) · **Python 163테스트**(+13).

## 변경점 (v0.0.9) — PWA 연결 진단 복사 · 백업 schema/exportedAt · 마감 회귀 감사

**PWA에도 Android와 대칭인 `연결 진단 복사` 버튼을 추가하고(토큰은 생성기 입력에조차 없음), Android·PWA 백업 JSON에 `schema`/`exportedAt` 메타 필드를 보강하고(기존 v1 백업 100% 호환), 백업 최상위 멤버·깊이 64 제한·짝 없는 서로게이트 UTF-8, `AppUpdater` 이스케이프·정리 범위, Win32 볼륨 동시성 등 경계를 다시 감사·수정한 마감 릴리스.**

### 1) 새 기능
- **PWA `연결 진단 복사` (v0.0.9)**: PC 서버가 서빙하는 PWA(`pc-server/web/`)의 연결 · 설정 → PC 연결 카드에 `연결 진단 복사` 버튼(`#connDiagCopy`)을 추가했습니다. 누르면 Android와 같은 8줄 평문 블록을 복사합니다 — `PadRemote 연결 진단`, `앱 버전: v0.0.9 (PWA)`, `PC: <라벨> (호스트:포트)`(라벨이 없으면 `PC: 호스트:포트`), `상태: 연결됨` / `연결 실패 (tag)` / `확인 안 됨`, `PC 서버: v<버전> · 호환 가능 (최소 v0.0.6)` / `구버전 (최소 v0.0.6 필요)` / `호환 여부 확인 안 됨`(버전을 모르면 `PC 서버: 버전 확인 안 됨 (최소 v0.0.6 필요)`), `RTT: 상태 Nms` / `RTT: 확인 안 됨`, `마지막 성공: N분 전` / `없음`, `마지막 시도: N분 전 · 실패 (tag)` / `마지막 실패: 없음`. 미설정 상태면 제목·앱·PC·`설정: PC 주소나 토큰이 비어 있어요` 4줄에서 끝납니다. `buildConnectionDiagnostics(d)`는 일반 값만 받고 `conn`/토큰을 참조하지 않으며(호출부도 `configured: configured()`만 전달), 라벨·오류 태그는 `diagOneLine()`이 제어문자·개행을 공백으로 바꾸고 길이를 잘라 줄 위조를 막습니다. 새 색상 없이 기존 `.btn full` 팔레트를 재사용합니다.
- **백업 JSON `schema`/`exportedAt` 메타 (v0.0.9)**: Android `RemoteBackup.exportJson`과 PWA `buildBackupJson`이 `"schema": "PadRemote.backup.v1"`와 `exportedAt`(ms)을 함께 쓰도록 보강했습니다. `RemoteBackup`은 `exportedAtMs`를 파싱해 노출하고(음수·비수치 무시), 테스트용 `exportJson(Backup, long)` 오버로드를 추가했습니다. `schema`가 없는 기존 v1 백업은 100% 그대로 가져오고, 최상위 `schema`가 다른 값/비문자열이면 거부합니다.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트 추가)
- **백업 최상위 멤버만 읽기**: `RemoteBackup.parse`는 루트 객체의 최상위 멤버(`app`/`schema`/`version`/`exportedAt`/`includeTokens`/`profiles`/`urlChips`/`keyChips`/`settings`)만 읽습니다. PWA `applyBackupObject`도 `backupOwn()`(`Object.prototype.hasOwnProperty.call`)으로 최상위 멤버만 읽습니다. 중첩 문서 `{"meta":{"app":"OtherApp","profiles":[…]}}`는 루트 `app`이 없어 Android·PWA 모두 거부(null/오류 토스트)되고, 최상위 `meta` 안의 `profiles`/`urlChips`/`keyChips`/`settings`는 가져오지 않음을 JVM·quickjs 테스트로 고정했습니다.
- **깊이 64 초과 거부**: Android `RemoteBackup`은 `MAX_DEPTH = 16`(백업 문서는 3단계)으로 17단계 이상을 `null`로 거부하며 64·65·100,000중첩 모두 `StackOverflowError` 없이 거부됨을 다시 고정했습니다. PWA는 `JSON.parse` 전에 문자열/이스케이프를 건너뛰는 원문 스캐너 `backupNestingExceeds(text, 64)`를 추가해 루트+63배열(64단계)까지 허용하고 65단계 이상·10만 중첩은 파서에 도달하지 않고 거부합니다. 문자열 안의 대괄호는 중첩으로 세지 않습니다.
- **짝 없는 서로게이트 UTF-8**: Android `quote()`는 짝 없는 서로게이트를 `\uXXXX`로 내보내고, 엄격 UTF-8 인코더(`CodingErrorAction.REPORT`)로 내보낸 문서가 오류 없이 인코딩됨을 새로 검증했습니다. PWA는 `JSON.stringify`가 짝 없는 서로게이트를 `\ud800`/`\udc00` 이스케이프로 내보내 원문이 유효 UTF-8이고, 가져오기→내보내기→재가져오기 왕복이 보존됨을 quickjs로 고정했습니다.
- **`AppUpdater`**: `JsonParser`의 `\u` 이스케이프가 `Integer.parseInt(..., 16)`의 부호 허용 때문에 `\u+123`을 U+0123으로 받던 문제를 재현·수정했습니다(정확히 4자리 hex만 허용, 비hex 거부). `cleanupStaleApks`의 `.part`/`.idsig` 패턴이 `PadRemote-` 접두가 아닌 모든 `.part`/`.apk.idsig`까지 지우던 문제를 고쳐 PadRemote 파일만 정리하고 다른 앱 파일·무관 파일은 보존함을 회귀 테스트로 고정했습니다. `readHtmlTag` canonical→og:url→twitter:url 우선/선형 스캔/청크 경계, `parseSha256File` 엄격 형식, `prerelease`/`draft` 거부, JSON 중첩 64 제한은 기존 테스트로 재확인했습니다.
- **Python PC 서버 (`pc-server/`)**:
  - **`WindowsBackend.volume` 동시성**: 두 스레드가 반대 목표(90·10)를 동시에 요청하면 탭이 교차해 `_volume`이 실제 PC 볼륨과 어긋나던 문제를 재현·수정했습니다. 호출 단위 `_volume_lock`(락 순서 `_volume_lock` → `_input_lock`)으로 볼륨 변경을 직렬화하고, 각 탭은 기존대로 `_input_lock`을 탭 단위로만 잡습니다. `SendInput` 중간 실패 시에는 실제로 보낸 탭만 `_volume`에 반영합니다.
  - **재확인(기존 경계 유지)**: `GET /api/ping`(쿼리 허용·`?token=` 401·`POST` 405·`OPTIONS` 405+CORS 없음·`serverVersion` 0.0.9), 모든 `HEAD` 라우트 무본문(200/401/403/404/405/429), `AuthThrottle` 고수위 논리 시계와 장기 만료, `parse_port_arg` 엄격 숫자, cp1252/ASCII 콘솔을 0.0.9 회귀 테스트로 다시 고정했습니다. `/api/*` 경로·Origin/Host/Sec-Fetch-Site/토큰/`AuthThrottle` 경계 변화 없음.
- **`ConnectionDiagnostics` 토큰 미포함 재확인**: 리플렉션으로 `build()`가 12개 값 파라미터만 가진 단일 static 메서드(토큰 파라미터 없음)임을, `ProfileStatus.Entry`에 token 필드가 없음을, 소스 시그니처에 `token`이 없고 파일에 `X-PadRemote-Token`/`Authorization`/`conn.token`이 없음을 검사했습니다. 6개 언어로 구성 상태 출력을 만들어 비밀 토큰 문자열·`token`·`authorization`·`x-padremote`·`токен`·`โทเคน`·`令牌`·`トークン`이 없음을 고정했고, PWA 빌더 본문도 `conn.`/토큰/인증 헤더를 참조하지 않음(정적+동적)을 확인했습니다.
- **PWA**: `sw.js` 캐시 `padremote-v0.0.9`(네트워크 우선 유지), `MIN_SERVER_COMPAT` 0.0.6 유지. quickjs로 Android↔PWA 왕복(레거시 v1 백업, schema 포함 백업, 깊이 64/65/10만, 서로게이트, PWA 진단 복사 성공/실패/미설정/줄 주입)을 검증하고 360px 규칙(`.btn`, `.compat-note`, `.backup-result`, `.toast`, `flex-wrap`, `overflow-wrap: anywhere`)이 유지됨을 확인했습니다.
- **WCAG 대비**: 새 PWA 버튼은 기존 `.btn full` 팔레트만 사용하고, Android·PWA의 텍스트 4.5:1 / 비텍스트 3:1 대비를 라이트/다크 JVM·Python 테스트로 재확인했습니다.
- **README 6개 언어**: v0.0.9 버전·파일명·새 기능·감사 항목·테스트 수치(3,276 / 150) 갱신, 한국어 기본 + 6개 언어 전환 링크 유지.
- `RemoteProtocol.VERSION 0.0.9`, `AppUpdater.USER_AGENT PadRemote/0.0.9`, manifest `versionCode 9`/`versionName 0.0.9`, `padremote_core.py VERSION 0.0.9`.
- **JVM 3,276체크**(+115) · **Python 150테스트**(+13).

## 변경점 (v0.0.8) — 연결 진단 복사·저장된 PC 요약 · 마감 회귀 감사

**PC 연결 카드에서 연결 진단을 한 번에 복사하고(토큰은 생성기 파라미터에 없어 절대 미포함) 저장된 PC 요약 줄을 보여 주며, Android·PC 서버·Win32·PWA의 경계를 다시 감사·수정한 마감 릴리스.**

### 1) 새 기능
- **연결 진단 복사 (`연결 진단 복사`)**: PC 연결 카드의 `PC 서버 실행 명령 복사` 옆 버튼이 앱 버전, PC 라벨·주소:포트, 연결 상태(연결됨 / 연결 실패 (tag) / 확인 안 됨), PC 서버 버전과 호환 여부(호환 가능 / 구버전 / 확인 안 됨 · 최소 v0.0.6), 상태 배지 RTT·`GET /api/ping` 핑 RTT(ms), 마지막 성공·마지막 실패 시각을 평문 블록으로 클립보드에 복사해요. 순수 Java `ConnectionDiagnostics.build(...)`는 **토큰을 인자로조차 받지 않아** 복사문에 토큰이 들어갈 수 없고, 라벨·오류 태그의 개행·제어문자는 `oneLine`으로 지워 줄을 위조하지 못해요. 6개 언어 키 24개 + 요약 키 3개.
- **저장된 PC 한 줄 요약**: 저장된 PC 칩 위에 `저장됨 N개 · 최근 연결: 집 PC (방금 전)` 또는 `저장됨 N개 · 최근 연결 없음`을 표시해요(`ProfileStatus.summary`). 저장 프로필 중 마지막 성공 시각이 가장 최근인 PC를 고르며, 실패 기록만 있는 PC는 최근 연결로 치지 않아요. 상태 갱신 때 그 자리에서 다시 계산해요.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트 추가)
- **`AppUpdater.readHtmlTag` canonical 우선**: 200 HTML 릴리스 페이지에서 `<link rel="canonical">` → `<meta property="og:url">` → `<meta name="twitter:url">` → 본문 첫 `/releases/tag/<tag>` 링크 순으로 태그를 골라요. `<head>` 종료를 추적해 메타데이터가 있으면 즉시 반환하고, 없으면 스트리밍 스캔을 이어가요. 대소문자·홑따옴표·속성 순서·`rel="alternate canonical"`·상대 경로·HTML 엔티티(`&amp;`)를 처리하고, 1~16KB 임의 컷·1바이트 컷에서도 같은 결과를 JVM 테스트로 고정했습니다. `tagFromReleasePage`도 같은 우선순위를 씁니다.
- **`parseSha256File` 엄격 sha256sum 줄**: 줄 단위로 ① `<64 hex>`로 시작하고 선택적으로 파일명이 붙는 sha256sum/coreutils 줄(`*file` 바이너리 표식 포함), ② BSD `SHA256 (file) = <64 hex>`, ③ `sha256:<64 hex>`만 받아요. URL 경로·JSON 인용부호·`x_`·비ASCII 문자·`hash-file`·`file hash`·65/128자 hex처럼 다른 텍스트 속 64자리 hex는 거부하고, BOM·CRLF·앞의 깨진 줄은 허용해요.
- **손상·오래된 대기 APK 정리**: `AppUpdater.apkFileIntact(File)`가 전체를 읽지 않고 ZIP 시작 서명과 꼬리 22+65,535바이트의 EOCD 구조로 파일 손상·잘림·뒤에 붙은 쓰레기를 판별해요. `pendingState(name, valid, exists, intact, current)`가 손상된 대기 APK를 지우고 `cleanupStaleApks(dir, keepName, current)`가 구버전·이름이 이상한 `PadRemote-*.apk`, 남은 `.part`, 고아 `.idsig`를 지워요(유용한 대기 APK와 그 `.idsig`, 무관한 파일·하위 폴더는 유지). `UpdateCenter.pendingApk`가 세 경우(사용/지움/없음) 모두에서 호출합니다.
- **`RemoteBackup`**: 17·64·500·100,000중첩 JSON과 500중첩 객체를 `StackOverflowError` 없이 `null`로 거부함을 고정했어요. `quote()`는 짝 없는 서로게이트를 `\\uXXXX`로 내보내 UTF-8 인코딩·디코딩 왕복이 바이트까지 같고(이전에는 `?`로 바뀜), 유효한 서로게이트 쌍(이모지)은 그대로 둬요. `\u` 이스케이프는 정확히 4자리 hex만 받고 부호(`\u+123`)를 거부해요. 256 KiB 상한을 문자 수가 아닌 **UTF-8 바이트**(`utf8Length`)로도 검사해 한글 3바이트 문서가 상한을 넘고도 통과하던 구멍을 막았어요.
- **`MainActivity`**:
  - **테마 전환 시 열린 다이얼로그 팔레트 갱신**: 다이얼로그를 만들 때 배경·제목·본문·필드 라벨·입력칸(글자·힌트·채움·1dp 테두리)·버튼의 색 적용을 `dialogPaletteHooks`에 기록하고, `onConfigurationChanged`의 `render()` 뒤 `restyleActiveDialog()`가 그 훅을 다시 실행해요. 시스템 다크/라이트가 바뀌어도 열려 있는 확인/편집/이름 다이얼로그가 새 팔레트로 즉시 바뀝니다(`Views.applyButtonPalette` 추가, 두 색상 모두 기존 팔레트라 대비 유지).
  - **회전·재생성 시 편집·복원 상태 유지**: 아직 저장하지 않은 연결 필드 `hostText`/`portText`/`tokenText`와 WOL 안내를 `onSaveInstanceState`에 추가 저장하고 `onCreate`에서 복원해, 테마 전환·프로세스 재생성 뒤에도 입력 중인 값이 사라지지 않아요(기존 백업 JSON/복원 결과/호환 안내 상태는 그대로 유지).
  - **`onDestroy` 누수 차단**: 진행 중인 업데이트 다운로드/확인의 정적 완료 콜백이 파괴된 활동을 붙들지 않도록 `SingleFlight.forget()` + `UpdateCenter.abandonDownload()/abandonCheck()`를 `onDestroy`에서 호출하고, 다운로드 전달이 죽은 `cb`로 폴백하지 않게 했어요. 재생성된 화면은 기존처럼 `onCreate`에서 `adoptDownload`/`adoptCheck`로 이어받습니다.
- **PC 서버 (`pc-server/`)**:
  - **HEAD 무본문 경계 확장**: 401(토큰 오류)·403(Host 가드)·404(정적/알 수 없는 `/api`)·429(스로틀)·`/setup`·`/api/status`의 HEAD가 모두 GET과 같은 헤더(`Content-Length` 포함)를 보내고 본문은 비어 있음을 실제 HTTP로 고정했습니다. 429 HEAD는 `Retry-After`도 유지해요.
  - **`GET /api/ping` 경계**: 쿼리 문자열이 붙어도 200, 토큰은 `X-PadRemote-Token` 헤더로만 받고 `?token=`은 401, `POST`는 405, `OPTIONS`는 405 + CORS 헤더 없음, `serverVersion`/`version` = `0.0.8`을 확인했습니다.
  - **`AuthThrottle` 고수위 시계**: 반복 역행(2시간→1시간→1e6초→99999초) 후에도 논리 시계 `_now()`가 단조 비감소, 잠금 30초→(만료 후 재실패 4번)→60초 배증, 역행 중에도 `begin`/`cancel`/`finish` 슬롯 회계가 정확함을 테스트로 고정했습니다.
  - **cp1252/ASCII 콘솔**: `encoding` 속성이 없는 엄격 ASCII 스트림에서도 `console_write/print/error_write/error_print`가 대체 문자로 안전하게 출력합니다.
  - **`WindowsBackend._input_lock` 동시 부하**: 12스레드 × 30회 혼합(이동·우클릭·버튼·콤보·`release_modifiers`·CRLF/탭/이모지 타이핑·볼륨 2종·줌·스크롤·미디어) 무교착·무예외 스트레스 테스트와 볼륨 상태 일관성을 추가했습니다.
  - `VERSION 0.0.8`. `/api/*` 경로·Origin/Host/토큰/`AuthThrottle` 경계 변화 없음.
- **PWA**: `sw.js` 캐시 `padremote-v0.0.8`(네트워크 우선 유지), `MIN_SERVER_COMPAT`는 0.0.6 유지, 360px 규칙 유지. quickjs로 유니코드 라벨·짝 없는 서로게이트 이스케이프 백업 가져오기/내보내기 왕복을 검증했습니다.
- **WCAG 대비**: 새 버튼·요약 캡션은 기존 팔레트(`op_text_muted`, `op_primary_container`/`op_on_primary_container`, `op_choice_stroke`)만 사용해 텍스트 4.5:1·테두리 3:1을 라이트/다크 JVM 테스트로 재확인했습니다.
- **README 6개 언어**: v0.0.8 버전·파일명·변경점·새 기능·감사 항목·테스트 수치(3,161 / 137) 갱신, 한국어 기본 + 6개 언어 전환 링크 유지.
- `RemoteProtocol.VERSION 0.0.8`, `USER_AGENT PadRemote/0.0.8`, manifest `versionCode 8`/`versionName 0.0.8`.
- **JVM 3,161체크**(+562) · **Python 137테스트**(+9).

## 변경점 (v0.0.7) — 프로필 편집·복제 · 서버 버전/RTT 상태 표시 · 마감 회귀 감사

**저장된 PC 프로필을 한 창에서 편집·복제하고, 프로필 상태 캡션에 PC 서버 버전과 `GET /api/ping` 왕복 지연(ms)을 보여 주며, Android·PC 서버·Win32·PWA의 경계를 다시 감사·수정한 릴리스.**

### 1) 새 기능
- **저장된 PC 프로필 편집 · 복제**: 활성 프로필의 `편집` 버튼이 불투명 다이얼로그(`DIALOG_PERCENT=0`)에서 이름·IP·포트를 한 번에 고칩니다(잘못된 주소·포트·다른 프로필과 겹치는 host:port는 거부). `복제` 버튼은 새 id·`"{이름} 복사"` 라벨로 사본을 열어 다른 PC 주소로 바꿔 저장할 수 있어요. 순수 Java `PcProfiles.copyLabel`/`duplicate`/`findConflict`/`findById` 헬퍼와 6개 언어 키 6개(`profile_edit_*`, `profile_duplicate_btn`, `profile_copy_suffix`)를 추가했습니다.
- **프로필 상태 캡션에 서버 버전 · ping RTT**: `ProfileStatus.Entry`에 `serverVersion`·`rttMs`를 추가하고(`encode` 7필드, 기존 5필드 기록도 계속 복호화), 연결·연결 테스트·자동 재연결 때 `GET /api/ping`의 왕복 시간을 따로 재어 `ProfileStatus.caption`이 "• 집 PC — 방금 전 연결됨 · v0.0.7 · 12ms"처럼 표시합니다. 실패·ping 없는 응답은 마지막 버전/RTT를 유지하고, 서버 버전이 바뀌면 30초 제한보다 먼저 저장합니다.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트 추가)
- **`AppUpdater.readHtmlTag`**: 1~48바이트 임의 컷 12종 페이지(마커·태그가 경계에 걸침, 본문 끝 태그, 겹치는 `/releases/ta` 접두, 실패 후보 뒤의 정상 태그, UTF-8 한글 패딩)에서 전체 본문 스캔과 같은 태그를 돌려줌을 고정. 청크 경계에서 열린 태그 런의 스캔 위치를 `resume[1]`에 보관해 다음 청크가 이어서 읽도록 최적화했습니다 — 이전에는 1바이트 읽기에서 긴 후보 런을 매번 처음부터 다시 스캔해 O(n²)였습니다(300k 후보 런 1바이트 읽기 선형 시간 테스트).
- **JSON 중첩 64 제한**: `AppUpdater.JsonParser`·`RemoteProtocol.Parser`에 `MAX_JSON_DEPTH = 64` 가드를 추가하고 `StackOverflowError`도 `null`/빈 맵으로 처리합니다. 100,000중첩 배열에서 `parseReleaseJson`이 `StackOverflowError`(catch 밖 Error)로 업데이터 스레드를 죽이던 문제를 재현·수정했습니다. 64단계는 통과, 65단계 이상은 거부.
- **`RemoteBackup` 최대 크기 자기 백업**: 최대 구성(프로필 12: 40자 라벨·253자 호스트·256자 토큰·MAC, 4096자 URL 칩 8, 단축키 칩 8, 감도 300/20)이 **43,463바이트**로 262,144바이트(256 KiB) 상한 안에 여유 있게 들어가고, 토큰 포함/제외 모두 파싱·병합 왕복 무결성(프로필 12·URL 8·키 8·설정)을 테스트로 고정했습니다. 상한 초과 파일은 그대로 거부합니다.
- **PC 서버 (`pc-server/`)**:
  - **`AuthThrottle` 시계 역행 · 장시간 만료**: 주입 시계가 뒤로 가도(NTP 보정 등) `_now()`가 고수위 기준 논리 시간으로 경과를 이어 계산해, 오래된 실패 타임스탬프가 "미래"로 남아 창 안에 머물거나 잠금이 그만큼 길어지던 문제를 수정했습니다. 10년 전진 시 실패·잠금이 정상 만료되고, 잠금 배증 단계와 표 상한은 유지됩니다.
  - **`GET /api/ping` HTTP 경계**: 실제 HTTP 스택에서 잘못된 `Origin`·`Host`(DNS 리바인딩)·`Sec-Fetch-Site: cross-site`가 403(그 전에 토큰 비교·스로틀 미소모), 토큰 누락/오류 401, `OPTIONS` 405 + CORS 헤더 없음, `POST` 405, `HEAD` 무본문 200, 잘못된 토큰 12연속 → 401×10 + 429×2 후 올바른 토큰도 429임을 회귀 테스트로 고정했습니다.
  - **잘못된 포트 · 유니코드/cp1252 콘솔**: `--port`·`PADREMOTE_PORT`가 `parse_port_arg`로 ASCII 숫자만 받도록 바꿔 `８０`(전각)·`8_765`·`+80`·공백 같은 값이 다른 포트로 바인딩되지 않고 종료 코드 2를 냅니다. 오류 메시지는 `console_error_write/print`로 stderr가 cp1252/ASCII여도 깨지지 않습니다.
  - **`WindowsBackend._input_lock` 데드락 점검**: RLock이 유일한 잠금이고 재진입(`key("release_modifiers")`)도 안전해 잠금 순환은 없습니다. 실제 위험은 과도한 점유였습니다 — `type_text`가 최대 200,000자 전체를 한 번에, `volume`이 50탭(~1초)을 잠금 안에서 처리해 다른 요청이 폰의 3.5초 타임아웃을 넘겨 막혔습니다. 이제 SendInput 배치/탭 단위로 잠금을 잡습니다(혼합 동시 부하 8스레드 20회 무교착 스트레스 테스트, 잠금 획득 횟수 단위 테스트).
- **PWA**: `sw.js` 캐시 `padremote-v0.0.7`, 0.0.7 서버를 `ok`로 판정(최소 호환 0.0.6 유지), quickjs 샌드박스로 Android↔PWA 백업 왕복·호환 안내 재검증, 360px 규칙 유지.
- **WCAG 대비**: 새 편집 다이얼로그는 기존 팔레트(불투명 다이얼로그 배경, `op_text`/`op_text_secondary`/`op_choice_stroke`)만 사용하며 캡션(`op_text_muted`)·필드 라벨·테두리 대비를 라이트/다크 JVM 테스트로 재확인했습니다.
- **README 6개 언어**: v0.0.7 버전·파일명·변경점·새 기능·감사 항목·테스트 수치(2,599 / 128) 갱신, 한국어 기본 + 6개 언어 전환 링크 유지.
- `VERSION 0.0.7`(서버·`RemoteProtocol`), `USER_AGENT PadRemote/0.0.7`, manifest `versionCode 7`/`versionName 0.0.7`. `/api/*` Origin/Host/토큰/`AuthThrottle` 경계는 그대로입니다.
- **JVM 2,599체크**(+225) · **Python 128테스트**(+16).

## 변경점 (v0.0.6) — PC 서버 호환 안내 · 복원 결과 요약 · 호환성/동시성 심층 감사

**PC 서버 `GET /api/ping`의 버전·기능 플래그로 구버전 서버를 안내하고, 백업 복원 결과(추가·갱신·건너뜀 수와 사유)를 카드로 보여 주며, Android·PC 서버·Win32·PWA를 다시 감사·수정한 릴리스.**

### 1) 새 기능
- **PC 서버 호환 안내 (`GET /api/ping`)**: PC 서버에 토큰 보호된 `GET /api/ping`을 추가해 `serverVersion`·`apiVersion`·`capabilities`·`pong`을 돌려줍니다(`/api/status`에도 `serverVersion`·`apiVersion`·`capabilities` 추가). Android 앱은 연결·연결 테스트 때 `/api/ping`을 한 번 확인하고, 상태 응답의 버전으로도 호환을 판정해 PC 서버가 v0.0.6 미만이면 PC 연결 카드에 경고 콜아웃(서버 버전 + 업데이트 안내)을 띄워요. PWA도 `/api/status`·`/api/ping` 응답으로 같은 안내를 연결 카드에 표시합니다. 0.0.5 서버는 `/api/ping`에 405로 답하므로 그것도 구버전으로 판정합니다.
- **백업 복원 결과 요약 카드**: `RemoteBackup.RestoreSummary`가 가져온 PC 프로필·URL 칩·단축키 칩을 **추가/갱신/건너뜀**으로 세고, 건너뜀 사유를 **잘못된 항목·중복·상한 초과**로 나눠 기록합니다(파싱 중 건너뛴 항목과 병합 중 건너뛴 항목 모두 포함, 사유 합 = 건너뜀 합 불변식). Android `applyBackup`은 복원 후 백업 버튼 아래 콜아웃 카드로 요약을 보여 주고(건너뜀이 있으면 경고 톤), PWA는 `#backupResult` 캡션과 토스트에 같은 요약을 표시합니다.

### 2) 심층 감사 · 수정 (재현 + 회귀 테스트 추가)
- **Android `MainActivity` 메모리 누수 · 스레드 안전성**:
  - 워커 결과는 `deliver(Runnable)`로만 main 핸들러에 전달해 `isFinishing()`/`isDestroyed()`인 활동에 콜백이 큐잉되지 않게 했고, 워커 제출은 `runInWorker(Runnable)`로 감싸 `onDestroy()` 이후 제출(`RejectedExecutionException`)을 무시합니다. 직접 호출하던 `main.post`/`worker.execute`는 각각 헬퍼 안 1곳뿐(테스트로 고정).
  - **SAF 파일 선택 중 상태 보존**: `pendingBackupJson`/`pendingBackupName`을 `onSaveInstanceState`에 저장하고 `onCreate`에서 복원해, 시스템 문서 화면이 열린 사이 활동이 재생성·프로세스 재시작돼도 내보내기가 이어집니다. 보존된 JSON이 없으면 `backup_lost_toast`로 알립니다. 파일 읽기·쓰기는 `runBackupIo` 데몬 스레드에서 수행해 `onDestroy()`의 `shutdownNow()`가 저장 도중 작업을 끊지 않습니다.
  - **다이얼로그 중복 방지·누수 방지**: `activeDialog`로 다이얼로그를 추적하는 `showTrackedDialog(Dialog)`가 이전 다이얼로그를 먼저 닫고(빠른 연속 탭·자동 업데이트 + 수동 확인), `onDestroy()`에서 `dismissActiveDialog()`로 닫습니다. `showGlassDialog`/`showNameDialog`는 `alive()`를 먼저 확인합니다.
  - 복원 결과 카드·호환 안내 상태(`backupNotice*`, `serverCompat*`)도 `onSaveInstanceState`에 보존합니다.
- **PC 서버 (`pc-server/`)**:
  - **`HEAD` 요청 무본문**: `_send`가 `self.command == "HEAD"`이면 항상 본문을 생략합니다(정적 파일, `/setup`, `/api/*`, 404/403/429 모두). 이전에는 HEAD `/api/status`·404가 본문을 보내 keep-alive 연결을 망가뜨렸습니다. 헤더(`Content-Length`·`Content-Type`)는 GET과 동일합니다.
  - **31자리+ `Content-Length` → 413**: `int()` 변환 전에 자릿수로 크기를 비교해 31자리·4,300자리 초과(파이썬 int 변환 한도)도 400이 아닌 413 `payload_too_large` + 연결 종료로 답합니다.
  - **charset 없는 UTF-8 · BOM**: `Content-Type: application/json`(charset 없음)이나 헤더 없이 보낸 UTF-8 본문, UTF-8 BOM이 앞에 붙은 JSON 본문을 정상 처리합니다. 비UTF-8 콘솔(cp1252/ASCII)에서 배너(em dash·화살표·한글) 출력이 `UnicodeEncodeError`로 서버를 죽이던 문제를 `console_write`(인코딩 불가 문자 대체)로 수정했습니다.
  - **Win32 `combo:`/`release_modifiers` 경합**: 스레드별 요청이 동시에 들어오면 콤보의 키 누름/뗌 사이에 `release_modifiers`가 끼어들어 수정 키가 먼저 풀리거나 다른 요청의 키를 뗄 수 있던 경합을 `WindowsBackend._input_lock`(RLock)으로 직렬화했습니다. 키·콤보·`release_modifiers`·텍스트 입력·클릭/버튼/스크롤·줌·볼륨·마우스 분수 누적이 모두 같은 잠금을 씁니다.
  - **`AuthThrottle` 동시성·만료**: `begin(client)`/`finish(client, failed)`/`cancel(client)`로 잠금 확인과 시도 슬롯 예약을 한 잠금 안에서 원자적으로 처리해, 동시에 들어온 잘못된 토큰 요청이 모두 게이트를 통과하던 경합을 막았습니다(동시 25개 중 10개만 토큰 비교에 도달, 회귀 테스트 고정). `_evict_locked`는 만료된 잠금과 **만료된 실패 기록**을 먼저 정리하고, 활성 잠금의 최근성은 실제 잠금 시작 시각으로 계산해(이전 `until - max_lockout_s`) 방금 잠긴 클라이언트가 오래된 실패 기록보다 먼저 축출되지 않습니다. 레벨 폭주 시 지수 계산도 상한 처리.
- **`AppUpdater`**:
  - **512KB 초과 200 HTML 릴리스 페이지 태그 폴백**: `readHtmlTag(InputStream, cap)`가 응답을 16KB 청크로 읽으며 첫 완성 태그에서 멈춥니다. 청크 경계에 걸친 `/releases/tag/v0.0.6`도 잘린 태그로 반환하지 않으며, 512KB를 넘는 페이지(캡 2MB)에서도 canonical 링크의 태그를 찾습니다.
  - **`prerelease:true`·`draft:true` 거부**: API 응답이 사전 릴리스·초안이면 `error("prerelease release")`/`error("draft release")`로 거부하고 웹 태그 폴백으로 넘어갑니다.
  - **`parseSha256File` 64자 엄격 검증**: 정확히 64자 hex 런이 독립 토큰일 때만 채택합니다. 65자 이상(SHA-512 등), 64자 hex가 더 긴 영숫자 토큰 안에 있는 경우, `sha512:` API digest는 거부해 64자로 잘라 쓰던 문제를 막았습니다. `expectedSha`·`reconcileSha`가 이 파서를 사용합니다.
- **PWA**: `sw.js` 캐시 `padremote-v0.0.6`, 백업 JSON 왕복(Android `RemoteBackup` 내보내기 ↔ PWA 가져오기/내보내기)을 quickjs 샌드박스로 실제 `app.js`를 실행해 검증(필드 형태·토큰 기본 제외·`release_modifiers` 칩·중복/상한 사유), 360px 이하에서 새 안내 카드·슬라이더 헤더·칩 추가 줄·토스트가 넘치지 않게 `flex-wrap`/여백 보강.
- **WCAG 대비**: 다크 슬라이더 트랙 `#55657A`가 `op_surface_high`/`#1C1C1C`에서 2.86:1로 비텍스트 3:1 미달 → Android·PWA 다크 모두 `#61728A`(3.48:1, `#0E1014` 3.88:1). 라이트/다크 텍스트 4.5:1 쌍·호환 안내 색 쌍을 Python·JVM 테스트로 재검증.
- **README 6개 언어**: v0.0.6 버전·파일명·변경점·호환 안내·`/api/ping` 표·감사 항목·테스트 수치(2,374 / 112) 갱신, 한국어 기본 + 6개 언어 전환 링크 유지.
- `VERSION 0.0.6`(서버·`RemoteProtocol`), `USER_AGENT PadRemote/0.0.6`, manifest `versionCode 6`/`versionName 0.0.6`. `/api/*` Origin/Host/토큰 경계는 그대로이며 `/api/ping`도 동일한 가드·스로틀·토큰 검사를 통과해야 합니다.
- **JVM 2,374체크**(+313) · **Python 112테스트**(+19, quickjs PWA 왕복·대비 검사 포함).

## 변경점 (v0.0.5) — JSON 백업·복원 · 보안 재감사 · WCAG 대비 · 360dp 다듬기

**PC 프로필·빠른 URL 칩·단축키 칩·트랙패드 설정을 JSON 파일로 백업/복원(토큰은 선택 포함, 기본 제외)하고, PC 서버·Android·PWA의 보안·버그를 다시 감사·수정한 릴리스.**

### 1) 새 기능
- **JSON 백업 · 복원** — 연결 · 설정 → PC 연결 카드에 `백업 내보내기` / `백업 불러오기` + `백업에 토큰 포함` 스위치(기본 꺼짐). 파일 하나에 PC 프로필(최대 12: 라벨·호스트·포트·MAC, 토큰은 선택 시에만), 빠른 URL 칩(8), 단축키 칩(8), 트랙패드 설정(커서/스크롤 감도·탭 클릭·자연 스크롤·햅틱)을 담습니다. 순수 Java `RemoteBackup`(내보내기·파싱·병합·파일명): 토큰 미포함 시 `"token": ""`로 쓰고 가져올 때 같은 호스트:포트/id의 기존 토큰을 유지. 가져온 값은 `PcProfiles`·`QuickChips`·`RemoteLink`·`TrackpadMath`로 재검증(잘못된 URL 스킴·액션·호스트·멀티캐스트 MAC·토큰 문자는 건너뛰기/비우기, 감도 20~300 클램프), 입력 256 KiB·중첩 16단계 상한, `app`/`version` 불일치·상위 버전 거부. Android는 SAF(`ACTION_CREATE_DOCUMENT`/`ACTION_OPEN_DOCUMENT`, 새 권한 없음), PWA는 Blob 다운로드/파일 선택이며 같은 JSON 형식으로 서로 호환.
- **PC 서버 콘솔 첫 실행 안내** — 배너에 First-run check(Windows Firewall · Private 네트워크 / TCP 8765, `http://127.0.0.1:<port>/setup`, 같은 Wi‑Fi·게스트 격리 주의, Android 페어링 URL·iPhone 홈 화면 추가 단계) 추가.

### 2) PC 서버 보안 감사 (`pc-server/`)
- **`AuthThrottle` IPv6 정규화·스푸핑 차단**: `normalize_client_address`가 `ipaddress`로 `::ffff:127.0.0.1`/`::ffff:7f00:1`/`0:0:0:0:0:0:0:1`/`::1%lo`/대문자 표기를 같은 키로 모읍니다(주소 계열을 바꿔 시도 한도 2배·잠금 우회하던 문제). 표 크기는 중복 없는 클라이언트 수로 세고, 지금 처리 중인 클라이언트는 축출하지 않아 만원일 때도 잠금 배증 단계가 유지됩니다. 동시 실패 호출은 남은 잠금 시간을 그대로 반환.
- **중복·비정상 `Content-Length` 400**: 헤더 2개 이상(같은 값 포함) 또는 ASCII 숫자가 아닌 값(`+5`, `1_1`, 전각/아랍어 숫자)을 거부하고 연결을 닫습니다.
- **`/api/openurl` 우회 차단**: `%0a`·`%0d%0a`·`%09`·`%00`·`%5c`와 이중/삼중 인코딩(`%250a`, `%25250a`), `%` 호스트, 전각 포트, 포트 0을 거부. 정상 `%20` 경로와 IPv6 리터럴은 허용. Android `RemoteLink`·PWA `normalizeOpenUrl`에도 동일 규칙.
- **`/api/clipboard` 크기·타입**: 비문자열 `text` 400 `bad_text`, 200,000자 초과 400 `too_long`, 1 MiB 초과 본문 413/400. 응답 UTF‑8 인코딩은 고립 서로게이트 안전 처리.
- **Win32 복구**: `release_modifiers`가 한 키 실패에도 네 수정 키 모두 시도+1회 재시도 후 `BackendError`; `SendInput` 실패 메시지에 Win32 오류 코드; 입력 텍스트 고립 서로게이트 `?` 치환; `webbrowser.open` 예외를 `BackendError`로 감싸 500 `backend_error`로 응답.
- `VERSION 0.0.5`. `/api/*` 경로·Origin/Host/토큰 경계 변화 없음.

### 3) Android · PWA
- `QuickChips`: 종류별 8개 상한(URL 8 + 단축키 8 = 16, 이전 합계 8 잘림 수정), U+001F 구분자 이스케이프·라벨 정제, 64 KiB 손상 저장 무시. `ProfileStatus`: 중복 엔드포인트 제거·음수 시각 클램프·32 KiB 상한·최신 24개 유지. `KeyLock`: 대소문자/공백 정규화. `PcProfiles`: MAC 표기 확장(콜론·하이픈·Cisco 점·12자리·공백/탭), 혼합 구분자·전각·멀티캐스트 거부. `WakeOnLan`: 주입 가능한 `PacketSender`로 실패 타깃 무시 루프, 224.0.0.0/3·선행 0 옥텟 지향 브로드캐스트 제외. `AppUpdater`: 인용 HTML 200 폴백 태그 추출 수정, ZIP EOCD 필드별 검증(디스크·엔트리 수·주석 끝·CD 범위), 다운로드 전 크기 상한 검사. `RemoteProtocol.VERSION 0.0.5` · `USER_AGENT PadRemote/0.0.5` · manifest `versionCode 5`/`versionName 0.0.5`.
- **WCAG AA 대비**: 라이트 `op_text_muted #626E7B`, `op_slider_track #788A9F`; 다크 `op_choice_stroke #62738A`; 입력칸 1dp `op_choice_stroke` 테두리. PWA CSS도 같은 값과 `.field` 테두리, 360px 이하 여백·격자·칩·도크·글꼴 축소와 `overflow-wrap: anywhere`.
- **PWA v0.0.5**: `sw.js` 캐시 `padremote-v0.0.5`, 연결 · 설정에 백업 스위치·내보내기·불러오기 UI, `buildBackupJson`/`applyBackupObject`/`syncSettingsUI`, `hasEncodedUnsafe` URL 정규화 강화.
- **JVM 2,061체크**(+351) · **Python 93테스트**(+14).

## 변경점 (v0.0.4) — 수정 키 잠금 · 단축키/URL 칩 · 프로필 상태 · 인증 브루트포스 방어

**Remote Mouse·Unified Remote·KDE Connect 벤치마크에서 고른 실용 기능 3종과 PC 서버·Android·PWA 정밀 버그·보안 재감사.**

### 1) 새 기능
- **수정 키 잠금 (Ctrl · Shift · Alt · Win)** — 키보드 카드에 토글 4개. 켜고 다음 키(기본 키·문자 키 A–Z/0–9)를 누르면 `combo:ctrl+shift+t` 한 개의 요청으로 전송하고 잠금은 자동 해제. `잠금 해제`·탭 이동·`onPause` 시 `release_modifiers` 스윕. 서버 `POST /api/key` 는 `combo:<mods>+<key>`(소문자·중복 금지·키 표 제한)와 `release_modifiers` 를 받고 나머지는 400 `bad_action`. 순수 Java `KeyLock`(서버 표와 동일 규칙).
- **내 단축키 칩** — 키보드·재생 키를 길게 누르면 칩으로 고정(최대 8), 탭=전송, 길게 누르면 삭제 확인. PWA는 드롭다운+추가·`×` 삭제.
- **빠른 URL 칩** — 클립보드 카드에서 현재 입력을 http(s) URL 칩으로 저장(이름 다이얼로그, 최대 8), 탭하면 PC 브라우저에서 열기. 기존 URL 화이트리스트(`normalizeOpenUrl`)+서버 `/api/openurl` 검증 그대로. 순수 Java `QuickChips`.
- **프로필별 마지막 연결 상태** — 저장된 PC 칩 아래 `3분 전 연결됨`/`1시간 전 연결 실패 · 마지막 성공: …`, 현재 PC 상태 줄 아래 `마지막 성공: …`. 순수 Java `ProfileStatus`(실패해도 마지막 성공 유지, 30초에 최대 1회 저장). PWA 연결 카드에도 `마지막 성공` 시각.
- **Wake-on-LAN 원인별 안내** — 타깃별 매직 패킷 3회 전송(`WakeOnLan.SEND_REPEATS`), `sendResult`/`guidanceKey` 로 보냄(BIOS WOL·유선 랜·빠른 시작 체크리스트)/Wi‑Fi 아님/소켓 실패를 콜아웃으로 안내. 멀티캐스트 MAC(첫 옥텟 LSB=1) 거부, `0.0.0.0`·`127.x` 힌트의 /24 지향 브로드캐스트 생략.

### 2) PC 서버 보안 감사 (`pc-server/`)
- **인증 브루트포스 방어**: 클라이언트 주소별 실패 토큰 60초에 10번 → 30초 잠금(배증, 최대 5분). 잠금 중에는 토큰 비교 전에 429 `too_many_attempts` + `Retry-After`. 성공하면 기록 삭제, 테이블 512개 상한 (`AuthThrottle`).
- **청크 본문(request smuggling) 수정**: `Transfer-Encoding: chunked` 본문을 0바이트로 읽고 남은 데이터를 다음 요청으로 파싱하던 문제 → 400 `bad_request` + 연결 종료.
- **유휴 keep-alive 정리**: 소켓 타임아웃 30초, 본문 도중 멈춘 클라이언트도 400으로 정리.
- **로그 제어문자 주입 방지**: 로그 경로의 C0/C1 제어문자 치환·160자 제한. IPv6 `Host` 말이 아닌 꾸리미(`[::1]junk`, `[::1]:abc`) 403.
- **IPv6**: `--host ::`/`::1` → `PadRemoteServerV6`(AF_INET6), 페어링 URL `http://[::1]:8765/?token=…` 대괄호, `is_lan_host` ipaddress 기반. `--host 192.168.0.5:8765`·잘못된 `PADREMOTE_PORT` 는 명확한 오류로 거부.
- **Win32 stuck modifier 수정**: `_combo` 해제 루프 `finally`, 해제 실패 시 전체 키 재시도, `_tap`/`_hold`(줌)·볼륨 키-업 재시도. VK 표를 조합 키 전체로 확장.
- **클립보드 대용량**: get 응답 200,000자 상한+`truncated`, `read_utf16z` `GlobalSize` 한도(400,000 코드 유닛), 고립 서로게이트 `?` 치환.
- 비문자열 `action` 이 500을 내던 것을 `/api/key`·`/api/media`·`/api/power` 모두 400 `bad_action` 으로. 경로 탐색 10형식 404 회귀 고정.

### 3) Android · PWA
- `RemoteLink` IPv6 대괄호 URL·`portInHostInput("[::1]:9000")`·`cleanHost`. `AppUpdater.apkProblem`(빈 파일·크기 불일치·ZIP 아님·EOCD 없음 → `update_apk_corrupt`), `pickApkAsset` 외부 버전 APK 폴백 제거, https만 리다이렉트 허용.
- PWA: `sw.js` 캐시 `padremote-v0.0.4`, 수정 키 잠금 줄·문자 격자·단축키 칩·URL 칩·`마지막 성공`, `visibilitychange`/`pagehide` 에서 드래그 잠금·수정 키 잠금 해제(`keepalive`), 입력 글꼴 16px, `too_many_attempts`(429), IPv6 페어링 링크 파싱.
- 버전: `0.0.4` · `versionCode 4` · `RemoteProtocol.VERSION 0.0.4` · `AppUpdater.USER_AGENT PadRemote/0.0.4` · 서버 `VERSION 0.0.4` · SW `padremote-v0.0.4`. 6개 언어 README·`pc-server/README.md`·`docs/releases/v0.0.4.md` 동기화.
- **JVM 1,710체크**(+549) · **Python 79테스트**(+26).

## 변경점 (v0.0.3) — 저장된 PC 프로필 · Wake-on-LAN · 보안 감사

**집 PC·매장 PC를 1번에 오가는 저장 프로필 + 패킷 한 장으로 깨우는 Wake-on-LAN + 영상 재생 조작 4키 + PC 서버·Android·PWA 깊은 버그·보안 감사.**

### 1) 새 기능
- **저장된 PC 프로필**: `연결 · 설정 → PC 연결` 맨 위에 저장된 PC 칩(최대 12개). 칩을 한 번 누르면 라벨·호스트·포트·토큰·MAC이 한꺼번에 바뀌고 바로 연결 테스트까지 진행합니다. `현재 PC 저장`은 같은 호스트:포트면 그 프로필을 업데이트하고, 새 PC면 이름을 묻는 불투명 다이얼로그를 띄웁니다. 현재 연결과 같은 프로필에는 `삭제` 버튼(확인 다이얼로그). 저장 형식은 SharedPreferences `remote/profiles`의 이스케이프된 한 줄/프로필 문자열이며, **v0.0.2의 단일 PC 설정(host/port/token)은 첫 프로필로 자동 마이그레이션**됩니다. 순수 Java `PcProfiles`(검증·직렬화·마이그레이션·upsert/remove/newId)로 분리해 JVM 테스트가 그대로 검증합니다.
- **Wake-on-LAN (선택)**: `연결 · 설정 → PC 연결`에 **MAC 주소** 입력칸과 **PC 깨우기 (WOL)** 버튼. MAC은 `AA:BB:CC:DD:EE:FF` 또는 `AA-BB-CC-DD-EE-FF`(소문자 허용, 대문자 콜론 형식으로 정규화, `00:…`·`FF:…` 거부)만 통과합니다. 순수 Java UDP 매직 패킷(6×`0xFF` + MAC×16 = 102바이트)을 UDP 9번 포트로 브로드캐스트(`255.255.255.255` + PC IP 기준 `/24` 지향 브로드캐스트 `x.x.x.255`). **새 권한 없음** — 기존 `INTERNET` 권한으로 UDP 브로드캐스트가 됩니다. 프로필마다 MAC이 함께 저장됩니다.
- **빠른 재생 조작 4키 (YouTube·넷플릭스)**: `미디어 · 전송 → 미디어 제어` 아래 컴팩트 한 줄 — **5초 뒤로(`←`)** · **재생·정지(`Space`)** · **5초 앞으로(`→`)** · **M 음소거(`M`)**. 서버 `KEY_ACTIONS`에 `m`을 추가하고 Windows 백엔드에 `VK_M(0x4D)`를 매핑(`space`·방향키는 기존 허용 목록). PWA에도 미디어 카드의 재생 조작 줄 + 키그리드 `Space`·`M` 버튼을 추가했습니다.

### 2) PC 서버 보안 감사 (`pc-server/`)
- **CSRF / Origin 검증**: `/api/*`에서 `Origin` 헤더가 있으면 `http://<Host>`와 정확히 같은 오리진만 허용하고 아니면 403 `forbidden_origin`(예: `null`, 다른 포트, `https://`, 다른 LAN IP). `Sec-Fetch-Site: cross-site`도 403. 응답에는 `Access-Control-Allow-Origin`을 **절대 보내지 않으며**(주석으로 명시), `OPTIONS` 프리플라이트는 405입니다. 토큰이 있어도 다른 웹 페이지는 호출할 수 없습니다.
- **DNS 리바인딩 Host 검증**: `Host` 헤더 호스트가 IP 리터럴·`localhost`·`.local`/`.lan`/`.home.arpa`·점 없는 LAN 호스트명이 아니면(예: `evil.example:8765`) 403 `forbidden_host`. `/api/*`에만 적용하고 PWA 셸·정적 파일은 그대로 제공합니다.
- **`/setup` 루프백 판정 강화**: 세 문자열 비교 대신 `ipaddress` 기반 `is_loopback_address()` — `::1`, `0:0:0:0:0:0:0:1`, `::ffff:127.0.0.1`, `::ffff:7f00:1`, `127.0.0.0/8`, 존 ID(`%lo`) 모두 처리하고 `localhost`·`fe80::1`·사설 IP는 거부.
- **요청 본문 처리**: `Content-Length`가 음수/비숫자면 413 오인이 아니라 **400 `bad_request`**(연결 종료 헤더 포함), 1 MiB 초과는 413. **깊은 중첩 JSON**은 `json.loads`가 `RecursionError`를 던져 요청 스레드가 죽고 연결이 끊기던 문제 수정 → 400 `invalid_json`. 잘못된 UTF-8 본문도 400 `invalid_json`.
- **URL 스킴 화이트리스트 강화**: 백슬래시(`http://host\@evil`), 제로폭·양방향 같은 유니코드 포맷 문자(Cf), C1 제어문자, 사용자 정보, 포트 범위 밖(`:99999`, `:0`, `:abc`)을 거부. `/api/volume`의 `NaN`/`Infinity`는 400 `bad_value`.
- **`confirm` 엄격 불리언**: `restart`/`shutdown`은 `isinstance(confirm, bool) and confirm is True`만 허용 — `"true"`, `1`, `[true]` 모두 400 `confirmation_required`(회귀 테스트로 고정). `token_matches`는 str/bytes가 아닌 입력도 False.

### 3) Android 버그 수정 (`src/`)
- **`onConfigurationChanged` 안전성**: 언어·다크 모드·열 수 클래스(`configSignature`)가 그대로면 재구성을 건너뛰어 입력 중 커서/키보드가 유지됩니다. 실제로 바뀌면 **진행 중 트랙패드 제스처를 먼저 취소**(`padView.cancelGesture()`)하고 렌더 뒤 **포커스된 입력칸(IP/포트/토큰/MAC/클립보드/키보드)에 포커스와 커서를 복원**합니다.
- `MainActivity` 헤더 주석 `v0.0.1` → `v0.0.3`(기능 설명 갱신), `RemoteProtocol.VERSION`·`AppUpdater.USER_AGENT` 0.0.3, `AndroidManifest` `versionCode 3`·`versionName 0.0.3`. `DIALOG_PERCENT=0`·순수 뉴트럴 배경 불변식 유지.
- 클라이언트 URL 정규화(`RemoteLink.normalizeOpenUrl`)도 서버·PWA와 같은 강화 규칙(백슬래시·포맷 문자·C1·포트) 적용.

### 4) iPhone PWA (`pc-server/web/`)
- **`sw.js` 캐시 `padremote-v0.0.3` + 네트워크 우선 전략**: 이전엔 캐시 우선이라 새 서버 버전의 `app.js`가 늦게 반영됐는데, 이제 로컬 LAN 서버를 먼저 시도하고 성공하면 캐시를 갱신, PC가 잠들어 있으면 캐시로 답합니다. 이전 캐시는 activate에서 삭제.
- **재연결 백오프**: PC가 절전 중일 때 6초 고정 폴링을 하던 것을 6→12→24→48→60초 지수 백오프로 바꾸고, **탭이 숨겨지면(화면 꺼짐) 폴링을 완전히 멈춥니다**. 탭이 다시 보이면(`visibilitychange`) 백오프를 초기화하고 즉시 핑. 성공한 API 호출은 백오프를 리셋하고 핑 체인을 되살립니다.
- **재생 조작 줄** + 키그리드 `Space`·`M` 버튼, `[data-key]` 공용 핸들러.
- **`touch-action` 경계**: 슬라이더 `.range`에 `touch-action: pan-y`·`user-select: none`(비스듬한 드래그로 썸이 끊기지 않게), 트랙패드와 모달에 `overscroll-behavior: contain`. PWA URL 정규화에도 백슬래시·포맷 문자·C1·비밀번호 검사 추가.

### 5) 테스트 · 릴리스
- **JVM 1,161체크**(+378) · **Python 53테스트**(+11). 신규: `PcProfiles` MAC 검증 13+케이스·매직 패킷 102바이트·직렬화 왕복(한글/탭/백슬래시)·마이그레이션·상한 12·`WakeOnLan.broadcastTargets`·`RemoteProtocol.key("m"/"space"/방향키)`·URL 강화 거부 6케이스·`onConfigurationChanged` 취소/포커스 복원 소스 불변식·새 31개 언어 키 × 6개 언어·PWA 백오프/SW/재생 줄/touch-action 불변식 / Python: Origin·Sec-Fetch-Site·Host 가드(403)·CORS 헤더 부재·OPTIONS 405·음수/비숫자 Content-Length 400·잘못된 UTF-8·깊은 중첩 JSON 400·`confirm` 1/"true" 거부·NaN/Inf 볼륨·루프백 주소 14형식·URL 강화 7케이스·M/Space/방향키 Win32 매핑(0x4D/0x20/0x25/0x27).
- 버전: `versionName 0.0.3` · `versionCode 3` · `RemoteProtocol.VERSION 0.0.3` · `AppUpdater.USER_AGENT PadRemote/0.0.3` · 서버 `VERSION 0.0.3` · SW `padremote-v0.0.3`.
- 6개 언어 README · `pc-server/README.md` · `docs/releases/v0.0.3.md` 동기화.
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` 재사용(v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`) — 키스토어 재생성·변경 없음.

### 실기기 미검증 (v0.0.3, 정직한 기록)
- 실제 Windows PC에서의 Win32 입력(가짜 DLL 마샬링 테스트로 검증, 실제 `SendInput`은 미실행).
- 실제 공유기/WOL 지원 PC에서의 **Wake-on-LAN 매직 패킷** 수신(UDP 9 브로드캐스트는 JVM 테스트로 패킷·대상 주소만 검증, 실제 소켓 전송은 실기기 필요).
- 실제 iPhone Safari PWA의 백오프 핑·네트워크 우선 서비스 워커·재생 조작 줄 렌더링.
- 물리 OPD2515에서의 프로필 전환·MAC 입력·포커스 복원·재생 조작 줄.

## 변경점 (v0.0.2) — 벤치마크 · 깊은 버그 점검

**유사 앱(Unified Remote · KDE Connect · Remote for Windows/RPad · Mouse Server/Mouse AIO · LocalSend) 벤치마크에서 고른 실용 기능 3종 + PC 서버·Android·PWA 전면 버그 점검.**

### 1) 새 기능
- **핀치 확대·축소 (Ctrl+휠)**: 트랙패드에서 두 손가락을 벌리거나 오므리면 PC로 `Ctrl+휠` 줌을 보냅니다. 서버 `POST /api/mouse/zoom` (`{"delta": ±1..10}`), Android `TrackpadView`(두 손가락 거리 로그비 0.12당 1노치, `TrackpadMath.pinchAccumulate/pinchSteps/pinchRemainder`), PWA 터치 제스처 모두 지원. 줌이 발생한 이동은 스크롤로 보내지 않아 손떨림을 막음.
- **빠른 PC 단축키 5종**: 키보드 · 단축키 카드에 `바탕 화면(Win+D)` · `F11 전체화면` · `Ctrl+W 탭 닫기` · `Ctrl+Shift+T 닫은 탭 복구` · `Alt+F4 창 닫기` 버튼 추가(Android 4+3그리드 2줄, PWA 키그리드). 영상·웹툰 감상용. `Alt+F4`는 버튼을 직접 누른 명시적 동작이라 별도 확인 창 없이 전송(위험 표시 없음). 서버 허용 목록 `show_desktop/f11/ctrl_w/ctrl_shift_t/alt_f4`.
- **연결 지연(RTT) 배지 · 자동 재연결**: `/api/status`를 5초(Android)/6초(PWA)마다 조용히 핑해 왕복 지연을 `연결됨 · 12ms` 배지·부제목에 표시. 연결이 끊기면 "다시 연결 시도 중…"으로 바꾸고 스스로 재시도하다 복구 시 "PC에 다시 연결됐어요" 토스트. Android는 상태 변경 때만 전체 `render()`하고 지연 숫자만 바뀔 때는 배지 텍스트만 제자리 갱신(입력 중 키보드·포커스 보존). 잘못된 토큰(401)이면 15초 간격으로 재시도, 사용자가 해제하면 자동 재연결 안 함.
- 가로 스크롤은 v0.0.1부터 `MOUSE_HWHEEL`로 이미 지원되던 것을 확인·회귀 테스트로 고정.

### 2) PC 서버 버그 수정 (`pc-server/`)
- **64비트 Win32 `ctypes` 구조체 검증**: `INPUT`/`MOUSEINPUT`/`KEYBDINPUT`을 고정폭 타입(`c_int32/c_uint32/c_uint16/c_size_t`)으로 정의해 x64에서 `sizeof(INPUT) == 40`(타입 4 + 패딩 4 + 유니온 32, `union` 오프셋 8), x86에서 28임을 모듈 로드 시 확인. `wintypes`는 Windows 전용이라 Linux 테스트에서 레이아웃을 검증할 수 없던 문제 해결.
- **누락된 argtypes/restype 보강**: `GlobalFree`(포인터 잘림 버그 — x64에서 HGLOBAL을 c_int로 넘기던 문제), `GlobalAlloc/GlobalLock/GlobalUnlock`, `OpenClipboard/CloseClipboard/EmptyClipboard/GetClipboardData/SetClipboardData`, `SendMessageTimeoutW`(WPARAM/LPARAM/결과 포인터), `LockWorkStation`, `powrprof.SetSuspendState`(BOOLEAN 인자), `SendInput`. host DLL은 Windows에서만 지연 바인딩.
- **클립보드 HGLOBAL 누수 수정**: `GlobalLock` 실패, `OpenClipboard` 실패(10회 재시도 후), `EmptyClipboard`/`SetClipboardData` 실패 시 소유권이 넘어가지 않은 HGLOBAL을 `finally`에서 `GlobalFree`; `CloseClipboard`는 항상 `finally`; 성공 시 소유권 이전 후 이중 해제 없음.
- **클립보드 읽기 이식성**: `ctypes.wstring_at`은 호스트 `wchar_t` 폭에 따라 2/4바이트로 해석되므로 16비트 코드 유닛을 직접 읽는 `read_utf16z()`로 교체(이모지 서로게이트 페어·한글 정확).
- **유니코드 텍스트 입력 배치**: UTF-16 코드 유닛(이모지·한글)을 `MAX_INPUTS_PER_SEND=64` 이벤트씩 묶어 `SendInput` 호출 횟수를 최대 32자당 1회로 줄임. CRLF의 CR 무시, `\n`→Enter, `\t`→Tab.
- **절전 인자 수정**: `SetSuspendState(False, True, False)` → `(False, False, False)` — `bForce=True`는 앱의 거부(저장 안 한 작업·녹화 등)를 무시하고 강제로 절전시키던 문제.
- `ThreadingHTTPServer`: `allow_reuse_address`·`daemon_threads` 유지 확인, `request_queue_size = 64`로 드래그 중 몰리는 이동 요청 대비. `UnsupportedBackend`에 `zoom` 추가, `/api/status` features에 `zoom`·`shortcuts` 포함.
- 마우스 상대 이동은 SendInput 상대 `MOUSE_MOVE`라 DPI 배율·다중 모니터 음수 좌표 영향 없음(주석으로 명시).

### 3) Android 버그 수정 (`src/`)
- **드래그 잠금 정리 강화**: `onPause`에서 진행 중 트랙패드 제스처 취소(`cancelGesture`) + 드래그 잠금이 켜져 있으면 전용 데몬 스레드로 왼쪽 버튼 up을 보내고 잠금 해제(복귀 시 화면 갱신). `onDestroy`도 같은 헬퍼 사용. 상태 복원(`onCreate`)에서 `dragLock=true`를 그대로 믿던 버그 수정 — 이전 인스턴스가 버튼을 뗀 뒤에도 UI가 "눌림"으로 남고 다시 켜면 down 없이 up만 가던 문제(복원값이 true면 안전하게 up을 한 번 더 전송하고 꺼진 상태로 시작).
- **슬라이더 제스처 보호**: 감도 2개·볼륨·리퀴드 글래스 슬라이더 드래그 중 `requestDisallowInterceptTouchEvent(true)` → 주변 `ScrollView`가 비스듬한 드래그를 가로채던 문제 수정.
- **`onConfigurationChanged` 안전성**: 마스터 테마/언어 변경 시 `render()` 재구성(입력 중 텍스트·스크롤 위치는 필드/`pendingScrollY`로 보존).
- **트랙패드 핀치**: `TrackpadView`에 두 손가락 거리 추적·`onZoom(steps)` 콜백·`cancelGesture()` 추가, 핀치 노치가 나온 이동은 스크롤하지 않음.
- 이동/스크롤 코얼레싱(이미 있던 `moveFlushing`/`scrollFlushing`) 동작 확인 — 빠른 손가락에도 HTTP 요청이 쌓이지 않고 다음 응답 후 합산 전송.
- 트랙 두께 8dp·`DIALOG_PERCENT=0`·순수 뉴트럴 `#F5F6F8`/`#0E1014` 불변식 확인(수정 불필요).
- 6개 언어 새 문구 9개 키: `conn_status_on_ms`, `pad_ping_ms`, `pad_auto_reconnecting`, `conn_reconnected_toast`, `key_show_desktop`, `key_f11`, `key_ctrl_w`, `key_ctrl_shift_t`, `key_alt_f4` (ko/en/zh/ja/ru/th 각각 번역).

### 4) iPhone PWA 버그 수정·보강 (`pc-server/web/`)
- **첫 페어링에서 호스트가 비던 버그**: QR/페어링 URL(`/?token=...`)로 처음 열면 토큰만 저장되고 `conn.host`가 비어 있어 `configured()`가 false라 모든 조작이 "PC 연결 정보를 먼저 입력하세요"로 막히던 문제. PWA는 PC 서버가 직접 서빙하므로 `location.hostname`/`location.port`를 PC 주소로 채우고 바로 연결 상태로 저장한다(이후 같은 주소로 재방문하면 자동 사용).
- **평문 HTTP 클립보드 폴백**: `navigator.clipboard`는 HTTPS(보안 컨텍스트)에서만 존재. PC 클립보드 가져오기에서 기존에는 복사가 조용히 실패했는데, `copyTextCompat()`(보안 컨텍스트 → Clipboard API, 아니면 숨은 `textarea` + `execCommand('copy')`)로 시도하고 실패하면 입력창에 텍스트를 선택해 두고 "길게 눌러 복사하세요" 안내. 서버 명령 복사도 같은 헬퍼 사용.
- **iOS Safari 세이프 에어리어**: 상단 바·페이지 좌우 패딩에 `env(safe-area-inset-left/right)` 적용(가로 모드 Dynamic Island/노치), 트랙패드에 `-webkit-touch-callout: none`, 버튼 `touch-action: manipulation`. `100dvh` 유지.
- **RTT 배지 · 자동 재연결**: 6초 간격 상태 핑, `연결됨 · 12ms` 표시, 연결 끊김 시 "다시 연결 시도 중…" + 탭 복귀(`visibilitychange`) 시 즉시 핑, 복구 시 토스트. 잘못된 토큰은 설정 열기 안내.
- **핀치 줌** 터치 제스처(로그 거리비 0.12당 1노치), 키그리드에 빠른 단축키 5개 추가, 안내 문구 갱신. 서비스 워커 캐시 이름 `padremote-v0.0.2`.

### 5) 테스트 · 릴리스
- **JVM 783체크**(+157) · **Python 42테스트**(+15). 신규: 핀치 줌 수식·`RemoteProtocol.zoom` 요청/클램프·새 단축키 허용 목록·Win32 `INPUT` 40바이트 레이아웃과 오프셋·가짜 Win32 DLL 대상 SendInput 마샬링(이동 누적·휠/가로 휠·Ctrl+휠 줌·단축키 조합·이모지/한글 서로게이트 페어·배치 상한·클립보드 왕복/실패 시 GlobalFree/CloseClipboard·절전 비강제)·`/api/mouse/zoom` 검증·PWA/서버/매니페스트 v0.0.2 불변식.
- 버전: `versionName 0.0.2` · `versionCode 2` · `RemoteProtocol.VERSION 0.0.2` · `AppUpdater.USER_AGENT PadRemote/0.0.2` · 서버 `VERSION 0.0.2`.
- 6개 언어 README · `pc-server/README.md` · `docs/releases/v0.0.2.md` 동기화.
- 서명: 기존 `/workspace/padremote-keystore/padremote-release.jks` 재사용(v3-only, 인증서 SHA-256 `f6f996bceb96dba72796f455a72bcb6d875771416f8a78fcbe552cf3eb9d19d2`) — 키스토어 재생성·변경 없음.

### 실기기 미검증 (v0.0.2, 정직한 기록)
- 실제 Windows PC에서의 Win32 호출(가짜 DLL 자동 테스트로 마샬링은 검증했지만 실제 `SendInput`·클립보드·절전·Ctrl+휠 줌은 미실행).
- 실제 iPhone Safari PWA 터치 제스처(핀치 줌·클립보드 폴백·세이프 에어리어 렌더링).
- 물리 OPD2515에서의 앱 실행(핀치 줌·RTT 배지·슬라이더 드래그).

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
