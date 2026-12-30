import type { AppReleaseInfo } from "../../domain/entities/appRelease";

interface FooterProps {
  readonly release: AppReleaseInfo;
}

export function Footer({ release }: FooterProps) {
  return (
    <footer className="border-t border-[var(--md-outline-variant)]/60 bg-[var(--md-surface-container-low)] px-5 py-8 sm:px-8">
      <div className="mx-auto flex max-w-6xl flex-col items-start justify-between gap-4 sm:flex-row sm:items-center">
        <div className="flex items-baseline gap-3">
          <span className="body-copy font-bold text-[var(--md-on-surface)]">
            {release.appName}
          </span>
          <span className="small-copy metric-figure text-[var(--md-on-surface-variant)]">
            {release.version}
          </span>
        </div>

        <nav aria-label="외부 링크" className="flex items-center gap-6">
          <a
            href={release.releasePageUrl}
            target="_blank"
            rel="noreferrer"
            className="small-copy font-medium text-[var(--md-on-surface-variant)] transition-colors duration-200 hover:text-[var(--md-on-surface)]"
          >
            릴리스
          </a>
          <a
            href={release.repositoryUrl}
            target="_blank"
            rel="noreferrer"
            className="small-copy font-medium text-[var(--md-on-surface-variant)] transition-colors duration-200 hover:text-[var(--md-on-surface)]"
          >
            GitHub
          </a>
          <a
            href={release.licenseUrl}
            target="_blank"
            rel="noreferrer"
            className="small-copy font-medium text-[var(--md-on-surface-variant)] transition-colors duration-200 hover:text-[var(--md-on-surface)]"
          >
            라이선스
          </a>
        </nav>
      </div>
    </footer>
  );
}
