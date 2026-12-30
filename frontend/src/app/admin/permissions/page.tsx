import { Suspense } from "react";
import PageLoading from "@/components/page-loading";
import PermissionMatrix from "./permission-matrix";

export const metadata = {
  title: "Phân quyền | SkyLine Admin",
};

/** Màn hình ma trận phân quyền động (spec §3.8). */
export default function AdminPermissionsPage() {
  return (
    <Suspense fallback={<PageLoading />}>
      <PermissionMatrix />
    </Suspense>
  );
}
