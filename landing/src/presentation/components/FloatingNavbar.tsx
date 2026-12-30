import { useEffect, useState } from "react";
import { BookOpen, Download, Menu, Moon, Sun, X } from "lucide-react";
import type { ThemeMode } from "../../domain/entities/themePalette";

interface FloatingNavbarProps {
  readonly appName: string;
  readonly downloadUrl: string;
  readonly mode: ThemeMode;
  readonly onCycleMode: () => void;
}

const NAV_ITEMS = [
  { href: "#features", label: "기능" },
  { href: "#theme", label: "테마" },
  { href: "#platforms", label: "플랫폼" },
  { href: "#architecture", label: "아키텍처" },
] as const;

const MODE_LABELS: Record<ThemeMode, string> = {
  light: "라이트",
  dark: "다크",
  amoled: "AMOLED",
};

export function FloatingNavbar({
  appName,
  downloadUrl,
  mode,
  onCycleMode,
}: FloatingNavbarProps) {
  const [scrolled, setScrolled] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    const onScroll = () => {
      setScrolled(window.scrollY > 24);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  return (
    <header
      className={`fixed inset-x-0 top-0 z-40 transition-colors duration-200 ${
        scrolled || menuOpen
          ? "bg-[var(--md-surface-container-lowest)] border-b border-[var(--md-outline-variant)]/60"
          : "bg-transparent border-b border-transparent"
      }`}
    >
      <div className="mx-auto flex h-20 max-w-6xl items-center justify-between gap-4 px-5 sm:px-8">
        <a
          href="#top"
          className="flex items-center gap-3 text-[19px] font-bold text-[var(--md-on-surface)] transition-opacity duration-200 hover:opacity-80"
        >
          <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[var(--md-primary-container)] text-[var(--md-on-primary-container)]">
            <BookOpen className="h-5 w-5" aria-hidden="true" />
          </span>
          <span>{appName}</span>
        </a>

        <nav aria-label="주요 메뉴" className="hidden items-center gap-8 md:flex">
          {NAV_ITEMS.map((item) => (
            <a
              key={item.href}
              href={item.href}
              className="small-copy font-medium text-[var(--md-on-surface-variant)] transition-colors duration-200 hover:text-[var(--md-on-surface)]"
            >
              {item.label}
            </a>
          ))}
        </nav>

        <div className="hidden items-center gap-3 md:flex">
          <button
            type="button"
            onClick={onCycleMode}
            aria-label={`화면 테마 전환, 현재 ${MODE_LABELS[mode]}`}
            className="small-copy inline-flex min-h-11 items-center gap-2 rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-low)] px-4 py-2 font-medium text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container-high)]"
          >
            {mode === "light" ? (
              <Sun className="h-4 w-4 text-[var(--md-primary)]" aria-hidden="true" />
            ) : (
              <Moon className="h-4 w-4 text-[var(--md-primary)]" aria-hidden="true" />
            )}
            <span>{MODE_LABELS[mode]}</span>
          </button>

          <a
            href={downloadUrl}
            target="_blank"
            rel="noreferrer"
            className="small-copy inline-flex min-h-11 items-center gap-2 rounded-full bg-[var(--md-primary)] px-5 py-2.5 font-semibold text-[var(--md-on-primary)] transition-opacity duration-200 hover:opacity-90"
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            <span>내려받기</span>
          </a>
        </div>

        <div className="flex items-center gap-2 md:hidden">
          <button
            type="button"
            onClick={onCycleMode}
            aria-label={`화면 테마 전환, 현재 ${MODE_LABELS[mode]}`}
            className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-low)] text-[var(--md-on-surface)] transition-colors duration-200"
          >
            {mode === "light" ? (
              <Sun className="h-4 w-4 text-[var(--md-primary)]" aria-hidden="true" />
            ) : (
              <Moon className="h-4 w-4 text-[var(--md-primary)]" aria-hidden="true" />
            )}
          </button>
          <button
            type="button"
            onClick={() => setMenuOpen((prev) => !prev)}
            aria-expanded={menuOpen}
            aria-label={menuOpen ? "메뉴 닫기" : "메뉴 열기"}
            className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full border border-[var(--md-outline-variant)]/70 bg-[var(--md-surface-container-low)] text-[var(--md-on-surface)] transition-colors duration-200"
          >
            {menuOpen ? (
              <X className="h-5 w-5" aria-hidden="true" />
            ) : (
              <Menu className="h-5 w-5" aria-hidden="true" />
            )}
          </button>
        </div>
      </div>

      {menuOpen && (
        <div className="border-t border-[var(--md-outline-variant)]/50 bg-[var(--md-surface-container-lowest)] px-5 pb-6 pt-4 md:hidden">
          <nav aria-label="모바일 메뉴" className="flex flex-col gap-2">
            {NAV_ITEMS.map((item) => (
              <a
                key={item.href}
                href={item.href}
                onClick={() => setMenuOpen(false)}
                className="body-copy flex min-h-12 items-center rounded-xl px-4 font-medium text-[var(--md-on-surface)] transition-colors duration-200 hover:bg-[var(--md-surface-container)]"
              >
                {item.label}
              </a>
            ))}
            <a
              href={downloadUrl}
              target="_blank"
              rel="noreferrer"
              onClick={() => setMenuOpen(false)}
              className="body-copy mt-2 inline-flex min-h-12 items-center justify-center gap-2 rounded-full bg-[var(--md-primary)] px-6 py-3 font-semibold text-[var(--md-on-primary)]"
            >
              <Download className="h-4 w-4" aria-hidden="true" />
              <span>최신 버전 내려받기</span>
            </a>
          </nav>
        </div>
      )}
    </header>
  );
}
