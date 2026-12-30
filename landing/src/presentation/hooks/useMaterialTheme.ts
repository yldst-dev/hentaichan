import { useCallback, useEffect, useMemo, useState } from "react";
import type { MotionSchemeTokens } from "../../domain/entities/motionScheme";
import type {
  MaterialColorTokens,
  ThemeMode,
} from "../../domain/entities/themePalette";
import { landingContainer } from "../../di/landingContainer";
import { applyMaterialTokensToDocument } from "../../infrastructure/browser/themeDomAdapter";

export interface MaterialThemeController {
  readonly mode: ThemeMode;
  readonly tokens: MaterialColorTokens;
  readonly motionScheme: MotionSchemeTokens;
  readonly toggleMode: () => void;
}

export function useMaterialTheme(): MaterialThemeController {
  const [mode, setMode] = useState<ThemeMode>("light");

  const tokens = useMemo(
    () => landingContainer.resolveThemePaletteUseCase.execute("berry", mode),
    [mode],
  );

  const motionScheme = useMemo(
    () => landingContainer.resolveMotionSchemeUseCase.execute("expressive"),
    [],
  );

  useEffect(() => {
    applyMaterialTokensToDocument(tokens);
  }, [tokens]);

  const toggleMode = useCallback(() => {
    setMode((current) => (current === "light" ? "dark" : "light"));
  }, []);

  return {
    mode,
    tokens,
    motionScheme,
    toggleMode,
  };
}
