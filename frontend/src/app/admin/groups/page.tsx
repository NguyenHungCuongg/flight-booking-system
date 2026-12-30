import { Suspense } from "react";
import PageLoading from "@/components/page-loading";
import GroupList from "./group-list";

export const metadata = {
  title: "Nhóm người dùng | SkyLine Admin",
};

/** Màn hình quản lý nhóm người dùng động (spec §3.8). */
export default function AdminGroupsPage() {
  return (
    <Suspense fallback={<PageLoading />}>
      <GroupList />
    </Suspense>
  );
}
