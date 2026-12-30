import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { BookOpen, Download, Menu, Moon, Sun, X } from "lucide-react";
import type { ThemeMode } from "../../domain/entities/themePalette";
import {
  toSpringTransition,
  useMotionScheme,
} from "../context/MotionSchemeContext";
import { ExpressiveButton } from "./m3/ExpressiveButton";
import {
  ExpressiveFloatingToolbar,
  type ToolbarNavItem,
} from "./m3/ExpressiveFloatingToolbar";
import { ExpressiveShapeMorph } from "./m3/ExpressiveShapeMorph";

interface FloatingNavbarProps {
  readonly appName: string;
  readonly downloadUrl: string;
  readonly mode: ThemeMode;
  readonly activeSectionId: string;
  readonly onToggleMode: () => void;
}

const NAV_ITEMS: readonly ToolbarNavItem[] = [
  { id: "features", href: "#features", label: "기능" },
  { id: "platforms", href: "#platforms", label: "다운로드" },
];

export function FloatingNavbar({
  appName,
  downloadUrl,
  mode,
  activeSectionId,
  onToggleMode,
}: FloatingNavbarProps) {
  const [scrolled, setScrolled] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [brandHovered, setBrandHovered] = useState(false);
  const motionScheme = useMotionScheme();
  const fastSpring = toSpringTransition(motionScheme.fastSpatial);
  const drawerSpring = toSpringTransition(motionScheme.defaultSpatial);

  useEffect(() => {
    const onScroll = () => {
      setScrolled(window.scrollY > 24);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  const brandShape = brandHovered
    ? "cookie9Sided"
    : mode === "light"
      ? "clover4Leaf"
      : "softBurst";

  const themeToggleShape = mode === "light" ? "circle" : "cookie9Sided";

  return (
    <header
      className={`fixed inset-x-0 top-0 z-40 transition-colors duration-200 ${
        scrolled || menuOpen
          ? "bg-[var(--md-surface-container-lowest)] border-b border-[var(--md-outline-variant)]/60"
          : "bg-[var(--md-surface)] border-b border-transparent"
      }`}
    >
      <div className="mx-auto flex h-20 max-w-6xl items-center justify-between gap-4 px-5 sm:px-8">
        <a
          href="#top"
          onMouseEnter={() => setBrandHovered(true)}
          onMouseLeave={() => setBrandHovered(false)}
          className="flex items-center gap-3 text-[19px] font-bold text-[var(--md-on-surface)] transition-opacity duration-200 hover:opacity-85"
        >
          <ExpressiveShapeMorph
            shape={brandShape}
            size={42}
            colorVar="var(--md-primary-container)"
            textColorVar="var(--md-on-primary-container)"
          >
            <BookOpen className="h-5 w-5" aria-hidden="true" />
          </ExpressiveShapeMorph>
          <span>{appName}</span>
        </a>

        <ExpressiveFloatingToolbar items={NAV_ITEMS} activeId={activeSectionId} />

        <div className="hidden items-center gap-3 md:flex">
          <button
            type="button"
            onClick={onToggleMode}
            aria-label={mode === "light" ? "다크 모드로 전환" : "라이트 모드로 전환"}
            className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full cursor-pointer"
          >
            <ExpressiveShapeMorph
              shape={themeToggleShape}
              size={44}
              colorVar="var(--md-surface-container-high)"
              textColorVar="var(--md-on-surface)"
            >
              {mode === "light" ? (
                <Moon className="h-5 w-5 text-[var(--md-primary)]" aria-hidden="true" />
              ) : (
                <Sun className="h-5 w-5 text-[var(--md-primary)]" aria-hidden="true" />
              )}
            </ExpressiveShapeMorph>
          </button>

          <ExpressiveButton
            variant="filled"
            size="md"
            href={downloadUrl}
            target="_blank"
            rel="noreferrer"
            className="small-copy min-h-11 px-5 py-2.5"
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            <span>내려받기</span>
          </ExpressiveButton>
        </div>

        <div className="flex items-center gap-2 md:hidden">
          <button
            type="button"
            onClick={onToggleMode}
            aria-label={mode === "light" ? "다크 모드로 전환" : "라이트 모드로 전환"}
            className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full cursor-pointer"
          >
            <ExpressiveShapeMorph
              shape={themeToggleShape}
              size={44}
              colorVar="var(--md-surface-container-high)"
              textColorVar="var(--md-on-surface)"
            >
              {mode === "light" ? (
                <Moon className="h-5 w-5 text-[var(--md-primary)]" aria-hidden="true" />
              ) : (
                <Sun className="h-5 w-5 text-[var(--md-primary)]" aria-hidden="true" />
              )}
            </ExpressiveShapeMorph>
          </button>

          <motion.button
            type="button"
            onClick={() => setMenuOpen((prev) => !prev)}
            aria-expanded={menuOpen}
            aria-label={menuOpen ? "메뉴 닫기" : "메뉴 열기"}
            initial={false}
            animate={{ borderRadius: menuOpen ? 14 : 22 }}
            whileTap={{ borderRadius: 12 }}
            transition={fastSpring}
            className="m3-state-layer inline-flex min-h-11 min-w-11 items-center justify-center bg-[var(--md-surface-container-high)] text-[var(--md-on-surface)] cursor-pointer transition-colors duration-200"
          >
            {menuOpen ? (
              <X className="h-5 w-5" aria-hidden="true" />
            ) : (
              <Menu className="h-5 w-5" aria-hidden="true" />
            )}
          </motion.button>
        </div>
      </div>

      <AnimatePresence>
        {menuOpen && (
          <motion.div
            initial={{ opacity: 0, y: -8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            transition={drawerSpring}
            className="border-t border-[var(--md-outline-variant)]/50 bg-[var(--md-surface-container-lowest)] px-5 pb-6 pt-4 md:hidden"
          >
            <nav aria-label="모바일 메뉴" className="flex flex-col gap-2">
              {NAV_ITEMS.map((item) => {
                const isActive = item.id === activeSectionId;
                return (
                  <a
                    key={item.href}
                    href={item.href}
                    onClick={() => setMenuOpen(false)}
                    className={`m3-state-layer body-copy flex min-h-12 items-center rounded-full px-5 font-semibold transition-colors duration-200 ${
                      isActive
                        ? "bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]"
                        : "text-[var(--md-on-surface)] hover:bg-[var(--md-surface-container)]"
                    }`}
                  >
                    {item.label}
                  </a>
                );
              })}
              <div className="mt-2">
                <ExpressiveButton
                  variant="filled"
                  size="md"
                  href={downloadUrl}
                  target="_blank"
                  rel="noreferrer"
                  onClick={() => setMenuOpen(false)}
                  className="w-full"
                >
                  <Download className="h-4 w-4" aria-hidden="true" />
                  <span>내려받기</span>
                </ExpressiveButton>
              </div>
            </nav>
          </motion.div>
        )}
      </AnimatePresence>
    </header>
  );
}
