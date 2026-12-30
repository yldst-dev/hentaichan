import type { LandingContent } from "../../domain/entities/featureShowcase";
import type { MaterialSeedOption, ThemeModeOption } from "../../domain/entities/themePalette";
import type { LandingContentRepository } from "../../domain/repositories/landingContentRepository";

const REPO_URL = "https://github.com/yldst-dev/hentaichan";
const RELEASE_TAG = "v1.6.0";
const RELEASE_DOWNLOAD_BASE = `${REPO_URL}/releases/download/${RELEASE_TAG}`;

export class StaticLandingContentRepository implements LandingContentRepository {
  getLandingContent(): LandingContent {
    return {
      hero: {
        headline: "하나의 코어로 완성한 만화 감상 경험",
        subtitle:
          "Material 3 Expressive와 Kotlin Multiplatform으로 Android, macOS, Windows에서 같은 속도와 편안함을 전합니다.",
        primaryCtaLabel: "최신 버전 내려받기",
        imagePath: "/images/hentaichan/hero-stage.jpg",
        imageAlt:
          "열린 도자기 책과 폴더블 스마트폰, 데스크톱 디스플레이가 하나의 받침대 위에 놓인 입체 스튜디오 장면",
      },
      features: [
        {
          id: "viewer",
          tabLabel: "읽기 환경",
          headline: "어떤 화면에서도 끊김 없이 부드러운 뷰어",
          summary:
            "양면 보기부터 세로 스크롤, 여백 자동 자르기, 폴더블 2패널과 120Hz 이상 고주사율 데스크톱 스크롤까지 읽기에 집중했습니다.",
          imagePath: "/images/hentaichan/feature-viewer.jpg",
          imageAlt:
            "양면으로 펼쳐진 도자기 페이지와 회전 다이얼, 광학 유리 확대경이 놓인 스튜디오 장면",
          keyPoints: [
            "우에서 좌, 좌에서 우, 세로 스크롤, 양면 보기 4가지 읽기 방식",
            "여백 자동 자르기와 EXIF 방향 자동 보정, 색상 필터 지원",
            "Android 폴더블 힌지 대응 및 macOS Metal과 Windows Direct3D 삼중 버퍼링",
          ],
          modalIntro:
            "Coil 3 이미지 파이프라인과 프레임 동기화 스크롤 엔진으로 모바일과 고주사율 데스크톱 모두에서 또렷하고 일정한 화면을 유지합니다.",
          specs: [
            {
              title: "4가지 읽기 방향과 양면 오프셋",
              detail:
                "오른쪽에서 왼쪽, 왼쪽에서 오른쪽, 세로 연속 스크롤, 표지 오프셋을 계산하는 양면 보기를 단축키 하나로 즉시 전환합니다.",
            },
            {
              title: "화면 여백 정리와 자동 스크롤",
              detail:
                "페이지 테두리 여백을 자동으로 잘라내고 EXIF 회전 정보를 보정하며, 자동 스크롤과 페이지별 북마크, 색상 필터를 함께 제공합니다.",
            },
            {
              title: "폴더블과 우측 상세 패널 슬라이드",
              detail:
                "Android 폴더블 힌지 영역을 피하는 2패널과 테이블탑 구성을 지원하고, 전 플랫폼에서 부드러운 스프링 슬라이드로 상세 화면을 엽니다.",
            },
            {
              title: "데스크톱 드래그 관성과 화면 캡처",
              detail:
                "프레임에 맞춘 휠 스크롤, 마우스 좌클릭 드래그 관성 이동, 여백을 제거한 현재 페이지 이미지 복사와 저장, 주소 공유를 지원합니다.",
            },
          ],
        },
        {
          id: "translation",
          tabLabel: "자동 번역",
          headline: "말풍선을 찾아 기기 안에서 바로 번역",
          summary:
            "ONNX Runtime 말풍선 감지와 CharSpot 글자 인식을 거쳐 기기 내 언어 모델이나 외부 비전 API로 원문 위에 자연스럽게 얹어줍니다.",
          imagePath: "/images/hentaichan/feature-translation.jpg",
          imageAlt:
            "투명 유리 말풍선 세 개와 연산 블록이 도자기 페이지 위에 놓인 스튜디오 장면",
          keyPoints: [
            "ONNX Runtime RT-DETR 말풍선 감지와 CharSpot 글자 인식 내장",
            "LiteRT-LM, llama-android 로컬 모델과 OpenAI Codex, OpenRouter 연동",
            "작품별 용어집, 말풍선 개별 수정 및 재번역, 번역본 CBZ 내보내기",
          ],
          modalIntro:
            "외부 서버에 이미지를 보내지 않는 로컬 파이프라인부터 고품질 비전 모델 연동까지 원하는 방식에 맞춰 번역을 구성할 수 있습니다.",
          specs: [
            {
              title: "하드웨어 가속 말풍선 감지와 OCR",
              detail:
                "Android NNAPI, macOS CoreML, Windows CPU 환경에 맞춰 RT-DETR 모델이 말풍선을 찾고 CharSpot OCR이 대사를 추출합니다.",
            },
            {
              title: "로컬 모델과 외부 API 자유 선택",
              detail:
                "기기에서 바로 돌리는 LiteRT-LM과 llama-android는 물론, 내장 OpenAI Codex OAuth 게이트웨이와 OpenRouter, 비전 API를 모두 지원합니다.",
            },
            {
              title: "자연스러운 오버레이와 용어집 관리",
              detail:
                "원문 말풍선 모양에 맞춘 부드러운 타원형 마스크 위에 번역문을 표시하며, 작품마다 고유명사 용어집을 따로 관리할 수 있습니다.",
            },
            {
              title: "개별 편집과 CBZ 아카이브 저장",
              detail:
                "어색한 말풍선만 눌러 직접 고치거나 다시 번역할 수 있고, 번역이 끝난 작품은 그대로 CBZ 파일로 묶어 소장할 수 있습니다.",
            },
          ],
        },
        {
          id: "network",
          tabLabel: "탐색과 우회",
          headline: "별도 앱 없이 열리는 네트워크와 빠른 태그 검색",
          summary:
            "내장 DoH와 SNI 분할 우회로 별도 VPN 없이 연결하고, 오프라인 한국어 태그 사전과 3단계 필터로 원하는 작품을 바로 찾습니다.",
          imagePath: "/images/hentaichan/feature-network.jpg",
          imageAlt:
            "다섯 개의 반투명 유리 고리를 통과하는 알루미늄 경로와 보라색 직선 막대 조형물",
          keyPoints: [
            "Cloudflare와 Google DoH, TLS SNI 분할 우회, HTTP 및 SOCKS5 프록시 내장",
            "Room FTS4 오프라인 한국어 및 영문 태그 사전과 3단계 포함 제외 칩",
            "카드, 표지, 라인 3가지 보기 전환과 5단계 썸네일 크기 조절",
          ],
          modalIntro:
            "안정적인 네트워크 복원력과 오프라인 한글 검색 사전을 결합해 탐색부터 열람까지 막힘없는 흐름을 만듭니다.",
          specs: [
            {
              title: "내장 DoH와 TLS SNI 분할 우회",
              detail:
                "Cloudflare, Google, 시스템 DNS 전환과 ClientHello SNI 분할, 사용자 지정 HTTP 및 SOCKS5 프록시를 앱 안에서 바로 설정합니다.",
            },
            {
              title: "만료 URL 자동 갱신과 과부하 방지",
              detail:
                "서명된 이미지 주소가 만료되기 5분 전과 403, 410 응답 시 자동으로 새 주소를 받아오며, 500ms 요청 디바운스와 지수 백오프로 연결을 지킵니다.",
            },
            {
              title: "오프라인 한글 태그 사전과 정밀 필터",
              detail:
                "Room FTS4 기반 한국어 태그 검색, 255자 제한에 맞춘 하이브리드 검색식, 포함과 제외를 나누는 3단계 태그 칩, 별점과 페이지 범위 슬라이더를 제공합니다.",
            },
            {
              title: "취향에 맞는 3가지 탐색 레이아웃",
              detail:
                "8개 장르 필터와 저장해 둔 검색 프리셋을 빠르게 불러오고, 카드, 표지, 라인 3가지 보기와 5단계 썸네일 크기를 즉시 조절합니다.",
            },
          ],
        },
        {
          id: "library",
          tabLabel: "서재와 보안",
          headline: "안전하게 보관하고 기기마다 이어보는 서재",
          summary:
            "폴더별 북마크와 오프라인 저장, WebDAV 양방향 동기화는 물론 OS 키 저장소 기반 암호화와 앱 잠금으로 사생활을 지킵니다.",
          imagePath: "/images/hentaichan/feature-library.jpg",
          imageAlt:
            "알루미늄 트레이 안의 도자기 아카이브 폴더 세 개와 잠금 큐브, 반투명 유리 구름 조형물",
          keyPoints: [
            "커스텀 폴더 북마크, 백그라운드 다운로드, 5초 삭제 되돌리기 지원",
            "WebDAV 양방향 병합 동기화와 AES-256 암호화 백업 및 외부 앱 가져오기",
            "Keystore, Keychain, DPAPI 비밀 보관함과 PIN 잠금, Android 계산기 위장",
          ],
          modalIntro:
            "모바일과 데스크톱 어디서 읽던 기록과 북마크가 안전하게 이어지며, 민감한 설정과 자격 증명은 운영체제 보안 영역에 암호화해 저장합니다.",
          specs: [
            {
              title: "체계적인 서재와 오프라인 보관",
              detail:
                "원하는 폴더로 북마크를 나누고, 읽던 페이지를 자동 기록하며, 백그라운드 다운로드와 4개 탭 다중 선택, 5초 삭제 되돌리기를 지원합니다.",
            },
            {
              title: "WebDAV 동기화와 외부 서재 가져오기",
              detail:
                "WebDAV 양방향 병합 동기화와 AES-256 암호화 JSON 백업을 제공하며, Mihon, Tachiyomi, Violet, EhViewer 북마크와 로컬 CBZ, ZIP을 불러옵니다.",
            },
            {
              title: "운영체제 수준 암호화와 잠금 보호",
              detail:
                "Android Keystore, macOS Keychain, Windows DPAPI 기반 AES-GCM 암호화 보관함과 PBKDF2 PIN 잠금을 적용했습니다.",
            },
            {
              title: "안심하고 쓰는 프라이버시 기능",
              detail:
                "Android에서는 시크릿 모드, 화면 캡처 차단, 생체 인증, 계산기 아이콘 위장을 제공하고, PC에서는 좌측 레일 하단에서 기록과 캐시를 한 번에 비웁니다.",
            },
          ],
        },
      ],
      shortcuts: [
        {
          category: "전역 탐색",
          keys: ["Cmd/Ctrl", "1", "2", "3"],
          action: "탐색, 라이브러리, 설정 화면 전환",
        },
        {
          category: "검색과 필터",
          keys: ["Cmd/Ctrl", "F", "/", "K"],
          action: "검색창 바로 이동 및 필터 시트 열기",
        },
        {
          category: "목록 새로고침",
          keys: ["Cmd/Ctrl", "R", "Z"],
          action: "현재 목록 새로고침 및 5초 삭제 되돌리기",
        },
        {
          category: "페이지 이동",
          keys: ["←", "→", "A", "D", "Space"],
          action: "이전 및 다음 페이지 넘기기",
        },
        {
          category: "스크롤과 끝 이동",
          keys: ["↑", "↓", "W", "S", "Home", "End"],
          action: "세로 이동, 확대 상태 패닝, 처음과 끝 이동",
        },
        {
          category: "읽기 방식",
          keys: ["1", "2", "3", "4"],
          action: "우에서 좌, 좌에서 우, 세로, 양면 보기 전환",
        },
        {
          category: "화면 확대",
          keys: ["+", "-", "0"],
          action: "확대, 축소, 원래 배율로 되돌리기",
        },
        {
          category: "번역과 표시",
          keys: ["T", "O", "B", "G", "U", "F"],
          action: "번역 켜고 끄기, 원본 보기, 북마크, 표시 설정, 자동 스크롤, 전체 화면",
        },
        {
          category: "안내와 닫기",
          keys: ["F1", "?", "Esc"],
          action: "단축키 안내 열기 및 시트나 전체 화면 닫기",
        },
      ],
      architectureLayers: [
        {
          id: "shared",
          moduleName: "shared",
          title: "공통 코어와 Clean Architecture",
          summary:
            "도메인 규칙, 검색 빌더, 양면 계산, 보안 암호화, Room KMP 저장소, OkHttp 우회 계층과 Compose MVI 화면을 한곳에서 공유합니다.",
          technologies: [
            "Kotlin 2.4.21",
            "Compose Multiplatform 1.13.0",
            "Material 3 1.5.0 Expressive",
            "Room KMP 2.8.5",
            "Coil 3.6.3",
          ],
        },
        {
          id: "android",
          moduleName: "app",
          title: "Android 네이티브 셸",
          summary:
            "Material You 동적 컬러, WorkManager 백그라운드 작업, NNAPI와 LiteRT-LM 및 llama.cpp 번역, 생체 인증과 계산기 위장을 담당합니다.",
          technologies: [
            "Android API 26+",
            "WorkManager 2.12.0",
            "Biometric 1.4.0",
            "ONNX NNAPI",
            "APK 원클릭 업데이터",
          ],
        },
        {
          id: "desktop",
          moduleName: "desktopApp",
          title: "macOS 및 Windows 데스크톱 셸",
          summary:
            "OS 통합 무테두리 타이틀바, Metal과 Direct3D 삼중 버퍼링, Keychain 및 DPAPI 보안 저장소, 단축키 체계와 자동 셀프 업데이트를 제공합니다.",
          technologies: [
            "JDK 21 jpackage",
            "Metal 및 Direct3D",
            "CoreML 및 ONNX JVM",
            "Keychain 및 DPAPI",
            "DMG 및 MSI 업데이터",
          ],
        },
      ],
      release: {
        appName: "HentaiChan",
        version: RELEASE_TAG,
        releasePageUrl: `${REPO_URL}/releases/latest`,
        repositoryUrl: REPO_URL,
        licenseUrl: `${REPO_URL}/blob/master/LICENSE`,
        ciWorkflowUrl: `${REPO_URL}/blob/master/.github/workflows/ci.yml`,
        platforms: [
          {
            id: "android",
            name: "Android",
            requirement: "Android 8.0 이상 (API 26+)",
            packageFormat: "APK",
            fileName: `hentaichan-${RELEASE_TAG}-release.apk`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-release.apk`,
            headline: "배경화면 색상을 그대로 담는 모바일 뷰어",
            summary:
              "Android Material You 동적 색상, 폴더블 2패널과 테이블탑 모드, 생체 인증과 계산기 위장까지 휴대 기기에 꼭 맞췄습니다.",
            highlights: [
              "배경화면에 맞춰 변하는 Material You 동적 팔레트와 AMOLED 순수 블랙",
              "폴더블 힌지 회피 2패널, 시크릿 모드, FLAG_SECURE 캡처 방지, 계산기 위장",
              "NNAPI와 LiteRT-LM, llama-android 온디바이스 번역 및 실행 시 APK 자동 업데이트",
            ],
            installNote:
              "서명된 릴리스 APK를 내려받아 바로 설치하며, 새 버전이 나오면 앱 실행 시 원클릭으로 업데이트합니다.",
          },
          {
            id: "macos",
            name: "macOS",
            requirement: "macOS 13 이상 Apple Silicon",
            packageFormat: "DMG",
            fileName: `hentaichan-${RELEASE_TAG}-macos-arm64.dmg`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-macos-arm64.dmg`,
            headline: "Metal 고주사율과 투명 신호등 타이틀바",
            summary:
              "Apple Silicon에 맞춘 독립 실행 앱으로, Metal 삼중 버퍼링과 CoreML 말풍선 감지, Keychain 암호화를 네이티브처럼 통합했습니다.",
            highlights: [
              "fullWindowContent 투명 신호등 타이틀바와 매끄러운 창 크기 조절",
              "Metal 삼중 버퍼링으로 120Hz ProMotion 디스플레이에서도 깜빡임 없는 스크롤",
              "macOS Keychain 비밀 보관함과 CoreML 가속 번역, DMG 자동 업데이트",
            ],
            installNote:
              "DMG를 마운트해 Applications 폴더로 복사하세요. 최초 실행 시 Gatekeeper 안내가 뜨면 앱을 우클릭해 열기를 선택하면 됩니다.",
          },
          {
            id: "windows",
            name: "Windows",
            requirement: "Windows 10 및 11 x64",
            packageFormat: "MSI",
            fileName: `hentaichan-${RELEASE_TAG}-windows-x64.msi`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-windows-x64.msi`,
            headline: "테마에 맞춘 무테두리 통합 타이틀바",
            summary:
              "관리자 권한 없이 설치하는 사용자 단위 MSI 패키지로, Direct3D 삼중 버퍼링과 Fluent 창 제어, DPAPI 보안 저장소를 지원합니다.",
            highlights: [
              "라이트, 다크, AMOLED와 뷰어 대비에 맞춰 자동 동기화되는 36dp 무테두리 타이틀바",
              "Direct3D 삼중 버퍼링과 VSync 프레임 페이싱으로 144Hz 이상 모니터 완벽 대응",
              "Windows DPAPI 암호화 보관함과 관리자 권한 없는 원클릭 인플레이스 업그레이드",
            ],
            installNote:
              "MSI 설치 파일을 실행하면 관리자 권한 없이 바로 설치되며, 시작 메뉴와 바탕화면에 바로가기가 자동 생성됩니다.",
          },
        ],
      },
    };
  }

  getSeedOptions(): readonly MaterialSeedOption[] {
    return [
      {
        id: "berry",
        label: "Berry 기본",
        description: "HentaiChan 기본 Material 3 베리 톤",
        swatchLight: "#6750A4",
        swatchDark: "#D0BCFF",
      },
      {
        id: "ochre",
        label: "Ochre 로즈",
        description: "차분한 로즈 오커 보조 팔레트",
        swatchLight: "#7D5260",
        swatchDark: "#EFB8C8",
      },
      {
        id: "sage",
        label: "Sage 그린",
        description: "눈이 편안한 세이지 그린 팔레트",
        swatchLight: "#386A20",
        swatchDark: "#9CD67D",
      },
    ];
  }

  getThemeModeOptions(): readonly ThemeModeOption[] {
    return [
      { id: "light", label: "라이트" },
      { id: "dark", label: "다크" },
      { id: "amoled", label: "AMOLED" },
    ];
  }
}
