import type {
  MaterialColorTokens,
  MaterialSeedId,
  ThemeMode,
} from "../entities/themePalette";

interface SeedAccentPair {
  readonly light: {
    readonly primary: string;
    readonly onPrimary: string;
    readonly primaryContainer: string;
    readonly onPrimaryContainer: string;
    readonly secondary: string;
    readonly secondaryContainer: string;
    readonly onSecondaryContainer: string;
    readonly surface: string;
    readonly surfaceContainerLow: string;
    readonly surfaceContainer: string;
    readonly surfaceContainerHigh: string;
    readonly surfaceContainerHighest: string;
    readonly outlineVariant: string;
  };
  readonly dark: {
    readonly primary: string;
    readonly onPrimary: string;
    readonly primaryContainer: string;
    readonly onPrimaryContainer: string;
    readonly secondary: string;
    readonly secondaryContainer: string;
    readonly onSecondaryContainer: string;
    readonly surface: string;
    readonly surfaceContainerLowest: string;
    readonly surfaceContainerLow: string;
    readonly surfaceContainer: string;
    readonly surfaceContainerHigh: string;
    readonly surfaceContainerHighest: string;
    readonly outlineVariant: string;
  };
}

const SEED_PALETTES: Record<MaterialSeedId, SeedAccentPair> = {
  berry: {
    light: {
      primary: "#6750A4",
      onPrimary: "#FFFFFF",
      primaryContainer: "#EADDFF",
      onPrimaryContainer: "#21005D",
      secondary: "#7D5260",
      secondaryContainer: "#FFD8E4",
      onSecondaryContainer: "#31111D",
      surface: "#FEF7FF",
      surfaceContainerLow: "#F7F2FA",
      surfaceContainer: "#F3EDF7",
      surfaceContainerHigh: "#ECE6F0",
      surfaceContainerHighest: "#E6E0E9",
      outlineVariant: "#CAC4D0",
    },
    dark: {
      primary: "#D0BCFF",
      onPrimary: "#381E72",
      primaryContainer: "#4F378B",
      onPrimaryContainer: "#EADDFF",
      secondary: "#EFB8C8",
      secondaryContainer: "#633B48",
      onSecondaryContainer: "#FFD8E4",
      surface: "#141218",
      surfaceContainerLowest: "#0F0D13",
      surfaceContainerLow: "#1D1B20",
      surfaceContainer: "#211F26",
      surfaceContainerHigh: "#2B2930",
      surfaceContainerHighest: "#36343B",
      outlineVariant: "#49454F",
    },
  },
  ochre: {
    light: {
      primary: "#7D5260",
      onPrimary: "#FFFFFF",
      primaryContainer: "#FFD8E4",
      onPrimaryContainer: "#31111D",
      secondary: "#6750A4",
      secondaryContainer: "#EADDFF",
      onSecondaryContainer: "#21005D",
      surface: "#FFF8F9",
      surfaceContainerLow: "#FAF1F4",
      surfaceContainer: "#F5EAEF",
      surfaceContainerHigh: "#EFE3E8",
      surfaceContainerHighest: "#E9DCE2",
      outlineVariant: "#D2C2C7",
    },
    dark: {
      primary: "#EFB8C8",
      onPrimary: "#492532",
      primaryContainer: "#633B48",
      onPrimaryContainer: "#FFD8E4",
      secondary: "#D0BCFF",
      secondaryContainer: "#4F378B",
      onSecondaryContainer: "#EADDFF",
      surface: "#181114",
      surfaceContainerLowest: "#120C0F",
      surfaceContainerLow: "#21191C",
      surfaceContainer: "#261D21",
      surfaceContainerHigh: "#30272B",
      surfaceContainerHighest: "#3B3136",
      outlineVariant: "#504348",
    },
  },
  sage: {
    light: {
      primary: "#386A20",
      onPrimary: "#FFFFFF",
      primaryContainer: "#B7F397",
      onPrimaryContainer: "#072100",
      secondary: "#55624C",
      secondaryContainer: "#D9E7CB",
      onSecondaryContainer: "#131F0D",
      surface: "#F8FAF2",
      surfaceContainerLow: "#F1F5EA",
      surfaceContainer: "#EBF0E3",
      surfaceContainerHigh: "#E5EADD",
      surfaceContainerHighest: "#DFE4D7",
      outlineVariant: "#C4C9BC",
    },
    dark: {
      primary: "#9CD67D",
      onPrimary: "#0F3900",
      primaryContainer: "#205107",
      onPrimaryContainer: "#B7F397",
      secondary: "#BDCBB0",
      secondaryContainer: "#3E4A36",
      onSecondaryContainer: "#D9E7CB",
      surface: "#11140E",
      surfaceContainerLowest: "#0C0F0A",
      surfaceContainerLow: "#191D16",
      surfaceContainer: "#1E221A",
      surfaceContainerHigh: "#282C24",
      surfaceContainerHighest: "#33372E",
      outlineVariant: "#43483E",
    },
  },
};

export function resolveMaterialColorTokens(
  seed: MaterialSeedId,
  mode: ThemeMode,
): MaterialColorTokens {
  const palette = SEED_PALETTES[seed];

  if (mode === "light") {
    return {
      primary: palette.light.primary,
      onPrimary: palette.light.onPrimary,
      primaryContainer: palette.light.primaryContainer,
      onPrimaryContainer: palette.light.onPrimaryContainer,
      secondary: palette.light.secondary,
      secondaryContainer: palette.light.secondaryContainer,
      onSecondaryContainer: palette.light.onSecondaryContainer,
      surface: palette.light.surface,
      onSurface: "#1D1B20",
      onSurfaceVariant: "#49454F",
      surfaceContainerLowest: "#FFFFFF",
      surfaceContainerLow: palette.light.surfaceContainerLow,
      surfaceContainer: palette.light.surfaceContainer,
      surfaceContainerHigh: palette.light.surfaceContainerHigh,
      surfaceContainerHighest: palette.light.surfaceContainerHighest,
      outline: "#79747E",
      outlineVariant: palette.light.outlineVariant,
      backdropScrim: "rgba(20, 18, 24, 0.44)",
      colorScheme: "light",
    };
  }

  if (mode === "amoled") {
    return {
      primary: palette.dark.primary,
      onPrimary: palette.dark.onPrimary,
      primaryContainer: palette.dark.primaryContainer,
      onPrimaryContainer: palette.dark.onPrimaryContainer,
      secondary: palette.dark.secondary,
      secondaryContainer: palette.dark.secondaryContainer,
      onSecondaryContainer: palette.dark.onSecondaryContainer,
      surface: "#000000",
      onSurface: "#E6E0E9",
      onSurfaceVariant: "#CAC4D0",
      surfaceContainerLowest: "#000000",
      surfaceContainerLow: "#0C0D10",
      surfaceContainer: "#13151A",
      surfaceContainerHigh: "#1A1D24",
      surfaceContainerHighest: "#232730",
      outline: "#938F99",
      outlineVariant: "#2E313B",
      backdropScrim: "rgba(0, 0, 0, 0.72)",
      colorScheme: "dark",
    };
  }

  return {
    primary: palette.dark.primary,
    onPrimary: palette.dark.onPrimary,
    primaryContainer: palette.dark.primaryContainer,
    onPrimaryContainer: palette.dark.onPrimaryContainer,
    secondary: palette.dark.secondary,
    secondaryContainer: palette.dark.secondaryContainer,
    onSecondaryContainer: palette.dark.onSecondaryContainer,
    surface: palette.dark.surface,
    onSurface: "#E6E0E9",
    onSurfaceVariant: "#CAC4D0",
    surfaceContainerLowest: palette.dark.surfaceContainerLowest,
    surfaceContainerLow: palette.dark.surfaceContainerLow,
    surfaceContainer: palette.dark.surfaceContainer,
    surfaceContainerHigh: palette.dark.surfaceContainerHigh,
    surfaceContainerHighest: palette.dark.surfaceContainerHighest,
    outline: "#938F99",
    outlineVariant: palette.dark.outlineVariant,
    backdropScrim: "rgba(10, 8, 14, 0.64)",
    colorScheme: "dark",
  };
}
