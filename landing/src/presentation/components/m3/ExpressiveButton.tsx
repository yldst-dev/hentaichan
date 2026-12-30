import type { ReactNode } from "react";
import { motion } from "framer-motion";
import {
  toSpringTransition,
  useMotionScheme,
} from "../../context/MotionSchemeContext";

type ButtonVariant = "filled" | "tonal" | "outlined";
type ButtonSize = "md" | "lg";

interface ExpressiveButtonProps {
  readonly variant?: ButtonVariant;
  readonly size?: ButtonSize;
  readonly href?: string;
  readonly target?: string;
  readonly rel?: string;
  readonly onClick?: () => void;
  readonly ariaLabel?: string;
  readonly className?: string;
  readonly children: ReactNode;
}

const VARIANT_STYLES: Record<ButtonVariant, string> = {
  filled: "bg-[var(--md-primary)] text-[var(--md-on-primary)] border border-transparent",
  tonal:
    "bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)] border border-transparent",
  outlined:
    "bg-[var(--md-surface-container-lowest)] text-[var(--md-on-surface)] border border-[var(--md-outline-variant)]",
};

const SIZE_STYLES: Record<ButtonSize, string> = {
  md: "min-h-12 px-6 py-3 body-copy",
  lg: "min-h-14 px-8 py-3.5 body-copy",
};

export function ExpressiveButton({
  variant = "filled",
  size = "md",
  href,
  target,
  rel,
  onClick,
  ariaLabel,
  className = "",
  children,
}: ExpressiveButtonProps) {
  const motionScheme = useMotionScheme();
  const pressTransition = toSpringTransition(motionScheme.fastSpatial);
  const pressedRadius = size === "lg" ? 16 : 12;

  const sharedClass = `m3-state-layer inline-flex items-center justify-center gap-2.5 font-semibold cursor-pointer select-none transition-colors duration-200 ${VARIANT_STYLES[variant]} ${SIZE_STYLES[size]} ${className}`;

  if (href) {
    return (
      <motion.a
        href={href}
        target={target}
        rel={rel}
        aria-label={ariaLabel}
        initial={false}
        animate={{ borderRadius: 28 }}
        whileTap={{ borderRadius: pressedRadius }}
        transition={pressTransition}
        className={sharedClass}
      >
        {children}
      </motion.a>
    );
  }

  return (
    <motion.button
      type="button"
      onClick={onClick}
      aria-label={ariaLabel}
      initial={false}
      animate={{ borderRadius: 28 }}
      whileTap={{ borderRadius: pressedRadius }}
      transition={pressTransition}
      className={sharedClass}
    >
      {children}
    </motion.button>
  );
}
