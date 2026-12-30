import { ArrowUpRight } from "lucide-react";
import type { AppReleaseInfo } from "../../domain/entities/appRelease";
import type { ArchitectureLayer } from "../../domain/entities/featureShowcase";

interface ArchitectureOverviewSectionProps {
  readonly layers: readonly ArchitectureLayer[];
  readonly release: AppReleaseInfo;
}

export function ArchitectureOverviewSection({
  layers,
  release,
}: ArchitectureOverviewSectionProps) {
  return (
    <section id="architecture" className="px-5 py-20 sm:px-8 sm:py-28">
      <div className="mx-auto max-w-6xl">
        <div className="max-w-2xl">
          <h2 className="section-heading font-bold text-[var(--md-on-surface)]">
            하나의 공통 코어로 움직이는 클린 아키텍처
          </h2>
          <p className="body-copy mt-4 text-[var(--md-on-surface-variant)]">
            비즈니스 규칙과 화면 상태를 공통 모듈에 모으고, 운영체제별 기능만 가볍게 분리했습니다.
          </p>
        </div>

        <div className="mt-10 grid grid-cols-1 divide-y divide-[var(--md-outline-variant)]/55 rounded-[32px] border border-[var(--md-outline-variant)]/55 bg-[var(--md-surface-container-low)] lg:grid-cols-3 lg:divide-x lg:divide-y-0">
          {layers.map((layer) => (
            <div key={layer.id} className="flex flex-col justify-between p-7 sm:p-9">
              <div>
                <p className="small-copy font-semibold text-[var(--md-primary)]">
                  :{layer.moduleName}
                </p>
                <h3 className="body-copy mt-2 font-bold text-[var(--md-on-surface)]">
                  {layer.title}
                </h3>
                <p className="body-copy mt-3 text-[var(--md-on-surface-variant)]">
                  {layer.summary}
                </p>
              </div>

              <ul className="mt-7 space-y-2 border-t border-[var(--md-outline-variant)]/45 pt-5">
                {layer.technologies.map((tech) => (
                  <li
                    key={tech}
                    className="small-copy metric-figure font-medium text-[var(--md-on-surface)]"
                  >
                    {tech}
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>

        <div className="mt-12 flex flex-col items-start justify-between gap-8 rounded-[32px] bg-[var(--md-primary-container)] p-8 text-[var(--md-on-primary-container)] sm:p-12 lg:flex-row lg:items-center">
          <div className="max-w-2xl">
            <h2 className="section-heading font-bold">
              지금 바로 {release.appName}을 시작해보세요
            </h2>
            <p className="body-copy metric-figure mt-3 opacity-90">
              최신 버전 {release.version}을 한 번 설치하면 다음 업데이트부터는 앱 실행 시 자동으로 확인하고 원클릭으로 갱신합니다.
            </p>
          </div>

          <a
            href={release.releasePageUrl}
            target="_blank"
            rel="noreferrer"
            className="body-copy inline-flex min-h-13 shrink-0 items-center gap-2.5 rounded-full bg-[var(--md-primary)] px-8 py-3.5 font-semibold text-[var(--md-on-primary)] transition-opacity duration-200 hover:opacity-90"
          >
            <span>GitHub 릴리스 열기</span>
            <ArrowUpRight className="h-5 w-5" aria-hidden="true" />
          </a>
        </div>
      </div>
    </section>
  );
}
