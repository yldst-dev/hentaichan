import type { MaterialColorTokens } from "../../domain/entities/themePalette";

export function applyMaterialTokensToDocument(tokens: MaterialColorTokens): void {
  const root = document.documentElement;
  root.style.setProperty("--md-primary", tokens.primary);
  root.style.setProperty("--md-on-primary", tokens.onPrimary);
  root.style.setProperty("--md-primary-container", tokens.primaryContainer);
  root.style.setProperty("--md-on-primary-container", tokens.onPrimaryContainer);
  root.style.setProperty("--md-secondary", tokens.secondary);
  root.style.setProperty("--md-on-secondary", tokens.onSecondary);
  root.style.setProperty("--md-secondary-container", tokens.secondaryContainer);
  root.style.setProperty("--md-on-secondary-container", tokens.onSecondaryContainer);
  root.style.setProperty("--md-tertiary", tokens.tertiary);
  root.style.setProperty("--md-on-tertiary", tokens.onTertiary);
  root.style.setProperty("--md-tertiary-container", tokens.tertiaryContainer);
  root.style.setProperty("--md-on-tertiary-container", tokens.onTertiaryContainer);
  root.style.setProperty("--md-surface", tokens.surface);
  root.style.setProperty("--md-surface-dim", tokens.surfaceDim);
  root.style.setProperty("--md-surface-bright", tokens.surfaceBright);
  root.style.setProperty("--md-on-surface", tokens.onSurface);
  root.style.setProperty("--md-on-surface-variant", tokens.onSurfaceVariant);
  root.style.setProperty("--md-surface-container-lowest", tokens.surfaceContainerLowest);
  root.style.setProperty("--md-surface-container-low", tokens.surfaceContainerLow);
  root.style.setProperty("--md-surface-container", tokens.surfaceContainer);
  root.style.setProperty("--md-surface-container-high", tokens.surfaceContainerHigh);
  root.style.setProperty("--md-surface-container-highest", tokens.surfaceContainerHighest);
  root.style.setProperty("--md-outline", tokens.outline);
  root.style.setProperty("--md-outline-variant", tokens.outlineVariant);
  root.style.setProperty("--md-inverse-surface", tokens.inverseSurface);
  root.style.setProperty("--md-inverse-on-surface", tokens.inverseOnSurface);
  root.style.setProperty("--md-inverse-primary", tokens.inversePrimary);
  root.style.setProperty("--md-scrim", tokens.backdropScrim);
  root.style.colorScheme = tokens.colorScheme;
}
