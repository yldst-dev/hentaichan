import { describe, expect, it } from "vitest";
import { resolveMaterialColorTokens } from "../domain/services/themeTokenResolver";

describe("resolveMaterialColorTokens", () => {
  it("resolves HentaiChan default Berry light palette", () => {
    const tokens = resolveMaterialColorTokens("berry", "light");
    expect(tokens.primary).toBe("#6750A4");
    expect(tokens.primaryContainer).toBe("#EADDFF");
    expect(tokens.tertiary).toBe("#386A20");
    expect(tokens.surface).toBe("#FEF7FF");
    expect(tokens.colorScheme).toBe("light");
  });

  it("resolves Berry dark palette", () => {
    const tokens = resolveMaterialColorTokens("berry", "dark");
    expect(tokens.surface).toBe("#141218");
    expect(tokens.primary).toBe("#D0BCFF");
    expect(tokens.colorScheme).toBe("dark");
  });

  it("switches primary accents across Ochre, Sage, and Ocean seeds", () => {
    const ochreDark = resolveMaterialColorTokens("ochre", "dark");
    const sageLight = resolveMaterialColorTokens("sage", "light");
    const oceanLight = resolveMaterialColorTokens("ocean", "light");
    expect(ochreDark.primary).toBe("#EFB8C8");
    expect(sageLight.primary).toBe("#386A20");
    expect(oceanLight.primary).toBe("#2F5DA8");
  });
});
