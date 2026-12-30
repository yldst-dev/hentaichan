import { useState } from "react";
import { MotionConfig } from "framer-motion";
import type { FeatureModule } from "../../domain/entities/featureShowcase";
import { MotionSchemeContext } from "../context/MotionSchemeContext";
import { useActiveSection } from "../hooks/useActiveSection";
import { useLandingContent } from "../hooks/useLandingContent";
import { useMaterialTheme } from "../hooks/useMaterialTheme";
import { DownloadBannerSection } from "../components/DownloadBannerSection";
import { FeatureDetailDialog } from "../components/FeatureDetailDialog";
import { FeatureShowcaseSection } from "../components/FeatureShowcaseSection";
import { FloatingNavbar } from "../components/FloatingNavbar";
import { Footer } from "../components/Footer";
import { HeroStage } from "../components/HeroStage";
import { PlatformExperienceSection } from "../components/PlatformExperienceSection";
import { ShortcutsDialog } from "../components/ShortcutsDialog";

const TRACKED_SECTIONS = ["features", "platforms"] as const;

export function LandingPage() {
  const { content, recommendedRelease } = useLandingContent();
  const theme = useMaterialTheme();
  const activeSectionId = useActiveSection(TRACKED_SECTIONS);
  const [selectedFeature, setSelectedFeature] = useState<FeatureModule | null>(null);
  const [shortcutsOpen, setShortcutsOpen] = useState(false);

  return (
    <MotionConfig reducedMotion="user">
      <MotionSchemeContext.Provider value={theme.motionScheme}>
        <div className="min-h-screen bg-[var(--md-surface)] text-[var(--md-on-surface)]">
          <FloatingNavbar
            appName={content.release.appName}
            downloadUrl={content.release.releasePageUrl}
            mode={theme.mode}
            activeSectionId={activeSectionId}
            onToggleMode={theme.toggleMode}
          />

          <main>
            <HeroStage
              hero={content.hero}
              release={content.release}
              recommendedRelease={recommendedRelease}
            />

            <FeatureShowcaseSection
              features={content.features}
              onOpenDetail={setSelectedFeature}
            />

            <PlatformExperienceSection
              release={content.release}
              recommendedRelease={recommendedRelease}
              onOpenShortcuts={() => setShortcutsOpen(true)}
            />

            <DownloadBannerSection release={content.release} />
          </main>

          <Footer release={content.release} />

          <FeatureDetailDialog
            feature={selectedFeature}
            onClose={() => setSelectedFeature(null)}
          />

          <ShortcutsDialog
            open={shortcutsOpen}
            shortcuts={content.shortcuts}
            onClose={() => setShortcutsOpen(false)}
          />
        </div>
      </MotionSchemeContext.Provider>
    </MotionConfig>
  );
}
