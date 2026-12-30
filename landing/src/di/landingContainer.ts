import { GetLandingContentUseCase } from "../application/useCases/getLandingContentUseCase";
import { ResolveThemePaletteUseCase } from "../application/useCases/resolveThemePaletteUseCase";
import { StaticLandingContentRepository } from "../infrastructure/repositories/staticLandingContentRepository";

export interface LandingContainer {
  readonly getLandingContentUseCase: GetLandingContentUseCase;
  readonly resolveThemePaletteUseCase: ResolveThemePaletteUseCase;
}

export function createLandingContainer(): LandingContainer {
  const repository = new StaticLandingContentRepository();
  return {
    getLandingContentUseCase: new GetLandingContentUseCase(repository),
    resolveThemePaletteUseCase: new ResolveThemePaletteUseCase(),
  };
}

export const landingContainer: LandingContainer = createLandingContainer();
