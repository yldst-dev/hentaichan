import { useEffect } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { X } from "lucide-react";
import type { ShortcutBinding } from "../../domain/entities/featureShowcase";
import {
  toSpringTransition,
  useMotionScheme,
} from "../context/MotionSchemeContext";

interface ShortcutsDialogProps {
  readonly open: boolean;
  readonly shortcuts: readonly ShortcutBinding[];
  readonly onClose: () => void;
}

export function ShortcutsDialog({ open, shortcuts, onClose }: ShortcutsDialogProps) {
  const motionScheme = useMotionScheme();
  const dialogSpring = toSpringTransition(motionScheme.defaultSpatial);
  const fastSpring = toSpringTransition(motionScheme.fastSpatial);
  const effectsSpring = toSpringTransition(motionScheme.fastEffects);

  useEffect(() => {
    if (!open) {
      return;
    }
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        onClose();
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [open, onClose]);

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          role="dialog"
          aria-modal="true"
          aria-labelledby="shortcuts-dialog-title"
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={effectsSpring}
          onClick={onClose}
          style={{ backgroundColor: "var(--md-scrim)" }}
          className="fixed inset-0 z-50 flex items-center justify-center p-4 sm:p-6"
        >
          <motion.div
            initial={{ opacity: 0, y: 24, scale: 0.94 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 14, scale: 0.96 }}
            transition={{ y: dialogSpring, scale: dialogSpring, opacity: effectsSpring }}
            onClick={(event) => event.stopPropagation()}
            className="flex max-h-[90vh] w-full max-w-3xl flex-col overflow-hidden rounded-[28px] border border-[var(--md-outline-variant)] bg-[var(--md-surface-container-lowest)]"
          >
            <div className="flex shrink-0 items-center justify-between gap-4 border-b border-[var(--md-outline-variant)]/50 px-6 py-5 sm:px-8">
              <h2
                id="shortcuts-dialog-title"
                className="section-heading text-[var(--md-on-surface)]"
              >
                데스크톱 단축키
              </h2>
              <motion.button
                type="button"
                onClick={onClose}
                aria-label="단축키 창 닫기"
                initial={false}
                animate={{ borderRadius: 22 }}
                whileTap={{ borderRadius: 12 }}
                transition={fastSpring}
                className="m3-state-layer inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center bg-[var(--md-surface-container-high)] text-[var(--md-on-surface)] cursor-pointer transition-colors duration-200"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </motion.button>
            </div>

            <div className="overflow-y-auto divide-y divide-[var(--md-outline-variant)]/50 px-6 pb-4 sm:px-8 sm:pb-6">
              {shortcuts.map((item) => (
                <div
                  key={item.category}
                  className="flex flex-col gap-2 py-3 sm:flex-row sm:items-center sm:justify-between sm:gap-6"
                >
                  <div className="min-w-0">
                    <p className="body-copy font-semibold text-[var(--md-on-surface)]">
                      {item.category}
                    </p>
                    <p className="small-copy text-[var(--md-on-surface-variant)]">
                      {item.action}
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-wrap gap-1.5">
                    {item.keys.map((keyLabel) => (
                      <kbd
                        key={`${item.category}-${keyLabel}`}
                        className="small-copy metric-figure inline-flex min-h-8 items-center justify-center rounded-lg border border-[var(--md-outline-variant)]/75 bg-[var(--md-surface-container)] px-3 py-1 font-medium text-[var(--md-on-surface)]"
                      >
                        {keyLabel}
                      </kbd>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
