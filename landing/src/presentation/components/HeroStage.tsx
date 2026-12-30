import { useRef } from "react";
import { motion, useScroll, useTransform } from "framer-motion";
import { ArrowDownRight } from "lucide-react";
import type { HeroContent } from "../../domain/entities/featureShowcase";

interface HeroStageProps {
  readonly hero: HeroContent;
  readonly version: string;
}

export function HeroStage({ hero, version }: HeroStageProps) {
  const stageRef = useRef<HTMLDivElement>(null);
  const { scrollYProgress } = useScroll({
    target: stageRef,
    offset: ["start end", "end start"],
  });
  const imageOffsetY = useTransform(scrollYProgress, [0, 1], [-18, 22]);

  return (
    <section
      id="top"
      className="bg-[var(--md-surface)] px-5 pb-16 pt-28 sm:px-8 sm:pb-24 sm:pt-32"
    >
      <div className="mx-auto max-w-6xl">
        <div className="mx-auto max-w-4xl text-center">
          <motion.h1
            initial={{ opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
            className="hero-display font-bold text-[var(--md-on-surface)]"
          >
            {hero.headline}
          </motion.h1>

          <motion.p
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, delay: 0.08, ease: [0.22, 1, 0.36, 1] }}
            className="body-copy mx-auto mt-6 max-w-2xl text-[var(--md-on-surface-variant)]"
          >
            {hero.subtitle}
          </motion.p>

          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, delay: 0.14, ease: [0.22, 1, 0.36, 1] }}
            className="mt-8 flex flex-col items-center justify-center gap-3"
          >
            <a
              href="#platforms"
              className="body-copy inline-flex min-h-13 items-center gap-2.5 rounded-full bg-[var(--md-primary)] px-8 py-3.5 font-semibold text-[var(--md-on-primary)] transition-opacity duration-200 hover:opacity-90"
            >
              <span>{hero.primaryCtaLabel}</span>
              <ArrowDownRight className="h-5 w-5" aria-hidden="true" />
            </a>
            <p className="small-copy metric-figure text-[var(--md-on-surface-variant)]">
              최신 정식 버전 {version} Android, macOS, Windows 동시 지원
            </p>
          </motion.div>
        </div>

        <motion.div
          ref={stageRef}
          initial={{ opacity: 0, y: 24 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.65, delay: 0.18, ease: [0.22, 1, 0.36, 1] }}
          className="mt-12 overflow-hidden rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[#EFEBF2] sm:mt-16 sm:rounded-[36px]"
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
