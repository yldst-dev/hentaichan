import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  Compass,
  Languages,
  Plus,
  ShieldCheck,
} from "lucide-react";
import type { FeatureId, FeatureModule } from "../../domain/entities/featureShowcase";
import {
  toSpringTransition,
  useMotionScheme,
} from "../context/MotionSchemeContext";
import { ExpressiveButton } from "./m3/ExpressiveButton";
import { ExpressiveConnectedGroup } from "./m3/ExpressiveConnectedGroup";
import { ExpressiveShapeMorph } from "./m3/ExpressiveShapeMorph";

interface FeatureShowcaseSectionProps {
  readonly features: readonly FeatureModule[];
  readonly onOpenDetail: (feature: FeatureModule) => void;
}

function renderFeatureIcon(id: FeatureId) {
  switch (id) {
    case "viewer":
      return <BookOpen className="h-5 w-5" aria-hidden="true" />;
    case "translation":
      return <Languages className="h-5 w-5" aria-hidden="true" />;
    case "network":
      return <Compass className="h-5 w-5" aria-hidden="true" />;
    case "library":
      return <ShieldCheck className="h-5 w-5" aria-hidden="true" />;
  }
}

export function FeatureShowcaseSection({
  features,
  onOpenDetail,
}: FeatureShowcaseSectionProps) {
  const [activeIndex, setActiveIndex] = useState(0);
  const motionScheme = useMotionScheme();
  const spatialSpring = toSpringTransition(motionScheme.defaultSpatial);
  const fastSpring = toSpringTransition(motionScheme.fastSpatial);
  const effectsSpring = toSpringTransition(motionScheme.defaultEffects);

  const activeFeature = features[activeIndex];
  const groupItems = features.map((feature) => ({
    id: feature.id,
    label: feature.tabLabel,
  }));

  const handleSelectId = (id: FeatureId) => {
    const found = features.findIndex((item) => item.id === id);
    if (found !== -1) {
      setActiveIndex(found);
    }
  };

  const handleStep = (delta: number) => {
    setActiveIndex((current) => (current + delta + features.length) % features.length);
  };

  return (
    <section id="features" className="scroll-mt-20 px-5 py-16 sm:px-8 sm:py-24">
      <div className="mx-auto max-w-6xl">
        <div className="flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
          <h2 className="section-heading text-[var(--md-on-surface)]">
            읽고 번역하고 보관까지
          </h2>

          <ExpressiveConnectedGroup
            items={groupItems}
            selectedId={activeFeature.id}
            onSelect={handleSelectId}
            ariaLabel="핵심 기능 선택"
            role="tablist"
            emphasis="filled"
            responsiveGrid
          />
        </div>

        <div className="mt-8 grid grid-cols-1 items-stretch gap-8 rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)] p-6 sm:p-10 lg:grid-cols-12 lg:gap-12">
          <div className="lg:col-span-8">
            <div className="expressive-media-frame overflow-hidden border border-[var(--md-outline-variant)]/45 bg-[#EFEBF2]">
              <div className="aspect-[16/9] w-full overflow-hidden">
                <AnimatePresence mode="wait">
                  <motion.img
                    key={activeFeature.id}
                    src={activeFeature.imagePath}
                    alt={activeFeature.imageAlt}
                    initial={{ opacity: 0, scale: 1.03 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={{ opacity: 0 }}
                    transition={{ scale: spatialSpring, opacity: effectsSpring }}
                    className="h-full w-full object-cover object-center"
                  />
                </AnimatePresence>
              </div>
            </div>
          </div>

          <div className="flex min-h-[260px] flex-col lg:col-span-4 lg:min-h-0">
            <div className="mb-6">
              <ExpressiveShapeMorph
                shape={activeFeature.expressiveShape}
                size={56}
                colorVar="var(--md-tertiary-container)"
                textColorVar="var(--md-on-tertiary-container)"
              >
                {renderFeatureIcon(activeFeature.id)}
              </ExpressiveShapeMorph>
            </div>

            <div className="flex-1">
              <AnimatePresence mode="wait">
                <motion.div
                  key={activeFeature.id}
                  initial={{ opacity: 0, y: 10 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -8 }}
                  transition={{ y: spatialSpring, opacity: effectsSpring }}
                >
                  <h3 className="section-heading text-[var(--md-on-surface)]">
                    {activeFeature.headline}
                  </h3>
                  <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
                    {activeFeature.summary}
                  </p>
                </motion.div>
              </AnimatePresence>
            </div>

            <div className="mt-auto flex flex-wrap items-center justify-between gap-4 pt-8">
              <ExpressiveButton
                variant="tonal"
                size="md"
                onClick={() => onOpenDetail(activeFeature)}
              >
                <Plus className="h-4 w-4" aria-hidden="true" />
                <span>자세히 보기</span>
              </ExpressiveButton>

              <div className="flex items-center gap-2">
                <span className="small-copy ratio-figure mr-1 inline-flex items-baseline gap-0.5 font-semibold text-[var(--md-on-surface-variant)]">
                  <span className="text-[var(--md-on-surface)]">{activeIndex + 1}</span>
                  <span className="opacity-45">/</span>
                  <span>{features.length}</span>
                </span>
                <motion.button
                  type="button"
                  onClick={() => handleStep(-1)}
                  aria-label="이전 기능"
                  initial={false}
                  animate={{ borderRadius: 22 }}
                  whileTap={{ borderRadius: 12 }}
                  transition={fastSpring}
                  className="m3-state-layer inline-flex min-h-11 min-w-11 items-center justify-center bg-[var(--md-surface-container-highest)] text-[var(--md-on-surface)] cursor-pointer transition-colors duration-200"
                >
                  <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                </motion.button>
                <motion.button
                  type="button"
                  onClick={() => handleStep(1)}
                  aria-label="다음 기능"
                  initial={false}
                  animate={{ borderRadius: 22 }}
                  whileTap={{ borderRadius: 12 }}
                  transition={fastSpring}
                  className="m3-state-layer inline-flex min-h-11 min-w-11 items-center justify-center bg-[var(--md-surface-container-highest)] text-[var(--md-on-surface)] cursor-pointer transition-colors duration-200"
                >
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </motion.button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
