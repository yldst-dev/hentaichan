import { describe, expect, it } from "vitest";
import { createLandingContainer } from "../di/landingContainer";

describe("GetLandingContentUseCase", () => {
  it("returns complete HentaiChan v1.6.0 catalog and recommended platform", () => {
    const container = createLandingContainer();
    const overview = container.getLandingContentUseCase.execute("windows");

    expect(overview.content.release.version).toBe("v1.6.0");
    expect(overview.content.features).toHaveLength(4);
    expect(overview.recommendedRelease.id).toBe("windows");

    const expressive = container.resolveMotionSchemeUseCase.execute("expressive");
    expect(expressive.fastSpatial.stiffness).toBe(800);
  });
});
