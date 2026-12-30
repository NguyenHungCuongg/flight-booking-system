import { expect, test } from "@playwright/test";
import type { User } from "../src/lib/api";
import {
  canAccessPath,
  firstAllowedRoute,
  hasPermission,
  requiredPermissionsForPath,
} from "../src/lib/permissions";

function makeUser(overrides: Partial<User>): User {
  return {
    id: 1,
    email: "u@test.local",
    fullName: "Test User",
    phone: "0900000000",
    roleId: 2,
    roleCode: "CUSTOM",
    roleName: "Tuỳ chỉnh",
    customer: false,
    status: "ACTIVE",
    permissions: [],
    createdAt: "2026-12-30T00:00:00Z",
    ...overrides,
  };
}

test.describe("permissions.ts pure helpers", () => {
  test("FLIGHT_MANAGE-only user can access /staff/flights and passenger manifest", () => {
    const flightMgr = makeUser({ permissions: ["FLIGHT_MANAGE"] });
    expect(requiredPermissionsForPath("/staff/flights/12/passengers")).toEqual([
      "FLIGHT_MANIFEST_VIEW",
      "FLIGHT_MANAGE",
    ]);
    expect(canAccessPath(flightMgr, "/staff/flights/12/passengers")).toBe(true);
    expect(canAccessPath(flightMgr, "/staff/flights")).toBe(true);
    expect(canAccessPath(flightMgr, "/admin/flights")).toBe(true);
    expect(canAccessPath(flightMgr, "/admin/vouchers")).toBe(false);
    expect(requiredPermissionsForPath("/admin/cabin-classes")).toEqual([
      "CABIN_CLASS_MANAGE",
    ]);
    expect(requiredPermissionsForPath("/admin/fare-families")).toEqual([
      "FARE_FAMILY_MANAGE",
    ]);
  });

  test("firstAllowedRoute picks first matching screen in sidebar order", () => {
    const accountant = makeUser({
      permissions: ["REPORT_VIEW", "BOOKING_MANAGE"],
    });
    expect(firstAllowedRoute(accountant)).toBe("/staff/bookings");

    const customer = makeUser({ customer: true, permissions: ["REPORT_VIEW"] });
    expect(hasPermission(customer, "REPORT_VIEW")).toBe(false);
    expect(firstAllowedRoute(customer)).toBe("/bookings");
  });
});
