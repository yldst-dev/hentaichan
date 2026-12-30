import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { ChevronDown, Download } from "lucide-react";
import type { PlatformRelease } from "../../../domain/entities/appRelease";
import {
  toSpringTransition,
  useMotionScheme,
} from "../../context/MotionSchemeContext";

interface ExpressiveSplitButtonProps {
  readonly primaryLabel: string;
  readonly primaryHref: string;
  readonly platforms: readonly PlatformRelease[];
}

export function ExpressiveSplitButton({
  primaryLabel,
  primaryHref,
  platforms,
}: ExpressiveSplitButtonProps) {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const motionScheme = useMotionScheme();
  const fastSpring = toSpringTransition(motionScheme.fastSpatial);
  const menuSpring = toSpringTransition(motionScheme.defaultSpatial);

  useEffect(() => {
    if (!open) {
      return;
    }
    const onPointerDown = (event: MouseEvent) => {
      if (
        containerRef.current &&
        !containerRef.current.contains(event.target as Node)
      ) {
        setOpen(false);
      }
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setOpen(false);
      }
    };
    window.addEventListener("mousedown", onPointerDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("mousedown", onPointerDown);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [open]);

  return (
    <div ref={containerRef} className="relative inline-flex items-center">
      <div className="inline-flex items-center gap-[2px]">
        <motion.a
          href={primaryHref}
          target="_blank"
          rel="noreferrer"
          initial={false}
          animate={{
            borderTopLeftRadius: 28,
            borderBottomLeftRadius: 28,
            borderTopRightRadius: 6,
            borderBottomRightRadius: 6,
          }}
          whileTap={{
            borderTopLeftRadius: 14,
            borderBottomLeftRadius: 14,
            borderTopRightRadius: 6,
            borderBottomRightRadius: 6,
          }}
          transition={fastSpring}
          className="m3-state-layer body-copy inline-flex min-h-14 items-center gap-2.5 bg-[var(--md-primary)] px-7 py-3.5 font-semibold text-[var(--md-on-primary)] transition-colors duration-200"
        >
          <Download className="h-5 w-5" aria-hidden="true" />
          <span>{primaryLabel}</span>
        </motion.a>

        <motion.button
          type="button"
          onClick={() => setOpen((current) => !current)}
          aria-expanded={open}
          aria-haspopup="menu"
          aria-label="다른 운영체제 설치 파일 선택"
          initial={false}
          animate={{
            borderTopLeftRadius: open ? 28 : 6,
            borderBottomLeftRadius: open ? 28 : 6,
            borderTopRightRadius: 28,
            borderBottomRightRadius: 28,
          }}
          whileTap={{
            borderTopLeftRadius: 12,
            borderBottomLeftRadius: 12,
            borderTopRightRadius: 14,
            borderBottomRightRadius: 14,
          }}
          transition={fastSpring}
          className="m3-state-layer inline-flex min-h-14 min-w-13 items-center justify-center bg-[var(--md-primary)] px-4 text-[var(--md-on-primary)] cursor-pointer transition-colors duration-200"
        >
          <motion.span
            initial={false}
            animate={{ rotate: open ? 180 : 0 }}
            transition={fastSpring}
            className="inline-flex items-center justify-center"
          >
            <ChevronDown className="h-5 w-5" aria-hidden="true" />
          </motion.span>
        </motion.button>
      </div>

      <AnimatePresence>
        {open && (
          <motion.div
            role="menu"
            initial={{ opacity: 0, y: -6, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -4, scale: 0.97 }}
            transition={menuSpring}
            style={{ transformOrigin: "top right" }}
            className="absolute right-0 top-[calc(100%+8px)] z-30 w-72 overflow-hidden rounded-[24px] border border-[var(--md-outline-variant)]/75 bg-[var(--md-surface-container)] p-2 text-left"
          >
            {platforms.map((platform) => (
              <a
                key={platform.id}
                role="menuitem"
                href={platform.downloadUrl}
                target="_blank"
                rel="noreferrer"
                onClick={() => setOpen(false)}
                className="m3-state-layer flex min-h-13 items-center justify-between gap-3 rounded-[16px] px-4 py-2.5 text-[var(--md-on-surface)] transition-colors duration-150"
              >
                <div>
                  <p className="body-copy font-semibold text-[var(--md-on-surface)]">
                    {platform.name} {platform.packageFormat}
                  </p>
                  <p className="small-copy metric-figure text-[var(--md-on-surface-variant)]">
                    {platform.requirement}
                  </p>
                </div>
                <Download
                  className="h-4 w-4 shrink-0 text-[var(--md-primary)]"
                  aria-hidden="true"
                />
              </a>
            ))}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
