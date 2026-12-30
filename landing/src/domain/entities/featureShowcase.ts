import type { AppReleaseInfo } from "./appRelease";

export type FeatureId = "viewer" | "translation" | "network" | "library";

export interface FeatureSpecItem {
  readonly title: string;
  readonly detail: string;
}

export interface FeatureModule {
  readonly id: FeatureId;
  readonly tabLabel: string;
  readonly headline: string;
  readonly summary: string;
  readonly imagePath: string;
  readonly imageAlt: string;
  readonly keyPoints: readonly string[];
  readonly modalIntro: string;
  readonly specs: readonly FeatureSpecItem[];
}

export interface ShortcutBinding {
  readonly category: string;
  readonly keys: readonly string[];
  readonly action: string;
}

export interface ArchitectureLayer {
  readonly id: string;
  readonly moduleName: string;
  readonly title: string;
  readonly summary: string;
  readonly technologies: readonly string[];
}

export interface HeroContent {
  readonly headline: string;
  readonly subtitle: string;
  readonly primaryCtaLabel: string;
  readonly imagePath: string;
  readonly imageAlt: string;
}

export interface LandingContent {
  readonly hero: HeroContent;
  readonly features: readonly FeatureModule[];
  readonly shortcuts: readonly ShortcutBinding[];
  readonly architectureLayers: readonly ArchitectureLayer[];
  readonly release: AppReleaseInfo;
}
