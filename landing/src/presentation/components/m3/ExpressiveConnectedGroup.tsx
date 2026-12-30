import type { ReactNode } from "react";
import { motion } from "framer-motion";
import { Check } from "lucide-react";
import {
  toSpringTransition,
  useMotionScheme,
} from "../../context/MotionSchemeContext";

export interface ConnectedGroupItem<T extends string> {
  readonly id: T;
  readonly label: string;
  readonly leading?: ReactNode;
}

interface ExpressiveConnectedGroupProps<T extends string> {
  readonly items: readonly ConnectedGroupItem<T>[];
  readonly selectedId: T;
  readonly onSelect: (id: T) => void;
  readonly ariaLabel: string;
  readonly role?: "tablist" | "radiogroup";
  readonly emphasis?: "tonal" | "filled";
  readonly showCheckmark?: boolean;
  readonly responsiveGrid?: boolean;
}

function resolveRestCorners(
  index: number,
  total: number,
  isSelected: boolean,
): {
  borderTopLeftRadius: number;
  borderTopRightRadius: number;
  borderBottomRightRadius: number;
  borderBottomLeftRadius: number;
} {
  if (isSelected || total === 1) {
    return {
      borderTopLeftRadius: 28,
      borderTopRightRadius: 28,
      borderBottomRightRadius: 28,
      borderBottomLeftRadius: 28,
    };
  }
  if (index === 0) {
    return {
      borderTopLeftRadius: 28,
      borderTopRightRadius: 8,
      borderBottomRightRadius: 8,
      borderBottomLeftRadius: 28,
    };
  }
  if (index === total - 1) {
    return {
      borderTopLeftRadius: 8,
      borderTopRightRadius: 28,
      borderBottomRightRadius: 28,
      borderBottomLeftRadius: 8,
    };
  }
  return {
    borderTopLeftRadius: 8,
    borderTopRightRadius: 8,
    borderBottomRightRadius: 8,
    borderBottomLeftRadius: 8,
  };
}

export function ExpressiveConnectedGroup<T extends string>({
  items,
  selectedId,
  onSelect,
  ariaLabel,
  role = "radiogroup",
  emphasis = "tonal",
  showCheckmark = true,
  responsiveGrid = false,
}: ExpressiveConnectedGroupProps<T>) {
  const motionScheme = useMotionScheme();
  const radiusSpring = toSpringTransition(motionScheme.fastSpatial);
  const itemRole = role === "tablist" ? "tab" : "radio";

  const selectedStyle =
    emphasis === "filled"
      ? "bg-[var(--md-primary)] text-[var(--md-on-primary)]"
      : "bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]";

  const unselectedStyle =
    "bg-[var(--md-surface-container-highest)] text-[var(--md-on-surface)]";

  return (
    <div
      role={role}
      aria-label={ariaLabel}
      className={
        responsiveGrid
          ? "grid w-full grid-cols-2 gap-[3px] sm:inline-flex sm:w-auto sm:items-center sm:gap-[2px]"
          : "inline-flex flex-wrap items-center gap-[2px]"
      }
    >
      {items.map((item, index) => {
        const isSelected = item.id === selectedId;
        const corners = resolveRestCorners(index, items.length, isSelected);
        const ariaProps =
          itemRole === "tab"
            ? { "aria-selected": isSelected }
            : { "aria-checked": isSelected };

        return (
          <motion.button
            key={item.id}
            type="button"
            role={itemRole}
            {...ariaProps}
            onClick={() => onSelect(item.id)}
            initial={false}
            animate={corners}
            transition={{
              borderTopLeftRadius: radiusSpring,
              borderTopRightRadius: radiusSpring,
              borderBottomRightRadius: radiusSpring,
              borderBottomLeftRadius: radiusSpring,
            }}
            className={`m3-state-layer body-copy inline-flex min-h-12 items-center justify-center gap-2 px-6 py-3 font-semibold cursor-pointer select-none transition-colors duration-200 ${
              isSelected ? selectedStyle : unselectedStyle
            }`}
          >
            {item.leading}
            {showCheckmark && !item.leading && (
              <motion.span
                initial={false}
                animate={{
                  opacity: isSelected ? 1 : 0,
                  scale: isSelected ? 1 : 0.4,
                  width: isSelected ? 16 : 0,
                  marginRight: isSelected ? 0 : -8,
                }}
                transition={radiusSpring}
                aria-hidden="true"
                className="inline-flex shrink-0 items-center justify-center overflow-hidden"
              >
                <Check className="h-4 w-4" aria-hidden="true" />
              </motion.span>
            )}
            <span className="whitespace-nowrap">{item.label}</span>
          </motion.button>
        );
      })}
    </div>
  );
}
