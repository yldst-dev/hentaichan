import { ArrowUpRight } from "lucide-react";
import type { AppReleaseInfo } from "../../domain/entities/appRelease";
import { ExpressiveButton } from "./m3/ExpressiveButton";

interface DownloadBannerSectionProps {
  readonly release: AppReleaseInfo;
}

export function DownloadBannerSection({ release }: DownloadBannerSectionProps) {
  return (
    <section className="px-5 pb-20 pt-4 sm:px-8 sm:pb-28">
      <div className="mx-auto flex max-w-6xl flex-col items-start justify-between gap-6 rounded-[36px] bg-[var(--md-primary-container)] p-8 text-[var(--md-on-primary-container)] sm:p-12 lg:flex-row lg:items-center">
        <h2 className="section-heading">지금 바로 시작해보세요</h2>

        <ExpressiveButton
          variant="filled"
          size="lg"
          href={release.repositoryUrl}
          target="_blank"
          rel="noreferrer"
          className="shrink-0"
        >
          <span>Github Repository 보기</span>
          <ArrowUpRight className="h-5 w-5" aria-hidden="true" />
        </ExpressiveButton>
      </div>
    </section>
  );
}
