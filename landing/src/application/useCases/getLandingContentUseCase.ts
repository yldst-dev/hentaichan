import type { LandingContent } from "../../domain/entities/featureShowcase";
import type { PlatformId, PlatformRelease } from "../../domain/entities/appRelease";
import type { LandingContentRepository } from "../../domain/repositories/landingContentRepository";
import { findReleaseForPlatform } from "../../domain/services/releaseMatcher";

export interface LandingOverviewData {
  readonly content: LandingContent;
  readonly recommendedRelease: PlatformRelease;
}

export class GetLandingContentUseCase {
  private readonly repository: LandingContentRepository;

  constructor(repository: LandingContentRepository) {
    this.repository = repository;
  }

  execute(detectedPlatform: PlatformId): LandingOverviewData {
    const content = this.repository.getLandingContent();
    const recommendedRelease = findReleaseForPlatform(
      content.release.platforms,
      detectedPlatform,
    );

    return {
      content,
      recommendedRelease,
    };
  }
}
