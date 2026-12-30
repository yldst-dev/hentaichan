export type PlatformId = "android" | "macos" | "windows";

export interface PlatformRelease {
  readonly id: PlatformId;
  readonly name: string;
  readonly requirement: string;
  readonly packageFormat: string;
  readonly fileName: string;
  readonly downloadUrl: string;
  readonly headline: string;
}

export interface AppReleaseInfo {
  readonly appName: string;
  readonly version: string;
  readonly releasePageUrl: string;
  readonly repositoryUrl: string;
  readonly licenseUrl: string;
  readonly platforms: readonly PlatformRelease[];
}
