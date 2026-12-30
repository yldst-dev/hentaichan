import { describe, expect, it } from "vitest";
import { createLandingContainer } from "../di/landingContainer";

describe("GetLandingContentUseCase", () => {
  it("returns complete HentaiChan catalog and recommended platform", () => {
    const container = createLandingContainer();
    const overview = container.getLandingContentUseCase.execute("windows");

    expect(overview.content.release.releasePageUrl).toBe(
      "https://github.com/yldst-dev/hentaichan/releases/latest",
    );
    expect(overview.content.features).toHaveLength(4);
    expect(overview.recommendedRelease.id).toBe("windows");

    const expressive = container.resolveMotionSchemeUseCase.execute("expressive");
    expect(expressive.fastSpatial.stiffness).toBe(800);
  });
});
