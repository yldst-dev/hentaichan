export type MaterialSeedId = "berry" | "ochre" | "sage";

export type ThemeMode = "light" | "dark" | "amoled";

export interface MaterialSeedOption {
  readonly id: MaterialSeedId;
  readonly label: string;
  readonly description: string;
  readonly swatchLight: string;
  readonly swatchDark: string;
}

export interface ThemeModeOption {
  readonly id: ThemeMode;
  readonly label: string;
}

export interface MaterialColorTokens {
  readonly primary: string;
  readonly onPrimary: string;
  readonly primaryContainer: string;
  readonly onPrimaryContainer: string;
  readonly secondary: string;
  readonly secondaryContainer: string;
  readonly onSecondaryContainer: string;
  readonly surface: string;
  readonly onSurface: string;
  readonly onSurfaceVariant: string;
  readonly surfaceContainerLowest: string;
  readonly surfaceContainerLow: string;
  readonly surfaceContainer: string;
  readonly surfaceContainerHigh: string;
  readonly surfaceContainerHighest: string;
  readonly outline: string;
  readonly outlineVariant: string;
  readonly backdropScrim: string;
  readonly colorScheme: "light" | "dark";
}
