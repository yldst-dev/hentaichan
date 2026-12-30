import { useMemo } from "react";
import type { LandingOverviewData } from "../../application/useCases/getLandingContentUseCase";
import { landingContainer } from "../../di/landingContainer";
import { detectBrowserPlatform } from "../../infrastructure/browser/platformDetectorAdapter";

export function useLandingContent(): LandingOverviewData {
  return useMemo(() => {
    const detectedPlatform = detectBrowserPlatform();
    return landingContainer.getLandingContentUseCase.execute(detectedPlatform);
  }, []);
}
