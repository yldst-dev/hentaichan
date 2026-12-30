import type { PlatformId, PlatformRelease } from "../entities/appRelease";

export function detectPlatformFromUserAgent(userAgent: string): PlatformId {
  const normalized = userAgent.toLowerCase();
  if (normalized.includes("android")) {
    return "android";
  }
  if (normalized.includes("windows") || normalized.includes("win64") || normalized.includes("win32")) {
    return "windows";
  }
  if (normalized.includes("macintosh") || normalized.includes("mac os")) {
    return "macos";
  }
  return "android";
}

export function findReleaseForPlatform(
  platforms: readonly PlatformRelease[],
  platformId: PlatformId,
): PlatformRelease {
  const matched = platforms.find((item) => item.id === platformId);
  if (matched) {
    return matched;
  }
  return platforms[0];
}
