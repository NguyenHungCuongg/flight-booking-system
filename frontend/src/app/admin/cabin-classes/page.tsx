import CabinClassList from "./cabin-class-list";

export const metadata = {
  title: "Quản lý hạng ghế | SkyLine Admin",
};

/** Màn hình quản lý danh mục Hạng ghế động & hệ số giá (spec §3.9). */
export default function AdminCabinClassesPage() {
  return <CabinClassList />;
}
