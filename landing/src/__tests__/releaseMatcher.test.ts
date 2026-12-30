import { describe, expect, it } from "vitest";
import {
  detectPlatformFromUserAgent,
  findReleaseForPlatform,
} from "../domain/services/releaseMatcher";
import { StaticLandingContentRepository } from "../infrastructure/repositories/staticLandingContentRepository";

describe("releaseMatcher", () => {
  it("detects Android, macOS, and Windows from user agents", () => {
    expect(
      detectPlatformFromUserAgent("Mozilla/5.0 (Linux; Android 15; Pixel 9)"),
    ).toBe("android");
    expect(
      detectPlatformFromUserAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 15_0)"),
    ).toBe("macos");
    expect(
      detectPlatformFromUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64)"),
    ).toBe("windows");
    expect(detectPlatformFromUserAgent("UnknownBrowser/1.0")).toBe("android");
  });

  it("matches exact platform release artifact", () => {
    const repository = new StaticLandingContentRepository();
    const { platforms } = repository.getLandingContent().release;

    const macRelease = findReleaseForPlatform(platforms, "macos");
    expect(macRelease.packageFormat).toBe("DMG");
    expect(macRelease.fileName).toContain("macos-arm64.dmg");

    const winRelease = findReleaseForPlatform(platforms, "windows");
    expect(winRelease.packageFormat).toBe("MSI");
    expect(winRelease.fileName).toContain("windows-x64.msi");
  });
});
