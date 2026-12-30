import { useEffect, useMemo, useState } from "react";
import type {
  MaterialColorTokens,
  MaterialSeedId,
  ThemeMode,
} from "../../domain/entities/themePalette";
import { landingContainer } from "../../di/landingContainer";
import { applyMaterialTokensToDocument } from "../../infrastructure/browser/themeDomAdapter";

export interface MaterialThemeController {
  readonly seed: MaterialSeedId;
  readonly mode: ThemeMode;
  readonly tokens: MaterialColorTokens;
  readonly setSeed: (seed: MaterialSeedId) => void;
  readonly setMode: (mode: ThemeMode) => void;
  readonly cycleMode: () => void;
}

const MODE_ORDER: readonly ThemeMode[] = ["light", "dark", "amoled"];

export function useMaterialTheme(): MaterialThemeController {
  const [seed, setSeed] = useState<MaterialSeedId>("berry");
  const [mode, setMode] = useState<ThemeMode>("light");

  const tokens = useMemo(
    () => landingContainer.resolveThemePaletteUseCase.execute(seed, mode),
    [seed, mode],
  );

  useEffect(() => {
    applyMaterialTokensToDocument(tokens);
  }, [tokens]);

  const cycleMode = () => {
    setMode((current) => {
      const nextIndex = (MODE_ORDER.indexOf(current) + 1) % MODE_ORDER.length;
      return MODE_ORDER[nextIndex];
    });
  };

  return {
    seed,
    mode,
    tokens,
    setSeed,
    setMode,
    cycleMode,
  };
}
