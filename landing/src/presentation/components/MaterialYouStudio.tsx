import { motion } from "framer-motion";
import type {
  MaterialColorTokens,
  MaterialSeedId,
  MaterialSeedOption,
  ThemeMode,
  ThemeModeOption,
} from "../../domain/entities/themePalette";

interface MaterialYouStudioProps {
  readonly seedOptions: readonly MaterialSeedOption[];
  readonly themeModeOptions: readonly ThemeModeOption[];
  readonly activeSeed: MaterialSeedId;
  readonly activeMode: ThemeMode;
  readonly tokens: MaterialColorTokens;
  readonly onSelectSeed: (seed: MaterialSeedId) => void;
  readonly onSelectMode: (mode: ThemeMode) => void;
}

export function MaterialYouStudio({
  seedOptions,
  themeModeOptions,
  activeSeed,
  activeMode,
  tokens,
  onSelectSeed,
  onSelectMode,
}: MaterialYouStudioProps) {
  const surfaceSteps = [
    { name: "기본 표면", color: tokens.surface, text: tokens.onSurface },
    {
      name: "낮은 컨테이너",
      color: tokens.surfaceContainerLow,
      text: tokens.onSurface,
    },
    {
      name: "표준 컨테이너",
      color: tokens.surfaceContainer,
      text: tokens.onSurface,
    },
    {
      name: "높은 컨테이너",
      color: tokens.surfaceContainerHigh,
      text: tokens.onSurface,
    },
    {
      name: "강조 컨테이너",
      color: tokens.primaryContainer,
      text: tokens.onPrimaryContainer,
    },
    {
      name: "핵심 포인트",
      color: tokens.primary,
      text: tokens.onPrimary,
    },
  ];

  return (
    <section id="theme" className="px-5 py-20 sm:px-8 sm:py-28">
      <div className="mx-auto max-w-6xl">
        <div className="max-w-2xl">
          <h2 className="section-heading font-bold text-[var(--md-on-surface)]">
            그림자 대신 톤으로 구분하는 Material You
          </h2>
          <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
            실제 앱에 담긴 Material 3 Expressive 팔레트와 AMOLED 모드를 이 페이지에서 바로 바꿔보세요.
          </p>
        </div>

        <div className="mt-10 grid grid-cols-1 gap-10 rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)] p-6 sm:p-10 lg:grid-cols-12 lg:gap-12">
          <div className="flex flex-col justify-between gap-8 lg:col-span-6">
            <div>
              <h3 className="body-copy font-semibold text-[var(--md-on-surface)]">
                색상 팔레트 시드
              </h3>
              <p className="small-copy mt-1 text-[var(--md-on-surface-variant)]">
                선택한 시드에 따라 전체 화면의 표면 톤과 강조 색상이 함께 조율됩니다.
              </p>

              <div className="mt-5 flex flex-wrap gap-3">
                {seedOptions.map((option) => {
                  const isActive = option.id === activeSeed;
                  const swatch =
                    activeMode === "light" ? option.swatchLight : option.swatchDark;

                  return (
                    <button
                      key={option.id}
                      type="button"
                      onClick={() => onSelectSeed(option.id)}
                      aria-pressed={isActive}
                      className={`body-copy relative inline-flex min-h-12 items-center gap-3 rounded-full border px-5 py-3 font-medium transition-colors duration-200 ${
                        isActive
                          ? "border-[var(--md-primary)] bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]"
                          : "border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-lowest)] text-[var(--md-on-surface)] hover:bg-[var(--md-surface-container-high)]"
                      }`}
                    >
                      <span
                        className="h-4 w-4 rounded-full border border-black/15"
                        style={{ backgroundColor: swatch }}
                        aria-hidden="true"
                      />
                      <span>{option.label}</span>
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="border-t border-[var(--md-outline-variant)]/50 pt-7">
              <h3 className="body-copy font-semibold text-[var(--md-on-surface)]">
                화면 밝기 모드
              </h3>
              <p className="small-copy mt-1 text-[var(--md-on-surface-variant)]">
                낮에는 부드러운 라이트 톤, 밤에는 순수 블랙 AMOLED로 눈의 피로를 줄입니다.
              </p>

              <div
                role="radiogroup"
                aria-label="화면 밝기 모드 선택"
                className="mt-5 inline-flex flex-wrap items-center gap-1.5 rounded-full border border-[var(--md-outline-variant)]/60 bg-[var(--md-surface-container-high)] p-2"
              >
                {themeModeOptions.map((option) => {
                  const isSelected = option.id === activeMode;
                  return (
                    <button
                      key={option.id}
                      type="button"
                      role="radio"
                      aria-checked={isSelected}
                      onClick={() => onSelectMode(option.id)}
                      className={`body-copy relative inline-flex min-h-12 items-center justify-center rounded-full px-6 py-3 font-medium transition-colors duration-200 ${
                        isSelected
                          ? "text-[var(--md-on-primary)]"
                          : "text-[var(--md-on-surface-variant)] hover:text-[var(--md-on-surface)]"
                      }`}
                    >
                      {isSelected && (
                        <motion.span
                          layoutId="activeThemeMode"
                          transition={{ type: "spring", stiffness: 420, damping: 32 }}
                          className="absolute inset-0 rounded-full bg-[var(--md-primary)]"
                        />
                      )}
                      <span className="relative z-10">{option.label}</span>
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          <div className="flex flex-col justify-between gap-4 lg:col-span-6">
            <div className="overflow-hidden rounded-[28px] border border-[var(--md-outline-variant)]/60">
              {surfaceSteps.map((step, index) => (
                <div
                  key={step.name}
                  style={{ backgroundColor: step.color, color: step.text }}
                  className={`flex items-center justify-between px-6 py-4 transition-colors duration-200 ${
                    index > 0 ? "border-t border-black/5" : ""
                  }`}
                >
                  <span className="body-copy font-medium">{step.name}</span>
                  <span className="small-copy metric-figure font-medium opacity-80">
                    {step.color.toUpperCase()}
                  </span>
                </div>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-4 px-2 pt-2">
              <p className="small-copy text-[var(--md-on-surface-variant)]">
                유기적인 28dp 스퀘어클 곡률과 스프링 모션으로 앱의 손맛을 일관되게 유지합니다.
              </p>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
