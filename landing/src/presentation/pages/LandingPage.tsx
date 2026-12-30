import { useState } from "react";
import { MotionConfig } from "framer-motion";
import type { FeatureModule } from "../../domain/entities/featureShowcase";
import { useLandingContent } from "../hooks/useLandingContent";
import { useMaterialTheme } from "../hooks/useMaterialTheme";
import { ArchitectureOverviewSection } from "../components/ArchitectureOverviewSection";
import { FeatureDetailDialog } from "../components/FeatureDetailDialog";
import { FeatureShowcaseSection } from "../components/FeatureShowcaseSection";
import { FloatingNavbar } from "../components/FloatingNavbar";
import { Footer } from "../components/Footer";
import { HeroStage } from "../components/HeroStage";
import { MaterialYouStudio } from "../components/MaterialYouStudio";
import { PlatformExperienceSection } from "../components/PlatformExperienceSection";
import { ShortcutsDialog } from "../components/ShortcutsDialog";

export function LandingPage() {
  const { content, seedOptions, themeModeOptions, recommendedRelease } =
    useLandingContent();
  const theme = useMaterialTheme();
  const [selectedFeature, setSelectedFeature] = useState<FeatureModule | null>(null);
  const [shortcutsOpen, setShortcutsOpen] = useState(false);

  return (
    <MotionConfig reducedMotion="user">
      <div className="min-h-screen bg-[var(--md-surface)] text-[var(--md-on-surface)]">
        <FloatingNavbar
          appName={content.release.appName}
          downloadUrl={content.release.releasePageUrl}
          mode={theme.mode}
          onCycleMode={theme.cycleMode}
        />

        <main>
          <HeroStage hero={content.hero} version={content.release.version} />

          <FeatureShowcaseSection
            features={content.features}
            onOpenDetail={setSelectedFeature}
          />

          <MaterialYouStudio
            seedOptions={seedOptions}
            themeModeOptions={themeModeOptions}
            activeSeed={theme.seed}
            activeMode={theme.mode}
            tokens={theme.tokens}
            onSelectSeed={theme.setSeed}
            onSelectMode={theme.setMode}
          />

          <PlatformExperienceSection
            release={content.release}
            recommendedRelease={recommendedRelease}
            onOpenShortcuts={() => setShortcutsOpen(true)}
          />

          <ArchitectureOverviewSection
            layers={content.architectureLayers}
            release={content.release}
          />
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
    </MotionConfig>
  );
}
