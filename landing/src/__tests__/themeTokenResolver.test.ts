import { describe, expect, it } from "vitest";
import { resolveMaterialColorTokens } from "../domain/services/themeTokenResolver";

describe("resolveMaterialColorTokens", () => {
  it("resolves HentaiChan default Berry light palette matching Color.kt", () => {
    const tokens = resolveMaterialColorTokens("berry", "light");
    expect(tokens.primary).toBe("#6750A4");
    expect(tokens.primaryContainer).toBe("#EADDFF");
    expect(tokens.surface).toBe("#FEF7FF");
    expect(tokens.surfaceContainer).toBe("#F3EDF7");
    expect(tokens.colorScheme).toBe("light");
  });

  it("applies pure black surfaces in AMOLED mode matching Theme.kt", () => {
    const tokens = resolveMaterialColorTokens("berry", "amoled");
    expect(tokens.surface).toBe("#000000");
    expect(tokens.surfaceContainerLowest).toBe("#000000");
    expect(tokens.surfaceContainerLow).toBe("#0C0D10");
    expect(tokens.surfaceContainer).toBe("#13151A");
    expect(tokens.primary).toBe("#D0BCFF");
    expect(tokens.colorScheme).toBe("dark");
  });

  it("switches primary accents cleanly across Ochre and Sage seeds", () => {
    const ochreDark = resolveMaterialColorTokens("ochre", "dark");
    const sageLight = resolveMaterialColorTokens("sage", "light");
    expect(ochreDark.primary).toBe("#EFB8C8");
    expect(sageLight.primary).toBe("#386A20");
    expect(sageLight.primaryContainer).toBe("#B7F397");
  });
});
