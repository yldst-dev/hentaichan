import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { ArrowLeft, ArrowRight, Check, Plus } from "lucide-react";
import type { FeatureModule } from "../../domain/entities/featureShowcase";

interface FeatureShowcaseSectionProps {
  readonly features: readonly FeatureModule[];
  readonly onOpenDetail: (feature: FeatureModule) => void;
}

export function FeatureShowcaseSection({
  features,
  onOpenDetail,
}: FeatureShowcaseSectionProps) {
  const [activeIndex, setActiveIndex] = useState(0);
  const activeFeature = features[activeIndex];

  const handleStep = (delta: number) => {
    setActiveIndex((current) => (current + delta + features.length) % features.length);
  };

  return (
    <section id="features" className="px-5 py-20 sm:px-8 sm:py-28">
      <div className="mx-auto max-w-6xl">
        <div className="flex flex-col gap-8 lg:flex-row lg:items-end lg:justify-between">
          <div className="max-w-2xl">
            <h2 className="section-heading font-bold text-[var(--md-on-surface)]">
              읽기부터 번역과 보관까지 한 번에
            </h2>
            <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
              만화를 찾고 읽고 번역해 안전하게 보관하는 모든 과정을 군더더기 없이 다듬었습니다.
            </p>
          </div>

          <div
            role="tablist"
            aria-label="핵심 기능 영역"
            className="inline-flex flex-wrap items-center gap-1.5 rounded-full border border-[var(--md-outline-variant)]/60 bg-[var(--md-surface-container-high)] p-2"
          >
            {features.map((feature, index) => {
              const isSelected = index === activeIndex;
              return (
                <button
                  key={feature.id}
                  type="button"
                  role="tab"
                  aria-selected={isSelected}
                  onClick={() => setActiveIndex(index)}
                  className={`body-copy relative inline-flex min-h-12 items-center justify-center rounded-full px-6 py-3 font-medium transition-colors duration-200 ${
                    isSelected
                      ? "text-[var(--md-on-primary)]"
                      : "text-[var(--md-on-surface-variant)] hover:text-[var(--md-on-surface)]"
                  }`}
                >
                  {isSelected && (
                    <motion.span
                      layoutId="activeFeatureTab"
                      transition={{ type: "spring", stiffness: 420, damping: 32 }}
                      className="absolute inset-0 rounded-full bg-[var(--md-primary)]"
                    />
                  )}
                  <span className="relative z-10">{feature.tabLabel}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="mt-10 grid grid-cols-1 items-center gap-8 rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)] p-6 sm:p-10 lg:grid-cols-12 lg:gap-12">
          <div className="lg:col-span-7">
            <div className="expressive-media-frame overflow-hidden border border-[var(--md-outline-variant)]/45 bg-[#EFEBF2]">
              <div className="aspect-[16/9] w-full overflow-hidden">
                <AnimatePresence mode="wait">
                  <motion.img
                    key={activeFeature.id}
                    src={activeFeature.imagePath}
                    alt={activeFeature.imageAlt}
                    initial={{ opacity: 0, scale: 1.015 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
                    className="h-full w-full object-cover object-center"
                  />
                </AnimatePresence>
              </div>
            </div>
          </div>

          <div className="flex flex-col justify-between lg:col-span-5">
            <AnimatePresence mode="wait">
              <motion.div
                key={activeFeature.id}
                initial={{ opacity: 0, y: 10 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -8 }}
                transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
              >
                <h3 className="section-heading font-bold text-[var(--md-on-surface)]">
                  {activeFeature.headline}
                </h3>
                <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
                  {activeFeature.summary}
                </p>

                <ul className="mt-6 space-y-3 border-t border-[var(--md-outline-variant)]/50 pt-6">
                  {activeFeature.keyPoints.map((point) => (
                    <li
                      key={point}
                      className="body-copy flex items-start gap-3 text-[var(--md-on-surface)]"
                    >
                      <Check
                        className="mt-1 h-4 w-4 shrink-0 text-[var(--md-primary)]"
                        aria-hidden="true"
                      />
                      <span>{point}</span>
                    </li>
                  ))}
                </ul>

                <div className="mt-8 flex flex-wrap items-center justify-between gap-4">
                  <button
                    type="button"
                    onClick={() => onOpenDetail(activeFeature)}
                    className="body-copy inline-flex min-h-12 items-center gap-2 rounded-full bg-[var(--md-primary-container)] px-6 py-3 font-semibold text-[var(--md-on-primary-container)] transition-opacity duration-200 hover:opacity-85"
                  >
                    <Plus className="h-4 w-4" aria-hidden="true" />
                    <span>세부 기능 보기</span>
                  </button>

                  <div className="flex items-center gap-2">
                    <span className="small-copy metric-figure mr-2 font-medium text-[var(--md-on-surface-variant)]">
                      {activeIndex + 1}/{features.length}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleStep(-1)}
                      aria-label="이전 기능 보기"
                      className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-lowest)] text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container-high)]"
                    >
                      <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleStep(1)}
                      aria-label="다음 기능 보기"
                      className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-lowest)] text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container-high)]"
                    >
                      <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </button>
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
