import fs from "node:fs";
import path from "node:path";
import { expect, test } from "@playwright/test";
import {
  cabinDisplayName,
  initialFareOverrides,
  suggestedPrice,
  type CabinClass,
} from "../src/lib/cabin-classes";

function htmlStepMatches(value: number, min: number, step: number): boolean {
  // Theo chuẩn HTML5 constraint validation: (value - min) phải là bội số nguyên của step.
  const ratio = (value - min) / step;
  return Math.abs(ratio - Math.round(ratio)) < 1e-6;
}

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

  test("initialFareOverrides pins every existing fare when multipliers are not ready (BR-86)", () => {
    const fares = [
      { fareFamilyId: 1, cabinClass: "ECONOMY", price: 1_500_000 },
      { fareFamilyId: 2, cabinClass: "BUSINESS", price: 3_750_000 },
    ];
    // Khi danh mục hệ số chưa tải xong: phải ghim nguyên giá cũ để không bị ghi đè ngầm.
    expect(initialFareOverrides(fares, 1_500_000, false, () => 1_500_000)).toEqual({
      1: 1_500_000,
      2: 3_750_000,
    });
    // Khi danh mục hệ số đã sẵn sàng: chỉ đánh dấu các gói khác giá gợi ý.
    expect(
      initialFareOverrides(
        fares,
        1_500_000,
        true,
        (f) => (f.cabinClass === "ECONOMY" ? 1_500_000 : 3_900_000),
      ),
    ).toEqual({
      2: 3_750_000,
    });
  });

  test("Phase 2 admin numeric inputs satisfy HTML5 step validation for realistic values", () => {
    const checks: { file: string; fieldName: string; samples: number[] }[] = [
      {
        file: "src/app/admin/cabin-classes/cabin-class-list.tsx",
        fieldName: 'name="priceMultiplier"',
        samples: [1.0, 1.4, 2.5, 4.0, 1.12],
      },
      {
        file: "src/app/admin/fare-families/fare-family-list.tsx",
        fieldName: 'name="priceMultiplier"',
        samples: [1.0, 1.12, 1.25],
      },
      {
        file: "src/app/admin/airlines/[code]/airline-detail.tsx",
        fieldName: 'name="priceMultiplier"',
        samples: [1.0, 1.12, 1.25],
      },
      {
        file: "src/app/admin/flights/new/flight-form.tsx",
        fieldName: 'name="basePrice"',
        samples: [1_000_000, 1_500_000, 1_290_000],
      },
      {
        file: "src/app/admin/flights/[id]/flight-detail.tsx",
        fieldName: 'name="basePrice"',
        samples: [1_000_000, 1_500_000, 1_290_000],
      },
      {
        file: "src/app/admin/flights/[id]/flight-detail.tsx",
        fieldName: "name={`fare_${f.fareFamilyId}`}",
        samples: [1_000_000, 3_600_000, 1_234_567],
      },
    ];

    for (const c of checks) {
      const src = fs.readFileSync(path.resolve(__dirname, "..", c.file), "utf8");
      const idx = src.indexOf(c.fieldName);
      expect(idx, `${c.file} missing ${c.fieldName}`).toBeGreaterThan(-1);
      const snippet = src.slice(idx, idx + 350);
      const minMatch = snippet.match(/min=\{([^}]+)\}/);
      const stepMatch = snippet.match(/step=\{([^}]+)\}/);
      expect(minMatch, `${c.file} ${c.fieldName} missing min`).not.toBeNull();
      expect(stepMatch, `${c.file} ${c.fieldName} missing step`).not.toBeNull();
      const min = Number(minMatch![1]);
      const step = Number(stepMatch![1]);
      for (const sample of c.samples) {
        expect(
          htmlStepMatches(sample, min, step),
          `${c.file} ${c.fieldName}: sample=${sample} fails HTML5 stepMismatch with min=${min}, step=${step}`,
        ).toBe(true);
      }
    }
  });
});
