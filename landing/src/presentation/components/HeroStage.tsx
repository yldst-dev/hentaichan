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
  const imageOffsetY = useTransform(scrollYProgress, [0, 1], [-18, 22]);

  return (
    <section
      id="top"
      className="bg-[var(--md-surface)] px-5 pb-16 pt-24 sm:px-8 sm:pb-24 sm:pt-28"
    >
      <div className="mx-auto max-w-6xl">
        <div className="mx-auto max-w-3xl text-center">
          <motion.h1
            initial={{ opacity: 0, y: 22 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ y: slowSpatial, opacity: defaultEffects }}
            className="hero-display text-[var(--md-on-surface)]"
          >
            {hero.headline}
          </motion.h1>

          <motion.p
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              y: { ...slowSpatial, delay: 0.06 },
              opacity: { ...defaultEffects, delay: 0.06 },
            }}
            className="body-copy mx-auto mt-5 max-w-xl text-[var(--md-on-surface-variant)]"
          >
            {hero.subtitle}
          </motion.p>

          <motion.div
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              y: { ...slowSpatial, delay: 0.12 },
              opacity: { ...defaultEffects, delay: 0.12 },
            }}
            className="mt-8 flex justify-center"
          >
            <ExpressiveSplitButton
              primaryLabel={`${recommendedRelease.name} ${recommendedRelease.packageFormat} 내려받기`}
              primaryHref={recommendedRelease.downloadUrl}
              platforms={release.platforms}
            />
          </motion.div>
        </div>

        <motion.div
          ref={stageRef}
          initial={{ opacity: 0, y: 28, scale: 0.985 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          transition={{
            y: { ...slowSpatial, delay: 0.16 },
            scale: { ...slowSpatial, delay: 0.16 },
            opacity: { ...defaultEffects, delay: 0.16 },
          }}
          className="mt-10 overflow-hidden rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[#EFEBF2] sm:mt-12 sm:rounded-[36px]"
        >
          <div className="aspect-[16/9] w-full overflow-hidden">
            <motion.img
              src={hero.imagePath}
              alt={hero.imageAlt}
              style={{ y: imageOffsetY }}
              className="h-[108%] w-full object-cover object-center"
            />
          </div>
        </motion.div>
      </div>
    </section>
  );
}
