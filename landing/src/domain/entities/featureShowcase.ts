import type { AppReleaseInfo } from "./appRelease";
import type { MaterialShapeId } from "./materialShape";

export type FeatureId = "viewer" | "translation" | "network" | "library";

export interface FeatureSpecItem {
  readonly title: string;
  readonly detail: string;
}

export interface FeatureModule {
  readonly id: FeatureId;
  readonly tabLabel: string;
  readonly expressiveShape: MaterialShapeId;
  readonly headline: string;
  readonly summary: string;
  readonly imagePath: string;
  readonly imageAlt: string;
  readonly specs: readonly FeatureSpecItem[];
}

export interface ShortcutBinding {
  readonly category: string;
  readonly keys: readonly string[];
  readonly action: string;
}

export interface HeroContent {
  readonly headline: string;
  readonly subtitle: string;
  readonly imagePath: string;
  readonly imageAlt: string;
}

export interface LandingContent {
  readonly hero: HeroContent;
  readonly features: readonly FeatureModule[];
  readonly shortcuts: readonly ShortcutBinding[];
  readonly release: AppReleaseInfo;
}
