import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Check, Download, Keyboard } from "lucide-react";
import type {
  AppReleaseInfo,
  PlatformId,
  PlatformRelease,
} from "../../domain/entities/appRelease";

interface PlatformExperienceSectionProps {
  readonly release: AppReleaseInfo;
  readonly recommendedRelease: PlatformRelease;
  readonly onOpenShortcuts: () => void;
}

export function PlatformExperienceSection({
  release,
  recommendedRelease,
  onOpenShortcuts,
}: PlatformExperienceSectionProps) {
  const [selectedPlatformId, setSelectedPlatformId] = useState<PlatformId>(
    recommendedRelease.id,
  );

  const activePlatform =
    release.platforms.find((item) => item.id === selectedPlatformId) ??
    recommendedRelease;

  const isDesktopPlatform =
    activePlatform.id === "macos" || activePlatform.id === "windows";

  return (
    <section id="platforms" className="px-5 py-20 sm:px-8 sm:py-28">
      <div className="mx-auto max-w-6xl">
        <div className="flex flex-col gap-8 lg:flex-row lg:items-end lg:justify-between">
          <div className="max-w-2xl">
            <h2 className="section-heading font-bold text-[var(--md-on-surface)]">
              모바일과 데스크톱 어디서나 자연스럽게
            </h2>
            <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
              각 운영체제의 창 구조, 그래픽 가속, 키 저장소를 그대로 활용해 네이티브 앱처럼 동작합니다.
            </p>
          </div>

          <div
            role="tablist"
            aria-label="지원 운영체제 선택"
            className="inline-flex flex-wrap items-center gap-1.5 rounded-full border border-[var(--md-outline-variant)]/60 bg-[var(--md-surface-container-high)] p-2"
          >
            {release.platforms.map((platform) => {
              const isSelected = platform.id === activePlatform.id;
              return (
                <button
                  key={platform.id}
                  type="button"
                  role="tab"
                  aria-selected={isSelected}
                  onClick={() => setSelectedPlatformId(platform.id)}
                  className={`body-copy relative inline-flex min-h-12 items-center justify-center rounded-full px-6 py-3 font-medium transition-colors duration-200 ${
                    isSelected
                      ? "text-[var(--md-on-primary)]"
                      : "text-[var(--md-on-surface-variant)] hover:text-[var(--md-on-surface)]"
                  }`}
                >
                  {isSelected && (
                    <motion.span
                      layoutId="activePlatformTab"
                      transition={{ type: "spring", stiffness: 420, damping: 32 }}
                      className="absolute inset-0 rounded-full bg-[var(--md-primary)]"
                    />
                  )}
                  <span className="relative z-10">{platform.name}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="mt-10 overflow-hidden rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)]">
          <div className="aspect-[16/9] max-h-[460px] w-full overflow-hidden border-b border-[var(--md-outline-variant)]/45 bg-[#EFEBF2]">
            <img
              src="/images/hentaichan/platform-ecosystem.jpg"
              alt="스마트폰과 노트북, 데스크톱 디스플레이가 하나의 보라색 코어 라인으로 이어진 스튜디오 장면"
              className="h-full w-full object-cover object-center"
            />
          </div>

          <div className="p-6 sm:p-10">
            <AnimatePresence mode="wait">
              <motion.div
                key={activePlatform.id}
                initial={{ opacity: 0, y: 10 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -8 }}
                transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
                className="grid grid-cols-1 gap-8 lg:grid-cols-12 lg:gap-12"
              >
                <div className="lg:col-span-6">
                  <p className="small-copy metric-figure font-semibold text-[var(--md-primary)]">
                    {activePlatform.requirement}
                  </p>
                  <h3 className="section-heading mt-2 font-bold text-[var(--md-on-surface)]">
                    {activePlatform.headline}
                  </h3>
                  <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
                    {activePlatform.summary}
                  </p>
                  <p className="small-copy mt-5 text-[var(--md-on-surface-variant)]">
                    {activePlatform.installNote}
                  </p>
                </div>

                <div className="flex flex-col justify-between gap-8 lg:col-span-6">
                  <ul className="space-y-3.5">
                    {activePlatform.highlights.map((highlight) => (
                      <li
                        key={highlight}
                        className="body-copy flex items-start gap-3 text-[var(--md-on-surface)]"
                      >
                        <Check
                          className="mt-1 h-4 w-4 shrink-0 text-[var(--md-primary)]"
                          aria-hidden="true"
                        />
                        <span>{highlight}</span>
                      </li>
                    ))}
                  </ul>

                  <div className="flex flex-wrap items-center gap-4 border-t border-[var(--md-outline-variant)]/50 pt-6">
                    <a
                      href={activePlatform.downloadUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="body-copy inline-flex min-h-12 items-center gap-2.5 rounded-full bg-[var(--md-primary)] px-7 py-3 font-semibold text-[var(--md-on-primary)] transition-opacity duration-200 hover:opacity-90"
                    >
                      <Download className="h-4 w-4" aria-hidden="true" />
                      <span>
                        {activePlatform.name}용 {activePlatform.packageFormat} 내려받기
                      </span>
                    </a>

                    {isDesktopPlatform && (
                      <button
                        type="button"
                        onClick={onOpenShortcuts}
                        className="body-copy inline-flex min-h-12 items-center gap-2 rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-lowest)] px-6 py-3 font-medium text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container-high)]"
                      >
                        <Keyboard className="h-4 w-4 text-[var(--md-primary)]" aria-hidden="true" />
                        <span>단축키 안내 보기</span>
                      </button>
                    )}
                  </div>
                </div>
              </motion.div>
            </AnimatePresence>
          </div>
        </div>
      </div>
    </section>
  );
}
