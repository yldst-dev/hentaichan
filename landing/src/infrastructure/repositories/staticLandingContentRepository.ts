import type { LandingContent } from "../../domain/entities/featureShowcase";
import type { LandingContentRepository } from "../../domain/repositories/landingContentRepository";

const REPO_URL = "https://github.com/yldst-dev/hentaichan";
const RELEASE_TAG = "v1.6.0";
const RELEASE_DOWNLOAD_BASE = `${REPO_URL}/releases/download/${RELEASE_TAG}`;

export class StaticLandingContentRepository implements LandingContentRepository {
  getLandingContent(): LandingContent {
    return {
      hero: {
        headline: "하나의 앱으로 완성한 만화 감상",
        subtitle: "Android, macOS, Windows에서 같은 속도와 편안함",
        imagePath: "/images/hentaichan/hero-stage.jpg",
        imageAlt:
          "열린 도자기 책과 폴더블 스마트폰, 데스크톱 디스플레이가 놓인 입체 스튜디오 장면",
      },
      features: [
        {
          id: "viewer",
          tabLabel: "뷰어",
          expressiveShape: "clover4Leaf",
          headline: "어디서나 부드러운 읽기",
          summary: "양면 보기, 세로 스크롤, 여백 자르기까지 자연스럽게 이어집니다.",
          imagePath: "/images/hentaichan/feature-viewer.jpg",
          imageAlt: "양면으로 펼쳐진 도자기 페이지와 회전 다이얼, 유리 확대경 장면",
          specs: [
            {
              title: "4가지 읽기 방식",
              detail: "우에서 좌, 좌에서 우, 세로 스크롤, 표지 오프셋 양면 보기를 지원합니다.",
            },
            {
              title: "화면 보정과 폴더블 대응",
              detail: "여백 자동 자르기, EXIF 방향 보정, 폴더블 2패널과 120Hz 이상 스크롤을 제공합니다.",
            },
            {
              title: "빠른 캡처와 공유",
              detail: "보고 있는 페이지의 여백을 제거해 바로 복사하거나 저장하고 공유할 수 있습니다.",
            },
          ],
        },
        {
          id: "translation",
          tabLabel: "번역",
          expressiveShape: "softBurst",
          headline: "말풍선 위 바로 번역",
          summary: "대사를 자동으로 찾아 원문 위에 자연스럽게 번역문을 얹어줍니다.",
          imagePath: "/images/hentaichan/feature-translation.jpg",
          imageAlt: "투명 유리 말풍선 세 개와 연산 블록이 놓인 스튜디오 장면",
          specs: [
            {
              title: "자동 말풍선 감지와 글자 인식",
              detail: "말풍선 위치를 찾아 대사를 추출하고 타원형 마스크로 깔끔하게 덮어씁니다.",
            },
            {
              title: "로컬 모델과 외부 API 선택",
              detail: "기기 내 모델부터 OpenAI Codex, OpenRouter까지 원하는 엔진을 고를 수 있습니다.",
            },
            {
              title: "개별 편집과 CBZ 저장",
              detail: "말풍선별로 대사를 고치거나 다시 번역하고 번역본을 CBZ로 내보낼 수 있습니다.",
            },
          ],
        },
        {
          id: "network",
          tabLabel: "탐색",
          expressiveShape: "cookie9Sided",
          headline: "우회 설정 없이 바로 열기",
          summary: "내장 DoH와 SNI 우회, 오프라인 한글 태그 사전으로 막힘없이 찾습니다.",
          imagePath: "/images/hentaichan/feature-network.jpg",
          imageAlt: "반투명 유리 고리를 통과하는 알루미늄 경로 조형물",
          specs: [
            {
              title: "내장 네트워크 우회",
              detail: "별도 VPN 없이 DoH, SNI 분할 우회, HTTP 및 SOCKS5 프록시를 바로 씁니다.",
            },
            {
              title: "오프라인 한글 태그 검색",
              detail: "한국어 태그 자동완성과 포함 제외 필터, 검색 프리셋을 제공합니다.",
            },
            {
              title: "3가지 목록 보기",
              detail: "카드, 표지, 라인 보기와 5단계 썸네일 크기를 즉시 전환합니다.",
            },
          ],
        },
        {
          id: "library",
          tabLabel: "서재",
          expressiveShape: "arch",
          headline: "안전하게 보관하고 이어보기",
          summary: "오프라인 저장, WebDAV 동기화, 기기 암호화로 서재를 지켜줍니다.",
          imagePath: "/images/hentaichan/feature-library.jpg",
          imageAlt: "도자기 아카이브 폴더 세 개와 잠금 큐브, 유리 구름 조형물",
          specs: [
            {
              title: "폴더 북마크와 오프라인 저장",
              detail: "폴더별 정리, 백그라운드 다운로드, 5초 삭제 되돌리기를 지원합니다.",
            },
            {
              title: "동기화와 외부 목록 가져오기",
              detail: "WebDAV 양방향 동기화, AES-256 백업, 다른 앱 북마크와 CBZ 가져오기를 지원합니다.",
            },
            {
              title: "잠금과 프라이버시",
              detail: "OS 키 저장소 암호화, PIN 잠금, Android 생체 인증과 계산기 위장을 제공합니다.",
            },
          ],
        },
      ],
      shortcuts: [
        {
          category: "화면 전환",
          keys: ["Cmd/Ctrl", "1", "2", "3"],
          action: "탐색, 라이브러리, 설정 이동",
        },
        {
          category: "검색과 필터",
          keys: ["Cmd/Ctrl", "F", "/", "K"],
          action: "검색창 이동 및 필터 열기",
        },
        {
          category: "새로고침",
          keys: ["Cmd/Ctrl", "R", "Z"],
          action: "목록 새로고침 및 삭제 되돌리기",
        },
        {
          category: "페이지 이동",
          keys: ["←", "→", "A", "D", "Space"],
          action: "이전 및 다음 페이지",
        },
        {
          category: "스크롤",
          keys: ["↑", "↓", "W", "S", "Home", "End"],
          action: "세로 이동 및 처음과 끝 이동",
        },
        {
          category: "읽기 방식",
          keys: ["1", "2", "3", "4"],
          action: "우에서 좌, 좌에서 우, 세로, 양면",
        },
        {
          category: "확대",
          keys: ["+", "-", "0"],
          action: "확대, 축소, 기본 배율",
        },
        {
          category: "번역과 표시",
          keys: ["T", "O", "B", "G", "U", "F"],
          action: "번역, 원본, 북마크, 설정, 자동 스크롤, 전체 화면",
        },
        {
          category: "닫기",
          keys: ["F1", "?", "Esc"],
          action: "단축키 안내 및 닫기",
        },
      ],
      release: {
        appName: "HentaiChan",
        version: RELEASE_TAG,
        releasePageUrl: `${REPO_URL}/releases/latest`,
        repositoryUrl: REPO_URL,
        licenseUrl: `${REPO_URL}/blob/master/LICENSE`,
        platforms: [
          {
            id: "android",
            name: "Android",
            requirement: "Android 8.0 이상",
            packageFormat: "APK",
            fileName: `hentaichan-${RELEASE_TAG}-release.apk`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-release.apk`,
            headline: "배경화면 색을 담는 모바일 앱",
          },
          {
            id: "macos",
            name: "macOS",
            requirement: "macOS 13 이상 Apple Silicon",
            packageFormat: "DMG",
            fileName: `hentaichan-${RELEASE_TAG}-macos-arm64.dmg`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-macos-arm64.dmg`,
            headline: "고주사율에 맞춘 네이티브 macOS 앱",
          },
          {
            id: "windows",
            name: "Windows",
            requirement: "Windows 10 및 11 x64",
            packageFormat: "MSI",
            fileName: `hentaichan-${RELEASE_TAG}-windows-x64.msi`,
            downloadUrl: `${RELEASE_DOWNLOAD_BASE}/hentaichan-${RELEASE_TAG}-windows-x64.msi`,
            headline: "가볍게 설치하는 Windows 앱",
          },
        ],
      },
    };
  }
}
