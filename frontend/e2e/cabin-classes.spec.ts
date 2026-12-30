import { expect, test } from "@playwright/test";
import {
  cabinDisplayName,
  suggestedPrice,
  type CabinClass,
} from "../src/lib/cabin-classes";

test.describe("cabin-classes pure helpers", () => {
  test("suggestedPrice multiplies base × cabin × fare and rounds half-up to 1,000 VND (min 1,000)", () => {
    expect(suggestedPrice(1_000_000, 3.0, 1.2)).toBe(3_600_000);
    expect(suggestedPrice(1_500_000, 1.0, 1.12)).toBe(1_680_000);
    expect(suggestedPrice(1_234_500, 1.0, 1.0)).toBe(1_235_000);
    expect(suggestedPrice(1_234_499, 1.0, 1.0)).toBe(1_234_000);
    expect(suggestedPrice(100, 1.0, 1.0)).toBe(1_000);
    expect(suggestedPrice(0, 1.0, 1.0)).toBe(0);
  });

  test("cabinDisplayName prefers snapshot name, then dynamic list, then fallback, then code", () => {
    const dynamic: CabinClass[] = [
      {
        code: "SKYBOSS",
        name: "SkyBoss VIP",
        description: "",
        priceMultiplier: 3.0,
        displayOrder: 5,
        active: true,
      },
    ];
    expect(cabinDisplayName("SKYBOSS", dynamic, "SkyBoss Cũ")).toBe("SkyBoss Cũ");
    expect(cabinDisplayName("SKYBOSS", dynamic)).toBe("SkyBoss VIP");
    expect(cabinDisplayName("ECONOMY", dynamic)).toBe("Phổ thông");
    expect(cabinDisplayName("UNKNOWN_CODE", dynamic)).toBe("UNKNOWN_CODE");
  });
});
