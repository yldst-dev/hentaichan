import type {
  MaterialColorTokens,
  MaterialSeedId,
  ThemeMode,
} from "../entities/themePalette";

interface SeedColorSet {
  readonly light: {
    readonly primary: string;
    readonly onPrimary: string;
    readonly primaryContainer: string;
    readonly onPrimaryContainer: string;
    readonly secondary: string;
    readonly onSecondary: string;
    readonly secondaryContainer: string;
    readonly onSecondaryContainer: string;
    readonly tertiary: string;
    readonly onTertiary: string;
    readonly tertiaryContainer: string;
    readonly onTertiaryContainer: string;
    readonly surface: string;
    readonly surfaceDim: string;
    readonly surfaceBright: string;
    readonly surfaceContainerLow: string;
    readonly surfaceContainer: string;
    readonly surfaceContainerHigh: string;
    readonly surfaceContainerHighest: string;
    readonly outlineVariant: string;
    readonly inverseSurface: string;
    readonly inverseOnSurface: string;
    readonly inversePrimary: string;
  };
  readonly dark: {
    readonly primary: string;
    readonly onPrimary: string;
    readonly primaryContainer: string;
    readonly onPrimaryContainer: string;
    readonly secondary: string;
    readonly onSecondary: string;
    readonly secondaryContainer: string;
    readonly onSecondaryContainer: string;
    readonly tertiary: string;
    readonly onTertiary: string;
    readonly tertiaryContainer: string;
    readonly onTertiaryContainer: string;
    readonly surface: string;
    readonly surfaceDim: string;
    readonly surfaceBright: string;
    readonly surfaceContainerLowest: string;
    readonly surfaceContainerLow: string;
    readonly surfaceContainer: string;
    readonly surfaceContainerHigh: string;
    readonly surfaceContainerHighest: string;
    readonly outlineVariant: string;
    readonly inverseSurface: string;
    readonly inverseOnSurface: string;
    readonly inversePrimary: string;
  };
}

const SEED_PALETTES: Record<MaterialSeedId, SeedColorSet> = {
  berry: {
    light: {
      primary: "#6750A4",
      onPrimary: "#FFFFFF",
      primaryContainer: "#EADDFF",
      onPrimaryContainer: "#21005D",
      secondary: "#7D5260",
      onSecondary: "#FFFFFF",
      secondaryContainer: "#FFD8E4",
      onSecondaryContainer: "#31111D",
      tertiary: "#386A20",
      onTertiary: "#FFFFFF",
      tertiaryContainer: "#B7F397",
      onTertiaryContainer: "#072100",
      surface: "#FEF7FF",
      surfaceDim: "#DED8E1",
      surfaceBright: "#FEF7FF",
      surfaceContainerLow: "#F7F2FA",
      surfaceContainer: "#F3EDF7",
      surfaceContainerHigh: "#ECE6F0",
      surfaceContainerHighest: "#E6E0E9",
      outlineVariant: "#CAC4D0",
      inverseSurface: "#322F35",
      inverseOnSurface: "#F5EFF7",
      inversePrimary: "#D0BCFF",
    },
    dark: {
      primary: "#D0BCFF",
      onPrimary: "#381E72",
      primaryContainer: "#4F378B",
      onPrimaryContainer: "#EADDFF",
      secondary: "#EFB8C8",
      onSecondary: "#492532",
      secondaryContainer: "#633B48",
      onSecondaryContainer: "#FFD8E4",
      tertiary: "#9CD67D",
      onTertiary: "#0F3900",
      tertiaryContainer: "#205107",
      onTertiaryContainer: "#B7F397",
      surface: "#141218",
      surfaceDim: "#141218",
      surfaceBright: "#3B383E",
      surfaceContainerLowest: "#0F0D13",
      surfaceContainerLow: "#1D1B20",
      surfaceContainer: "#211F26",
      surfaceContainerHigh: "#2B2930",
      surfaceContainerHighest: "#36343B",
      outlineVariant: "#49454F",
      inverseSurface: "#E6E0E9",
      inverseOnSurface: "#322F35",
      inversePrimary: "#6750A4",
    },
  },
  ochre: {
    light: {
      primary: "#7D5260",
      onPrimary: "#FFFFFF",
      primaryContainer: "#FFD8E4",
      onPrimaryContainer: "#31111D",
      secondary: "#6750A4",
      onSecondary: "#FFFFFF",
      secondaryContainer: "#EADDFF",
      onSecondaryContainer: "#21005D",
      tertiary: "#7C5635",
      onTertiary: "#FFFFFF",
      tertiaryContainer: "#FFDCC1",
      onTertiaryContainer: "#2E1500",
      surface: "#FFF8F9",
      surfaceDim: "#E2D7DA",
      surfaceBright: "#FFF8F9",
      surfaceContainerLow: "#FAF1F4",
      surfaceContainer: "#F5EAEF",
      surfaceContainerHigh: "#EFE3E8",
      surfaceContainerHighest: "#E9DCE2",
      outlineVariant: "#D2C2C7",
      inverseSurface: "#362E31",
      inverseOnSurface: "#FCEDF1",
      inversePrimary: "#EFB8C8",
    },
    dark: {
      primary: "#EFB8C8",
      onPrimary: "#492532",
      primaryContainer: "#633B48",
      onPrimaryContainer: "#FFD8E4",
      secondary: "#D0BCFF",
      onSecondary: "#381E72",
      secondaryContainer: "#4F378B",
      onSecondaryContainer: "#EADDFF",
      tertiary: "#EEBD94",
      onTertiary: "#48290C",
      tertiaryContainer: "#613F20",
      onTertiaryContainer: "#FFDCC1",
      surface: "#181114",
      surfaceDim: "#181114",
      surfaceBright: "#3F373A",
      surfaceContainerLowest: "#120C0F",
      surfaceContainerLow: "#21191C",
      surfaceContainer: "#261D21",
      surfaceContainerHigh: "#30272B",
      surfaceContainerHighest: "#3B3136",
      outlineVariant: "#504348",
      inverseSurface: "#ECE0E3",
      inverseOnSurface: "#362E31",
      inversePrimary: "#7D5260",
    },
  },
  sage: {
    light: {
      primary: "#386A20",
      onPrimary: "#FFFFFF",
      primaryContainer: "#B7F397",
      onPrimaryContainer: "#072100",
      secondary: "#55624C",
      onSecondary: "#FFFFFF",
      secondaryContainer: "#D9E7CB",
      onSecondaryContainer: "#131F0D",
      tertiary: "#386667",
      onTertiary: "#FFFFFF",
      tertiaryContainer: "#BBEBED",
      onTertiaryContainer: "#002021",
      surface: "#F8FAF2",
      surfaceDim: "#D8DBD3",
      surfaceBright: "#F8FAF2",
      surfaceContainerLow: "#F1F5EA",
      surfaceContainer: "#EBF0E3",
      surfaceContainerHigh: "#E5EADD",
      surfaceContainerHighest: "#DFE4D7",
      outlineVariant: "#C4C9BC",
      inverseSurface: "#2E312B",
      inverseOnSurface: "#EFF2E8",
      inversePrimary: "#9CD67D",
    },
    dark: {
      primary: "#9CD67D",
      onPrimary: "#0F3900",
      primaryContainer: "#205107",
      onPrimaryContainer: "#B7F397",
      secondary: "#BDCBB0",
      onSecondary: "#283420",
      secondaryContainer: "#3E4A36",
      onSecondaryContainer: "#D9E7CB",
      tertiary: "#A0CFD0",
      onTertiary: "#003738",
      tertiaryContainer: "#1E4E4F",
      onTertiaryContainer: "#BBEBED",
      surface: "#11140E",
      surfaceDim: "#11140E",
      surfaceBright: "#373A33",
      surfaceContainerLowest: "#0C0F0A",
      surfaceContainerLow: "#191D16",
      surfaceContainer: "#1E221A",
      surfaceContainerHigh: "#282C24",
      surfaceContainerHighest: "#33372E",
      outlineVariant: "#43483E",
      inverseSurface: "#E1E4DA",
      inverseOnSurface: "#2E312B",
      inversePrimary: "#386A20",
    },
  },
  ocean: {
    light: {
      primary: "#2F5DA8",
      onPrimary: "#FFFFFF",
      primaryContainer: "#D8E2FF",
      onPrimaryContainer: "#001A41",
      secondary: "#565E71",
      onSecondary: "#FFFFFF",
      secondaryContainer: "#DAE2F9",
      onSecondaryContainer: "#131C2B",
      tertiary: "#705574",
      onTertiary: "#FFFFFF",
      tertiaryContainer: "#FAD8FD",
      onTertiaryContainer: "#29132E",
      surface: "#F9F9FF",
      surfaceDim: "#D9D9E2",
      surfaceBright: "#F9F9FF",
      surfaceContainerLow: "#F3F3FA",
      surfaceContainer: "#EDEDF5",
      surfaceContainerHigh: "#E7E7EF",
      surfaceContainerHighest: "#E1E2EA",
      outlineVariant: "#C4C6D0",
      inverseSurface: "#2E3036",
      inverseOnSurface: "#F0F0F7",
      inversePrimary: "#ADC6FF",
    },
    dark: {
      primary: "#ADC6FF",
      onPrimary: "#002E69",
      primaryContainer: "#0C458F",
      onPrimaryContainer: "#D8E2FF",
      secondary: "#BFC6DC",
      onSecondary: "#283041",
      secondaryContainer: "#3F4759",
      onSecondaryContainer: "#DAE2F9",
      tertiary: "#DDBCE0",
      onTertiary: "#3F2844",
      tertiaryContainer: "#573E5C",
      onTertiaryContainer: "#FAD8FD",
      surface: "#111318",
      surfaceDim: "#111318",
      surfaceBright: "#37393E",
      surfaceContainerLowest: "#0C0E13",
      surfaceContainerLow: "#1A1B20",
      surfaceContainer: "#1E1F25",
      surfaceContainerHigh: "#282A2F",
      surfaceContainerHighest: "#33353A",
      outlineVariant: "#44474F",
      inverseSurface: "#E2E2E9",
      inverseOnSurface: "#2E3036",
      inversePrimary: "#2F5DA8",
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
      onSecondary: palette.light.onSecondary,
      secondaryContainer: palette.light.secondaryContainer,
      onSecondaryContainer: palette.light.onSecondaryContainer,
      tertiary: palette.light.tertiary,
      onTertiary: palette.light.onTertiary,
      tertiaryContainer: palette.light.tertiaryContainer,
      onTertiaryContainer: palette.light.onTertiaryContainer,
      surface: palette.light.surface,
      surfaceDim: palette.light.surfaceDim,
      surfaceBright: palette.light.surfaceBright,
      onSurface: "#1D1B20",
      onSurfaceVariant: "#49454F",
      surfaceContainerLowest: "#FFFFFF",
      surfaceContainerLow: palette.light.surfaceContainerLow,
      surfaceContainer: palette.light.surfaceContainer,
      surfaceContainerHigh: palette.light.surfaceContainerHigh,
      surfaceContainerHighest: palette.light.surfaceContainerHighest,
      outline: "#79747E",
      outlineVariant: palette.light.outlineVariant,
      inverseSurface: palette.light.inverseSurface,
      inverseOnSurface: palette.light.inverseOnSurface,
      inversePrimary: palette.light.inversePrimary,
      backdropScrim: "rgba(20, 18, 24, 0.44)",
      colorScheme: "light",
    };
  }

  return {
    primary: palette.dark.primary,
    onPrimary: palette.dark.onPrimary,
    primaryContainer: palette.dark.primaryContainer,
    onPrimaryContainer: palette.dark.onPrimaryContainer,
    secondary: palette.dark.secondary,
    onSecondary: palette.dark.onSecondary,
    secondaryContainer: palette.dark.secondaryContainer,
    onSecondaryContainer: palette.dark.onSecondaryContainer,
    tertiary: palette.dark.tertiary,
    onTertiary: palette.dark.onTertiary,
    tertiaryContainer: palette.dark.tertiaryContainer,
    onTertiaryContainer: palette.dark.onTertiaryContainer,
    surface: palette.dark.surface,
    surfaceDim: palette.dark.surfaceDim,
    surfaceBright: palette.dark.surfaceBright,
    onSurface: "#E6E0E9",
    onSurfaceVariant: "#CAC4D0",
    surfaceContainerLowest: palette.dark.surfaceContainerLowest,
    surfaceContainerLow: palette.dark.surfaceContainerLow,
    surfaceContainer: palette.dark.surfaceContainer,
    surfaceContainerHigh: palette.dark.surfaceContainerHigh,
    surfaceContainerHighest: palette.dark.surfaceContainerHighest,
    outline: "#938F99",
    outlineVariant: palette.dark.outlineVariant,
    inverseSurface: palette.dark.inverseSurface,
    inverseOnSurface: palette.dark.inverseOnSurface,
    inversePrimary: palette.dark.inversePrimary,
    backdropScrim: "rgba(10, 8, 14, 0.64)",
    colorScheme: "dark",
  };
}
