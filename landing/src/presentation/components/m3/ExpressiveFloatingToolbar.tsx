import { motion } from "framer-motion";
import {
  toSpringTransition,
  useMotionScheme,
} from "../../context/MotionSchemeContext";

export interface ToolbarNavItem {
  readonly id: string;
  readonly href: string;
  readonly label: string;
}

interface ExpressiveFloatingToolbarProps {
  readonly items: readonly ToolbarNavItem[];
  readonly activeId: string;
}

export function ExpressiveFloatingToolbar({
  items,
  activeId,
}: ExpressiveFloatingToolbarProps) {
  const motionScheme = useMotionScheme();
  const pillSpring = toSpringTransition(motionScheme.defaultSpatial);

  return (
    <nav
      aria-label="주요 섹션 이동"
      className="hidden items-center gap-1 rounded-full border border-[var(--md-outline-variant)]/65 bg-[var(--md-surface-container)] p-1.5 md:inline-flex"
    >
      {items.map((item) => {
        const isActive = item.id === activeId;
        return (
          <a
            key={item.id}
            href={item.href}
            aria-current={isActive ? "page" : undefined}
            className={`m3-state-layer small-copy relative inline-flex min-h-11 items-center justify-center rounded-full px-5 py-2 font-semibold transition-colors duration-200 ${
              isActive
                ? "text-[var(--md-on-primary-container)]"
                : "text-[var(--md-on-surface-variant)] hover:text-[var(--md-on-surface)]"
            }`}
          >
            {isActive && (
              <motion.span
                layoutId="m3FloatingToolbarIndicator"
                transition={pillSpring}
                className="absolute inset-0 rounded-full bg-[var(--md-primary-container)]"
              />
            )}
            <span className="relative z-10">{item.label}</span>
          </a>
        );
      })}
    </nav>
  );
}
