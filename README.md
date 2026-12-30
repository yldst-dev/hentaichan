<div align="center">

![HentaiChan Banner](docs/assets/banner.svg)

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.13.0" />
  <img src="https://img.shields.io/badge/Material_3-1.5.0_Expressive-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3 Expressive" />
  <img src="https://img.shields.io/badge/Android-API_26+-3DDC84?style=for-the-badge&logo=android&logoColor=1B1B1F" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/macOS-13+_Apple_Silicon-1D1B20?style=for-the-badge&logo=apple&logoColor=white" alt="macOS 13+ Apple Silicon" />
  <img src="https://img.shields.io/badge/Windows-10_/_11_x64-0078D4?style=for-the-badge&logo=windows&logoColor=white" alt="Windows 10/11 x64" />
  <img src="https://img.shields.io/badge/Architecture-KMP_+_Clean_MVI-386A20?style=for-the-badge" alt="KMP Clean Architecture + MVI" />
  <img src="https://img.shields.io/badge/License-MIT-49454F?style=for-the-badge" alt="MIT License" />
</p>

<p>
  <a href="../../releases/latest"><strong>최신 릴리스 다운로드 (Android APK · macOS DMG · Windows Setup EXE)</strong></a>
  &nbsp;&middot;&nbsp;
  <a href=".github/workflows/ci.yml">CI 워크플로</a>
  &nbsp;&middot;&nbsp;
  <a href=".github/workflows/release.yml">릴리스 자동화</a>
  &nbsp;&middot;&nbsp;
  <a href="LICENSE">MIT 라이선스</a>
</p>

</div>

---

## 개요

**HentaiChan**은 `Kotlin Multiplatform`과 `Compose Multiplatform` (`Material 3 Expressive`)으로 구축한 크로스 플랫폼 만화 뷰어입니다.
공통 `:shared` 모듈을 중심으로 네이티브 **Android 앱**(`:app`)과 독립 실행형 **macOS · Windows 데스크톱 앱**(`:desktopApp`)이 동일한 UI/UX와 핵심 기능을 공유하며, 실행 시 우선 자동 업데이트, 부드러운 우측 상세 패널 슬라이드, 내장 SNI/DoH 검열 우회, 오프라인 한국어 태그 사전, 온디바이스·비전 API 만화 자동 번역, WebDAV 동기화까지 프로덕션 수준으로 제공합니다.

---

## 주요 기능

| 영역 | 세부 기능 |
| :--- | :--- |
| **네트워크 및 SNI 검열 우회** | `DoH` (Cloudflare / Google / 시스템 전환), TLS `ClientHello` `SNI Fragmentation`, 사용자 지정 HTTP/SOCKS5 프록시, 500ms 요청 디바운스, `429`/`503` 지수 백오프, 서명 이미지 URL 만료 5분 전 및 `403`/`410` Single-flight 자동 갱신 |
| **탐색 · 검색 · 뷰 모드** | 가로 스크롤 언어 필터 바, `Room FTS4` 오프라인 한국어·영문 태그 사전, 255자 제한 대응 하이브리드 쿼리 빌더, 3-State 태그 칩(`+`/`-`), 별점·페이지·조회수 `RangeSlider`, 8개 장르 마스터 필터, 검색 프리셋 저장, 우측 상단 5단계 썸네일 크기 슬라이더 및 **카드 · 표지 · 라인** 3종 뷰 모드 전환 |
| **고성능 뷰어 및 데스크톱 조작** | `Coil 3` 기반 우→좌·좌→우·세로 스크롤·양면 보기(표지 오프셋 + EXIF `orientation` 보정), 여백 자동 자르기, 자동 스크롤, 색상 필터, 페이지 북마크, 전 플랫폼 우측 상세 패널 스프링 슬라이드 전환, Android 폴더블 2패널·힌지 여백·테이블탑 덱, 데스크톱 프레임 동기화 부드러운 휠 스크롤, 마우스 좌클릭 드래그 관성 스크롤, 키보드 단축키 및 뷰어 현재 화면 캡처(여백 자동 제거)·클립보드 복사·저장·URL 공유 |
| **만화 자동 번역 파이프라인** | `ONNX Runtime` RT-DETR 말풍선 감지(Android NNAPI / macOS CoreML / Windows CPU) + `CharSpot` OCR + 로컬 LLM(`LiteRT-LM` `.litertlm`, Android `llama-android` `.gguf`) 및 내장 OpenAI Codex OAuth 게이트웨이 / OpenRouter / 외부 비전 API 지원, 작품별 용어집, 말풍선 개별 편집·재번역, 타원형 소프트 마스크 오버레이 및 번역본 CBZ 내보내기 |
| **라이브러리 · 동기화 · 외부 가져오기** | 커스텀 폴더별 북마크, 이어보기 읽기 기록, 오프라인 백그라운드 다운로드, 4개 탭 다중 선택 및 5초 삭제 되돌리기, WebDAV 양방향 병합 동기화, AES-256 암호화 JSON 백업/복원, Mihon·Tachiyomi·Violet·EhViewer 북마크 및 로컬 폴더·CBZ/ZIP 가져오기 |
| **보안 · 프라이버시 · 자동 업데이트** | Android Keystore / macOS Keychain / Windows DPAPI 기반 `SecretBox` AES-GCM 암호화, PBKDF2 PIN 잠금, Android 전용 시크릿 모드·`FLAG_SECURE`·생체 인증·계산기 위장, PC 레일 하단 기록·캐시 일괄 삭제, 앱 실행 시 최우선 GitHub Releases 자동 확인 및 플랫폼별 원클릭 셀프 업데이트(`.apk` / `.dmg` / `.exe`) |

---

## macOS · Windows 데스크톱 UX 및 단축키

데스크톱 앱은 macOS 커스텀 Retina 설치 이미지(`.dmg`)와 Windows 전용 Material 3 무테두리 설치기(`.exe`)로 배포되며 동일한 핵심 기능과 OS별 네이티브 통합 UI를 제공합니다.

- **OS 통합 타이틀바**: macOS는 `fullWindowContent` 투명 신호등 타이틀바로, Windows는 앱 테마(라이트·다크·AMOLED) 및 뷰어 대비에 맞춰 자동 동기화되는 36dp 무테두리 통합 타이틀바, Fluent 창 제어 버튼, 8방향 크기 조절, DWM 둥근 모서리로 상단 바와 하나의 면을 이룹니다.
- **고주사율 렌더링 안정화**: macOS는 Metal 삼중 버퍼링과 `metalSynchronousLiveResize`, Windows는 Direct3D 삼중 버퍼링과 `direct3DSynchronousLiveResize`·VSync 프레임 페이싱을 적용해 60Hz/120Hz/144Hz+ 고주사율 모니터에서 깜빡임 없이 부드럽게 동작합니다.
- **데스크톱 탐색·뷰어 조작**: 탐색 상단 다크/라이트 모드 빠른 전환, 썸네일 크기 슬라이더 및 카드/표지/라인 뷰 전환, 마우스 휠 프레임 동기화 부드러운 스크롤, 마우스 좌클릭 드래그 관성 스크롤, 좌측 레일 하단 기록·캐시 일괄 삭제, 뷰어 공유 메뉴(작품 URL·현재 페이지 URL·보고 있는 이미지 복사/저장)를 지원합니다.

| 구분 | 단축키 (macOS / Windows) | 동작 |
| :--- | :--- | :--- |
| **전역 탐색** | `Cmd` / `Ctrl` + `1` · `2` · `3` (`,`) | 탐색 · 라이브러리 · 설정 탭 전환 |
| **검색 및 필터** | `Cmd` / `Ctrl` + `F` 또는 `/` · `K` | 검색창 포커스 / 필터 및 정렬 시트 열기 |
| **목록 제어** | `Cmd` / `Ctrl` + `R` (`F5`) · `Z` | 현재 목록 새로고침 / 5초 삭제 되돌리기 |
| **뷰어 이동** | `←` `→` `A` `D` `Space` `Shift+Space` | 이전 · 다음 페이지 이동 |
| **세로 · 끝 이동** | `↑` `↓` `W` `S` / `Home` `End` | 세로 스크롤 및 확대 패닝 / 첫·끝 페이지 이동 |
| **읽기 모드** | `1` / `2` / `3` / `4` | 우→좌 · 좌→우 · 세로 · 양면 모드 전환 |
| **확대 및 조작** | `+` `-` `0` / `Cmd·Ctrl+휠` / 좌클릭 드래그 | 확대 · 축소 · 초기화 / 드래그 스크롤 |
| **번역 · 화면** | `T` / `O`(홀드) / `B` / `G` / `U` / `F` (`F11`) | AI 번역 토글 / 원본 보기 / 북마크 / 표시 설정 / 자동 스크롤 / 전체 화면 |
| **도움말 · 닫기** | `F1` 또는 `?` / `Esc` (`Alt+←`) | 단축키 안내 열기 / 시트·전체 화면 해제·뒤로 가기 |

---

## 아키텍처

```mermaid
flowchart TB
    ANDROID["Android Shell (:app)\nMainActivity · WorkManager · Biometric · AppDisguise"]
    DESKTOP["Desktop Shell (:desktopApp)\nmacOS & Windows Window · Unified Titlebar · Shortcuts · jpackage DMG/MSI"]

    subgraph SHARED["Shared KMP Module (:shared)"]
        COMMON["commonMain\nCompose UI (MVI) · StartupUpdateGate · AppContainer (Manual DI)\nDomain · Repositories · Room KMP · DataStore · Coil 3 · OkHttp Bypass"]
        AMAIN["androidMain\nAndroidKeyStore · NNAPI/LiteRT/llama.cpp · MediaStore · APK Installer"]
        DMAIN["desktopMain\nmacOS Keychain & Windows DPAPI · ONNX/LiteRT-LM JVM · Skia Image · FileKit · Self-Updater"]
    end

    ANDROID --> SHARED
    DESKTOP --> SHARED
    COMMON --> AMAIN
    COMMON --> DMAIN
```

---

## 기술 스택

| 분류 | 라이브러리 및 버전 |
| :--- | :--- |
| **Language & Build** | Kotlin `2.4.21`, AGP `9.5.1`, KSP `2.3.16`, Gradle `9.7.0`, JDK `21` |
| **UI & Multiplatform** | Compose Multiplatform `1.13.0`, Material 3 `1.5.0` (Expressive), `lifecycle-viewmodel-compose` `2.11.0`, `navigation-compose` `2.10.0`, `androidx.window` `1.5.1`, FileKit `0.17.1` |
| **DI & Concurrency** | Manual `AppContainer` + `ViewModelProvider.Factory`, Kotlinx Coroutines `1.11.0` |
| **Network & Parsing** | OkHttp `4.12.1` (+ `okhttp-dnsoverhttps`), Retrofit `2.12.0`, Kotlinx Serialization `1.13.0` |
| **Storage & Media** | Room KMP `2.8.5` (FTS4), `sqlite-bundled` `2.7.1`, Paging 3 `3.5.3`, Coil 3 `3.6.3`, WorkManager `2.12.0`, DataStore `1.3.0`, Biometric `1.4.0` |
| **On-Device & Vision AI** | ONNX Runtime `1.32.0` (Android NNAPI / JVM CoreML), LiteRT-LM `0.21.0` (Android / JVM), `llama-android` `0.1.1`, Embedded Codex OAuth Gateway |
| **Testing** | JUnit `4.13.2`, Coroutines Test `1.11.0`, OkHttp `MockWebServer` `4.12.1` |

---

## 프로젝트 구조

```text
hentaichan/
├── shared/src/
│   ├── commonMain/kotlin/com/hentaichan/app/
│   │   ├── di/            # 수동 의존성 컨테이너 AppContainer 및 ViewModel 팩토리
│   │   ├── domain/        # 모델, 검색 빌더, 양면 계산, 보안(SecretBox/PinHasher), 번역·백업·업데이트
│   │   ├── data/          # Room KMP, DataStore, OkHttp DoH/SNI 우회, WebDAV, 번역 오케스트레이터
│   │   ├── platform/      # 플랫폼 추상화 계약 (Environment, FileSystem, Image, Translation, Shortcuts)
│   │   └── presentation/  # Compose MVI 화면 (Explore, Detail, Viewer, Library, Settings, Lock)
│   ├── androidMain/       # Android 플랫폼 어댑터, Keystore, NNAPI/LiteRT/llama 엔진, APK 설치기
│   ├── desktopMain/       # macOS·Windows 플랫폼 어댑터, Keychain/DPAPI, ONNX/LiteRT-LM JVM, 셀프 업데이터
│   ├── desktopTest/       # 데스크톱 셀프 업데이터 단위 테스트
│   └── commonTest/        # 공통 단위 테스트 스위트 (27개 스위트, 93건)
├── app/                   # Android 애플리케이션 셸, MainActivity, WorkManager 워커, 리소스
├── desktopApp/            # macOS·Windows Compose Desktop 셸, 통합 타이틀바, 단축키 매퍼, jpackage 번들 설정
└── .github/workflows/     # Android + macOS + Windows CI 검증, 병렬 APK/DMG/MSI 릴리스, Google Drive 백업
```

---

## 설치 및 빌드

### Windows 릴리스 설치
1. [GitHub Releases](../../releases/latest)에서 `hentaichan-v*-windows-x64-setup.exe`를 다운로드해 실행합니다.
2. Windows 다크·라이트 테마에 자동 반응하는 전용 Material 3 설치창이 열리며, 관리자 권한 없이 현재 계정에 설치되고 시작 메뉴·바탕화면 바로가기와 앱 제거 항목이 함께 등록됩니다.
3. 이후 새 버전이 출시되면 앱 실행 시 자동으로 확인하고 원클릭으로 인플레이스 업그레이드 및 재실행을 수행합니다.

### macOS 릴리스 설치
1. [GitHub Releases](../../releases/latest)에서 `hentaichan-v*-macos-arm64.dmg`를 다운로드해 엽니다.
2. 커스텀 Retina 설치창에서 `HentaiChan.app`을 오른쪽 `Applications` 폴더로 끌어다 놓아 설치합니다.
3. 로컬 임시 서명 빌드 특성상 최초 실행 시 macOS Gatekeeper 차단이 표시되면 앱을 우클릭해 `열기`를 선택하거나 터미널에서 아래 명령으로 격리 속성을 해제합니다.

```bash
xattr -dr com.apple.quarantine /Applications/HentaiChan.app
```

### 로컬 개발 및 빌드 요구 사항
- JDK 21 (`jpackage` 포함)
- macOS 커스텀 DMG 패키징: Python 3 (`dmgbuild`, `Pillow`)
- Windows 커스텀 설치기 패키징: .NET 8 SDK (`.NET Framework 4.8` WPF 타겟)
- Android SDK (`compileSdk 37.1`, `targetSdk 36`, `minSdk 26`)

### 테스트 및 검증
```bash
./gradlew :shared:desktopTest :desktopApp:test :app:lintDebug :app:assembleDebug
```

### 데스크톱 앱 실행 및 커스텀 설치기 패키징
```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:createReleaseDistributable
./packaging/macos/build_styled_dmg.sh
```

Windows 환경에서 커스텀 설치기(`setup.exe`) 생성:
```powershell
.\gradlew.bat :desktopApp:createReleaseDistributable
.\packaging\windows\pack_windows_installer.ps1 `
  -AppImageDir "desktopApp\build\compose\binaries\main-release\app\HentaiChan" `
  -OutExe "HentaiChan-setup.exe" `
  -Version "1.7.0"
```

### 서명된 Android 릴리스 APK 빌드
프로젝트 루트에 `keystore.properties`를 생성(Git 제외됨)한 뒤 릴리스 빌드를 실행합니다.

```properties
storeFile=release-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

```bash
./gradlew :app:assembleRelease
```

### GitHub Actions 자동 릴리스
저장소 시크릿(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`)이 구성된 상태에서 태그를 푸시하면 Ubuntu에서 서명된 Android APK를, macOS에서 커스텀 Retina DMG를, Windows에서 커스텀 Material 3 Setup EXE를 병렬 빌드해 GitHub Release에 함께 게시합니다.

```bash
git tag v1.7.0
git push origin v1.7.0
```

---

## 라이선스

이 프로젝트는 [MIT License](LICENSE)를 따릅니다.
