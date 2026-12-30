import { useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Keyboard, Laptop, Monitor, Smartphone } from "lucide-react";
import type {
  AppReleaseInfo,
  PlatformId,
  PlatformRelease,
} from "../../domain/entities/appRelease";
import {
  toSpringTransition,
  useMotionScheme,
} from "../context/MotionSchemeContext";
import { ExpressiveButton } from "./m3/ExpressiveButton";
import { ExpressiveConnectedGroup } from "./m3/ExpressiveConnectedGroup";

interface PlatformExperienceSectionProps {
  readonly release: AppReleaseInfo;
  readonly recommendedRelease: PlatformRelease;
  readonly onOpenShortcuts: () => void;
}

function renderPlatformIcon(id: PlatformId) {
  if (id === "android") {
    return <Smartphone className="h-4 w-4 shrink-0" aria-hidden="true" />;
  }
  if (id === "macos") {
    return <Laptop className="h-4 w-4 shrink-0" aria-hidden="true" />;
  }
  return <Monitor className="h-4 w-4 shrink-0" aria-hidden="true" />;
}

export function PlatformExperienceSection({
  release,
  recommendedRelease,
  onOpenShortcuts,
}: PlatformExperienceSectionProps) {
  const [selectedPlatformId, setSelectedPlatformId] = useState<PlatformId>(
    recommendedRelease.id,
  );
  const motionScheme = useMotionScheme();
  const spatialSpring = toSpringTransition(motionScheme.defaultSpatial);
  const fastSpring = toSpringTransition(motionScheme.fastSpatial);
  const effectsSpring = toSpringTransition(motionScheme.defaultEffects);
  const fastEffects = toSpringTransition(motionScheme.fastEffects);

  const activePlatform =
    release.platforms.find((item) => item.id === selectedPlatformId) ??
    recommendedRelease;

  const isDesktopPlatform =
    activePlatform.id === "macos" || activePlatform.id === "windows";

  const platformItems = release.platforms.map((platform) => ({
    id: platform.id,
    label: platform.name,
  }));

  return (
    <section id="platforms" className="scroll-mt-20 px-5 py-16 sm:px-8 sm:py-24">
      <div className="mx-auto max-w-6xl">
        <div className="flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
          <h2 className="section-heading text-[var(--md-on-surface)]">
            어디서나 같은 경험
          </h2>

          <ExpressiveConnectedGroup
            items={platformItems}
            selectedId={activePlatform.id}
            onSelect={setSelectedPlatformId}
            ariaLabel="지원 운영체제 선택"
            role="tablist"
            emphasis="filled"
          />
        </div>

        <div className="mt-8 overflow-hidden rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)]">
          <div className="aspect-[16/9] max-h-[460px] w-full overflow-hidden border-b border-[var(--md-outline-variant)]/45 bg-[#EFEBF2]">
            <img
              src="/images/hentaichan/platform-ecosystem.jpg"
              alt="스마트폰과 노트북, 데스크톱 디스플레이가 하나의 코어 라인으로 이어진 스튜디오 장면"
              className="h-full w-full object-cover object-center"
            />
          </div>

          <div className="flex flex-col items-start justify-between gap-6 p-6 sm:p-10 lg:flex-row lg:items-center">
            <div className="min-h-[64px] max-w-xl">
              <AnimatePresence mode="wait">
                <motion.div
                  key={activePlatform.id}
                  initial={{ opacity: 0, y: 10 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -8 }}
                  transition={{ y: spatialSpring, opacity: effectsSpring }}
                >
                  <p className="small-copy metric-figure font-semibold text-[var(--md-primary)]">
                    {activePlatform.requirement}
                  </p>
                  <h3 className="section-heading mt-1.5 text-[var(--md-on-surface)]">
                    {activePlatform.headline}
                  </h3>
                </motion.div>
              </AnimatePresence>
            </div>

            <div className="flex shrink-0 items-center">
              <motion.div layout="position" transition={spatialSpring}>
                <ExpressiveButton
                  variant="filled"
                  size="md"
                  href={activePlatform.downloadUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="whitespace-nowrap"
                >
                  <AnimatePresence mode="wait" initial={false}>
                    <motion.span
                      key={activePlatform.id}
                      initial={{ opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, y: -6 }}
                      transition={{ y: fastSpring, opacity: fastEffects }}
                      className="inline-flex items-center gap-2.5"
                    >
                      {renderPlatformIcon(activePlatform.id)}
                      <span>
                        {activePlatform.name} {activePlatform.packageFormat} 내려받기
                      </span>
                    </motion.span>
                  </AnimatePresence>
                </ExpressiveButton>
              </motion.div>

              <AnimatePresence initial={false}>
                {isDesktopPlatform && (
                  <motion.div
                    key="desktop-shortcuts-action"
                    initial={{ opacity: 0, width: 0, marginLeft: 0, scale: 0.88 }}
                    animate={{ opacity: 1, width: "auto", marginLeft: 12, scale: 1 }}
                    exit={{ opacity: 0, width: 0, marginLeft: 0, scale: 0.88 }}
                    transition={{
                      width: spatialSpring,
                      marginLeft: spatialSpring,
                      scale: spatialSpring,
                      opacity: effectsSpring,
                    }}
                    style={{ transformOrigin: "right center" }}
                    className="overflow-hidden"
                  >
                    <ExpressiveButton
                      variant="outlined"
                      size="md"
                      onClick={onOpenShortcuts}
                      className="whitespace-nowrap"
                    >
                      <Keyboard
                        className="h-4 w-4 shrink-0 text-[var(--md-primary)]"
                        aria-hidden="true"
                      />
                      <span>단축키</span>
                    </ExpressiveButton>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
