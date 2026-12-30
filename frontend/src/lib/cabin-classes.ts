import { useEffect, useState } from "react";
import { apiFetch, type Schemas } from "./api";

export type CabinClass = Schemas["CabinClassResponse"];

export const FALLBACK_CABINS: readonly CabinClass[] = [
  {
    code: "ECONOMY",
    name: "Phổ thông",
    description: "Hạng ghế tiêu chuẩn",
    priceMultiplier: 1.0,
    displayOrder: 1,
    active: true,
  },
  {
    code: "PREMIUM_ECONOMY",
    name: "Phổ thông đặc biệt",
    description: "Ghế rộng hơn và dịch vụ ưu tiên",
    priceMultiplier: 1.4,
    displayOrder: 2,
    active: true,
  },
  {
    code: "BUSINESS",
    name: "Thương gia",
    description: "Khoang thương gia với phòng chờ và hành lý ưu tiên",
    priceMultiplier: 2.5,
    displayOrder: 3,
    active: true,
  },
  {
    code: "FIRST",
    name: "Hạng nhất",
    description: "Khoang hạng nhất cao cấp nhất",
    priceMultiplier: 4.0,
    displayOrder: 4,
    active: true,
  },
];

let cachedActive: Promise<CabinClass[]> | undefined;

/** Xoá cache danh mục hạng ghế công khai sau khi Admin tạo/sửa/xoá. */
export function invalidateCabinClassesCache() {
  cachedActive = undefined;
}

/** Danh sách hạng ghế đang hoạt động cho tìm kiếm công khai (GET /api/cabin-classes). */
export function useCabinClasses() {
  const [cabins, setCabins] = useState<CabinClass[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    cachedActive ??= apiFetch<CabinClass[]>("/cabin-classes");
    let live = true;
    cachedActive.then(
      (list) => live && setCabins(list),
      () => {
        cachedActive = undefined;
        if (live) setFailed(true);
      },
    );
    return () => {
      live = false;
    };
  }, []);

  return {
    cabins: cabins ?? FALLBACK_CABINS,
    loaded: cabins !== null,
    failed,
  };
}

/**
 * Giá gợi ý theo công thức spec §3.11:
 * Giá cơ sở × Hệ số hạng ghế × Hệ số gói giá, làm tròn half-up đến hàng nghìn đồng (tối thiểu 1.000đ).
 */
export function suggestedPrice(
  basePrice: number,
  cabinMultiplier: number,
  fareMultiplier: number,
): number {
  if (!Number.isFinite(basePrice) || basePrice <= 0) return 0;
  const raw = basePrice * cabinMultiplier * fareMultiplier;
  // Thêm 1e-9 để tránh lỗi dấu phẩy động kiểu 1234.4999999999998 khi giá trị thật là 1234.5
  const thousands = Math.floor(raw / 1000 + 0.5 + 1e-9);
  return Math.max(1000, thousands * 1000);
}

/** Lấy tên hiển thị hạng ghế: ưu tiên tên snapshot, rồi danh sách động, rồi fallback, cuối cùng là mã code. */
export function cabinDisplayName(
  code: string,
  cabins?: readonly CabinClass[] | null,
  snapshotName?: string | null,
): string {
  if (snapshotName && snapshotName.trim()) return snapshotName;
  const hit =
    cabins?.find((c) => c.code === code) ??
    FALLBACK_CABINS.find((c) => c.code === code);
  return hit?.name ?? code;
}

/**
 * Khởi tạo map các gói giá đang được ghi đè thủ công khi mở modal Sửa chuyến bay (BR-86).
 * Nếu danh mục hệ số chưa tải xong hoặc lỗi (`!multipliersReady`), ghim toàn bộ giá hiện hành vào map
 * để tránh tự động ghi đè nhầm giá vé đang bán khi hệ số tải về sau đó.
 */
export function initialFareOverrides<
  T extends { fareFamilyId: number; cabinClass: string; price: number },
>(
  fares: readonly T[],
  _basePrice: number,
  multipliersReady: boolean,
  calcSuggested: (fare: T) => number,
): Record<number, number> {
  const overrides: Record<number, number> = {};
  for (const f of fares) {
    if (!multipliersReady || f.price !== calcSuggested(f)) {
      overrides[f.fareFamilyId] = f.price;
    }
  }
  return overrides;
}
