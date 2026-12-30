import type { MaterialColorTokens } from "../../domain/entities/themePalette";

export function applyMaterialTokensToDocument(tokens: MaterialColorTokens): void {
  const root = document.documentElement;
  root.style.setProperty("--md-primary", tokens.primary);
  root.style.setProperty("--md-on-primary", tokens.onPrimary);
  root.style.setProperty("--md-primary-container", tokens.primaryContainer);
  root.style.setProperty("--md-on-primary-container", tokens.onPrimaryContainer);
  root.style.setProperty("--md-secondary", tokens.secondary);
  root.style.setProperty("--md-secondary-container", tokens.secondaryContainer);
  root.style.setProperty("--md-on-secondary-container", tokens.onSecondaryContainer);
  root.style.setProperty("--md-surface", tokens.surface);
  root.style.setProperty("--md-on-surface", tokens.onSurface);
  root.style.setProperty("--md-on-surface-variant", tokens.onSurfaceVariant);
  root.style.setProperty("--md-surface-container-lowest", tokens.surfaceContainerLowest);
  root.style.setProperty("--md-surface-container-low", tokens.surfaceContainerLow);
  root.style.setProperty("--md-surface-container", tokens.surfaceContainer);
  root.style.setProperty("--md-surface-container-high", tokens.surfaceContainerHigh);
  root.style.setProperty("--md-surface-container-highest", tokens.surfaceContainerHighest);
  root.style.setProperty("--md-outline", tokens.outline);
  root.style.setProperty("--md-outline-variant", tokens.outlineVariant);
  root.style.setProperty("--md-scrim", tokens.backdropScrim);
  root.style.colorScheme = tokens.colorScheme;
}
