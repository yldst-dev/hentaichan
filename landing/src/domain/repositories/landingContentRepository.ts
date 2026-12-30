import type { LandingContent } from "../entities/featureShowcase";

export interface LandingContentRepository {
  getLandingContent(): LandingContent;
}
