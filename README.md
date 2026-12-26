<div align="center">

![HentaiChan Banner](docs/assets/banner.svg)

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-BOM_2026.09.00-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Material_3-1.5.0_Expressive-6750A4?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3 Expressive" />
  <img src="https://img.shields.io/badge/Android-API_26+-3DDC84?style=for-the-badge&logo=android&logoColor=1B1B1F" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/Architecture-Clean_+_MVI-386A20?style=for-the-badge" alt="Clean Architecture + MVI" />
  <img src="https://img.shields.io/badge/License-MIT-49454F?style=for-the-badge" alt="MIT License" />
</p>

<p>
  <a href="../../releases/latest"><strong>최신 릴리스 APK 다운로드</strong></a>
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

**HentaiChan**은 `Kotlin` 100%와 `Jetpack Compose` (`Material 3 Expressive`)로 설계한 네이티브 Android 만화 뷰어 앱입니다.
`Clean Architecture` (`domain` / `data` / `presentation`)와 단방향 `MVI` (`StateFlow` + `SharedFlow`) 구조를 기반으로, 내장 SNI 검열 우회, 오프라인 한국어 태그 사전, 폴더블 적응형 레이아웃, 100% 쉐도우리스 UI, 자동 릴리스 업데이트까지 프로덕션 수준으로 구현했습니다.

---

## 주요 기능

| 영역 | 세부 기능 |
| :--- | :--- |
| **네트워크 및 SNI 검열 우회** | `DoH` (Cloudflare / Google / 시스템 전환), TLS `ClientHello` `SNI Fragmentation`, 사용자 지정 HTTP/SOCKS5 프록시, 500ms 요청 디바운스, `429`/`503` 지수 백오프, 서명 이미지 URL 만료 5분 전·`403`/`410` 자동 갱신(Single-flight) |
| **탐색 · 검색 · 마스터 필터** | 동인지·만화 기본 선택, 가로 스크롤 언어 선택 바(`전체`~`식자제거`), `Room FTS4` 오프라인 한국어·영문 태그 사전, 255자 제한 대응 하이브리드 쿼리 빌더(커서 유실 방지), 3-State 태그 칩(`+`/`-`), 별점·페이지·조회수 `RangeSlider`, 8개 장르 마스터 필터, 마지막 설정·필터·탭 영속화 |
| **고성능 뷰어 및 폴더블 대응** | `Coil 3` 기반 우→좌·좌→우·세로 스크롤·양면 보기(표지 단독 + 세로면 자동 페어링), EXIF `orientation` 보정, 앞뒤 2~3페이지 프리페칭, 볼륨키 넘김, 여백 자동 자르기, `WindowManager` 기반 폴더블 펼침 2패널·자동 양면 보기·힌지 여백·테이블탑 컨트롤 덱 |
| **라이브러리 및 오프라인 저장** | 커스텀 폴더별 북마크, 이어보기 읽기 기록, `WorkManager` 포그라운드 오프라인 다운로드(`filesDir` 격리 + `.nomedia`), 4개 탭 길게 누르기 다중 선택 관리, 북마크·다운로드 5초 카운트다운 되돌리기, JSON 백업 및 복원 |
| **프라이버시 · UX · 햅틱** | `FLAG_SECURE` 화면 보호, `BiometricPrompt` + PBKDF2 PIN 잠금, 시크릿 모드, 작품 공유 및 `#번호` 원탭 복사, 업로더 검색 이전 작품 복귀, 100% 쉐도우리스 Material 3 Expressive 디자인, API 34+ 하드웨어 파형 기반 고급 햅틱 피드백(설정에서 On/Off) |
| **자동 릴리스 업데이트** | 12시간 주기 GitHub Releases 자동 확인, SemVer/VersionCode 비교, HTTPS `.apk` 인앱 스트리밍 다운로드·패키지 검증 및 시스템 설치 화면 자동 실행 |

---

## 아키텍처

```mermaid
flowchart LR
    UI["Presentation Layer\nJetpack Compose MVI\nExplore / Detail / Viewer / Library / Settings"]
    DOM["Domain Layer\nModels / SearchQueryBuilder / SpreadLayoutCalculator\nPinHasher / BackupSerializer / AppVersionComparator"]
    DATA["Data Layer\nRepositories / Paging 3 / PendingDeletionCoordinator"]
    NET["Network & Bypass\nOkHttp 4 / DoH / SNI Fragmentation / Retrofit\nConfigLoader / ReaderParser / SignedUrlCache"]
    LOCAL["Local Storage & Workers\nRoom SQLite + FTS4 / DataStore\nCoil 3 Cache / WorkManager Offline Downloader"]

    UI --> DOM
    UI --> DATA
    DATA --> DOM
    DATA --> NET
    DATA --> LOCAL
```

---

## 기술 스택

| 분류 | 라이브러리 및 버전 |
| :--- | :--- |
| **Language & Build** | Kotlin `2.4.21`, AGP `9.5.1`, KSP `2.3.16`, Gradle `9.7.0`, JDK `21` |
| **UI & Design System** | Jetpack Compose BOM `2026.09.00`, Material 3 `1.5.0` (Expressive), `androidx.graphics:graphics-shapes` `1.1.0`, `androidx.window:window` `1.5.1` |
| **DI & Concurrency** | Hilt `2.61`, AndroidX Hilt `1.4.0`, Kotlinx Coroutines `1.11.0` |
| **Network & Parsing** | OkHttp `4.12.1` (+ `okhttp-dnsoverhttps`), Retrofit `2.12.0`, Kotlinx Serialization `1.13.0` |
| **Data & Background** | Room `2.8.5` (FTS4), Paging 3 `3.5.3`, Coil 3 `3.6.3`, WorkManager `2.12.0`, DataStore `1.3.0`, Biometric `1.4.0` |
| **Testing** | JUnit `4.13.2`, Coroutines Test `1.11.0`, OkHttp `MockWebServer` `4.12.1` |

---

## 프로젝트 구조

```text
app/src/main/java/com/hentaichan/app/
├── domain/
│   ├── backup/          # JSON 백업 직렬화 및 무결성 검증
│   ├── model/           # 도메인 엔티티, 마스터 필터, 언어 프리셋, 설정 모델
│   ├── search/          # 255자 하이브리드 검색 쿼리 빌더
│   ├── security/        # PBKDF2-HMAC-SHA256 PIN 해시
│   ├── update/          # 버전 비교기 및 릴리스 피드 파서
│   └── viewer/          # 양면 보기 슬롯 및 EXIF 보정 계산기
├── data/
│   ├── local/           # Room DB, FTS4 태그 사전, DAO, 엔티티
│   ├── paging/          # 원본 커서 보존 Keyset PagingSource
│   ├── preferences/     # DataStore 설정·상태 영속화 저장소
│   ├── remote/
│   │   ├── adapter/     # ConfigLoader, CatalogClient, ReaderParser, SignedUrlCache
│   │   └── network/     # DoH, SNI Fragmentation, 디바운스, 지수 백오프 인터셉터
│   ├── repository/      # Gallery, Library, 5초 지연 삭제 조정자
│   ├── update/          # GitHub Releases 체커 및 인앱 APK 다운로더·설치기
│   └── worker/          # WorkManager 오프라인 다운로더 및 태그 사전 동기화
└── presentation/
    ├── common/          # AppHaptics, FoldPosture, ShadowlessDefaults, SearchSessionStore
    ├── explore/         # 탐색 그리드, 언어 칩 바, 3-State 태그 검색, 필터 슬라이더 시트
    ├── detail/          # 작품 상세, 공유·번호 복사, 태그 4종 메뉴, 북마크 시트
    ├── viewer/          # 가로/세로/양면 뷰어, 테이블탑 컨트롤 덱, 볼륨키 디스패처
    ├── library/         # 4개 탭 라이브러리, 길게 누르기 다중 선택, 5초 되돌리기 배너
    ├── settings/        # 네트워크 우회, 햅틱, 마스터 필터, 보안, 백업, 자동 업데이트
    ├── lock/            # 생체 인증 및 PIN 잠금 오버레이
    └── theme/           # Material 3 Expressive 동적 컬러·도형·타이포그래피 토큰
```

---

## 빌드 및 배포

### 요구 사항
- JDK 21
- Android SDK (`compileSdk 37`, `targetSdk 36`, `minSdk 26`)

### 로컬 빌드 및 검증
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

### 서명된 릴리스 APK 빌드
프로젝트 루트에 `keystore.properties`를 생성(Git 제외됨)한 뒤 릴리스 빌드를 실행합니다.

```properties
storeFile=release-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

```bash
./gradlew assembleRelease
```

### GitHub Actions 자동 릴리스
저장소 시크릿(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`)이 구성된 상태에서 `app/build.gradle.kts`의 `versionCode`와 `versionName`을 올린 뒤 태그를 푸시하면 서명된 릴리스 APK가 자동으로 빌드·배포됩니다.

```bash
git tag v1.0.1
git push origin v1.0.1
```

---

## 라이선스

이 프로젝트는 [MIT License](LICENSE)를 따릅니다.
