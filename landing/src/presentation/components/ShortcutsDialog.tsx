import { useEffect } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { X } from "lucide-react";
import type { ShortcutBinding } from "../../domain/entities/featureShowcase";

interface ShortcutsDialogProps {
  readonly open: boolean;
  readonly shortcuts: readonly ShortcutBinding[];
  readonly onClose: () => void;
}

export function ShortcutsDialog({ open, shortcuts, onClose }: ShortcutsDialogProps) {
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
          transition={{ duration: 0.2 }}
          onClick={onClose}
          style={{ backgroundColor: "var(--md-scrim)" }}
          className="fixed inset-0 z-50 flex items-center justify-center p-4 sm:p-6"
        >
          <motion.div
            initial={{ opacity: 0, y: 18, scale: 0.98 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 12, scale: 0.98 }}
            transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
            onClick={(event) => event.stopPropagation()}
            className="max-h-[86vh] w-full max-w-2xl overflow-y-auto rounded-[28px] border border-[var(--md-outline-variant)] bg-[var(--md-surface-container-lowest)] p-6 sm:p-8"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <h2
                  id="shortcuts-dialog-title"
                  className="section-heading font-bold text-[var(--md-on-surface)]"
                >
                  데스크톱 단축키 안내
                </h2>
                <p className="body-copy mt-2 text-[var(--md-on-surface-variant)]">
                  macOS와 Windows 데스크톱 앱에서 키보드만으로 탐색과 뷰어 조작을 빠르게 제어합니다.
                </p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="단축키 안내 창 닫기"
                className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-low)] text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container-high)]"
              >
                <X className="h-5 w-5" aria-hidden="true" />
              </button>
            </div>

            <div className="mt-6 divide-y divide-[var(--md-outline-variant)]/50 border-t border-[var(--md-outline-variant)]/50">
              {shortcuts.map((item) => (
                <div
                  key={item.category}
                  className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div>
                    <p className="body-copy font-semibold text-[var(--md-on-surface)]">
                      {item.category}
                    </p>
                    <p className="small-copy mt-0.5 text-[var(--md-on-surface-variant)]">
                      {item.action}
                    </p>
                  </div>
                  <div className="flex flex-wrap gap-2">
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
