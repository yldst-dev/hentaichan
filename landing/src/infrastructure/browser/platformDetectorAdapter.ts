import type { PlatformId } from "../../domain/entities/appRelease";
import { detectPlatformFromUserAgent } from "../../domain/services/releaseMatcher";

export function detectBrowserPlatform(): PlatformId {
  if (typeof navigator === "undefined") {
    return "android";
  }
  return detectPlatformFromUserAgent(navigator.userAgent);
}
