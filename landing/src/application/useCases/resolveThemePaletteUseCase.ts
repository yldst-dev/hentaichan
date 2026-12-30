import type {
  MaterialColorTokens,
  MaterialSeedId,
  ThemeMode,
} from "../../domain/entities/themePalette";
import { resolveMaterialColorTokens } from "../../domain/services/themeTokenResolver";

export class ResolveThemePaletteUseCase {
  execute(seed: MaterialSeedId, mode: ThemeMode): MaterialColorTokens {
    return resolveMaterialColorTokens(seed, mode);
  }
}
