import { GetLandingContentUseCase } from "../application/useCases/getLandingContentUseCase";
import { ResolveMotionSchemeUseCase } from "../application/useCases/resolveMotionSchemeUseCase";
import { ResolveThemePaletteUseCase } from "../application/useCases/resolveThemePaletteUseCase";
import { StaticLandingContentRepository } from "../infrastructure/repositories/staticLandingContentRepository";

export interface LandingContainer {
  readonly getLandingContentUseCase: GetLandingContentUseCase;
  readonly resolveThemePaletteUseCase: ResolveThemePaletteUseCase;
  readonly resolveMotionSchemeUseCase: ResolveMotionSchemeUseCase;
}

export function createLandingContainer(): LandingContainer {
  const repository = new StaticLandingContentRepository();
  return {
    getLandingContentUseCase: new GetLandingContentUseCase(repository),
    resolveThemePaletteUseCase: new ResolveThemePaletteUseCase(),
    resolveMotionSchemeUseCase: new ResolveMotionSchemeUseCase(),
  };
}

export const landingContainer: LandingContainer = createLandingContainer();
