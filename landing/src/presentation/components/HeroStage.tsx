import { useRef } from "react";
import { motion, useScroll, useTransform } from "framer-motion";
import type {
  AppReleaseInfo,
  PlatformRelease,
} from "../../domain/entities/appRelease";
import type { HeroContent } from "../../domain/entities/featureShowcase";
import {
  toSpringTransition,
  useMotionScheme,
} from "../context/MotionSchemeContext";
import { ExpressiveSplitButton } from "./m3/ExpressiveSplitButton";

interface HeroStageProps {
  readonly hero: HeroContent;
  readonly release: AppReleaseInfo;
  readonly recommendedRelease: PlatformRelease;
}

export function HeroStage({
  hero,
  release,
  recommendedRelease,
}: HeroStageProps) {
  const stageRef = useRef<HTMLDivElement>(null);
  const motionScheme = useMotionScheme();
  const slowSpatial = toSpringTransition(motionScheme.slowSpatial);
  const defaultEffects = toSpringTransition(motionScheme.defaultEffects);

  const { scrollYProgress } = useScroll({
    target: stageRef,
    offset: ["start end", "end start"],
  });
  const imageOffsetY = useTransform(scrollYProgress, [0, 1], [-8, 10]);

  return (
    <section
      id="top"
      className="flex min-h-[100svh] flex-col items-center justify-center bg-[var(--md-surface)] px-5 pb-10 pt-24 sm:px-8 sm:pb-12 sm:pt-24"
    >
      <div className="mx-auto flex w-full max-w-5xl flex-col items-center text-center">
        <motion.div
          ref={stageRef}
          initial={{ opacity: 0, y: 18, scale: 0.97 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          transition={{
            y: slowSpatial,
            scale: slowSpatial,
            opacity: defaultEffects,
          }}
          className="w-[min(100%,520px,calc(33svh*16/9))] overflow-hidden rounded-[28px] border border-[var(--md-outline-variant)]/55 bg-[#EFEBF2] sm:rounded-[32px]"
        >
          <div className="aspect-[16/9] w-full overflow-hidden">
            <motion.img
              src={hero.imagePath}
              alt={hero.imageAlt}
              style={{ y: imageOffsetY }}
              className="h-[104%] w-full object-cover object-center"
            />
          </div>
        </motion.div>

        <div className="mt-7 max-w-3xl sm:mt-8">
          <motion.h1
            initial={{ opacity: 0, y: 20 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              y: { ...slowSpatial, delay: 0.06 },
              opacity: { ...defaultEffects, delay: 0.06 },
            }}
            className="hero-display text-[var(--md-on-surface)]"
          >
            {hero.headline}
          </motion.h1>

          <motion.p
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              y: { ...slowSpatial, delay: 0.1 },
              opacity: { ...defaultEffects, delay: 0.1 },
            }}
            className="body-copy mx-auto mt-4 max-w-xl text-[var(--md-on-surface-variant)]"
          >
            {hero.subtitle}
          </motion.p>

          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              y: { ...slowSpatial, delay: 0.14 },
              opacity: { ...defaultEffects, delay: 0.14 },
            }}
            className="mt-7 flex justify-center"
          >
            <ExpressiveSplitButton
              primaryLabel={`${recommendedRelease.name} ${recommendedRelease.packageFormat} 내려받기`}
              primaryHref={recommendedRelease.downloadUrl}
              platforms={release.platforms}
            />
          </motion.div>
        </div>
      </div>
    </section>
  );
}
