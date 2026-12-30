import type { LandingContent } from "../entities/featureShowcase";
import type { MaterialSeedOption, ThemeModeOption } from "../entities/themePalette";

export interface LandingContentRepository {
  getLandingContent(): LandingContent;
  getSeedOptions(): readonly MaterialSeedOption[];
  getThemeModeOptions(): readonly ThemeModeOption[];
}
