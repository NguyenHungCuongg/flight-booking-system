import { Suspense } from "react";
import PageLoading from "@/components/page-loading";
import FareFamilyList from "./fare-family-list";

export const metadata = {
  title: "Quản lý gói giá | SkyLine Admin",
};

/** Màn hình quản lý Gói giá toàn hệ thống (spec §3.10). */
export default function AdminFareFamiliesPage() {
  return (
    <Suspense fallback={<PageLoading />}>
      <FareFamilyList />
    </Suspense>
  );
}
