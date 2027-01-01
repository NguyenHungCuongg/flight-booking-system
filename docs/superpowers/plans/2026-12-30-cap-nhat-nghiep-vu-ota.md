# Nâng cấp nghiệp vụ OTA, phân quyền động & tìm kiếm Dashboard — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Nâng cấp toàn diện hệ thống bán vé máy bay theo mô hình đại lý OTA thực tế (doanh thu đại lý + đối soát hãng bay + voucher theo bên tài trợ + sổ hạch toán `financial_entries`), phân quyền động với giao diện quản trị thống nhất, hạng ghế/gói giá động theo cơ chế giá cơ sở × hệ số, định danh hành khách (CCCD/Hộ chiếu/Giấy khai sinh) kèm chặn chồng lịch bay, và tìm kiếm nhanh trên toàn bộ các trang quản lý.

**Architecture:** Giữ nguyên kiến trúc Spring Boot 4 / Spring Modulith monolith (không phụ thuộc vòng, `common` OPEN, mọi thay đổi schema qua Flyway `V2`–`V5` với `ddl-auto=validate`) và Next.js 16 App Router (`DESIGN.md` tokens, `npm run gen:api` sinh `api-types.ts`). Phân quyền chi tiết chạy qua `@RequirePermission` (module `common`) kết hợp `AccessControlInterceptor` (module `identity`) đọc trực tiếp trạng thái tài khoản, `role_id` và quyền hiện hành từ DB ở mỗi request để thay đổi có hiệu lực tức thì. Kế toán OTA dùng bảng sổ bất biến `financial_entries` (ghi đồng bộ trong transaction xuất vé / đổi chuyến / hoàn vé) kèm ràng buộc DB `agency_net_revenue + airline_net_payable = customer_net_amount` để mọi kỳ báo cáo cân bằng tuyệt đối.

**Tech Stack:** Java 21, Spring Boot 4, Spring Modulith 2, Spring Security 7, PostgreSQL 18, Flyway, Testcontainers, JUnit 5 / MockMvc, Next.js 16, React, TypeScript, Tailwind CSS, openapi-typescript, Playwright.

**Spec:** [2026-12-30-cap-nhat-nghiep-vu-ota-design.md](file:///f:/UIT/Flight%20Booking%20System/docs/superpowers/specs/2026-12-30-cap-nhat-nghiep-vu-ota-design.md)

## Global Constraints

- Phạm vi chỉ gồm `backend/`, `frontend/`, `docs/` và test; **không** chạm `agent/` và `report/`.
- Không sửa `V1__init.sql`; mọi thay đổi DDL đi qua migration mới (`V2`–`V5`) trong `backend/src/main/resources/db/migration/`; `ModularityTest` và `MigrationTest` phải luôn xanh.
- Tiền tệ là `BIGINT`/`long` VND; làm tròn half-up cho giá vé trẻ em/em bé và hoa hồng; làm tròn xuống cho giảm giá voucher `%` và phân bổ theo chiều; làm tròn half-up đến `1.000đ` (tối thiểu `1.000đ`) cho giá gợi ý từ hệ số.
- Thứ tự khóa toàn cục `flights → payments → bookings → refund_requests/reschedules → flight_cabins → vouchers` phải giữ nguyên; khóa advisory cho hành khách chạy theo thứ tự tăng dần `(id_type, id_number)` trước khi kiểm tra chồng lịch bay.
- Next.js 16 Cache Components: không gọi `new Date()`, `Date.now()`, `Math.random()` trong lúc render; chỉ dùng role tokens từ `DESIGN.md` / `globals.css`, không hardcode hex; sinh lại `frontend/src/lib/api-types.ts` bằng `npm run gen:api` sau mỗi thay đổi contract API.
- Toàn bộ UI, thông báo lỗi, comment và tài liệu mới bằng tiếng Việt.
- Test integration dùng `@IntegrationTest`, gửi CSRF qua `TestCsrf.csrf(mvc)`, đăng nhập qua `TestUsers.loggedIn(...)`.

## Review Focus

1. **Session cũ sau khi đổi vai trò hoặc thu hồi quyền:** Tài khoản nội bộ đang giữ `JSESSIONID` hợp lệ nhưng Admin vừa đổi nhóm hoặc bỏ tick quyền trên ma trận → request kế tiếp phải đọc `role_id` và quyền mới nhất từ DB (không tin `roleId` lưu trong `HttpSession`) và trả `403` ngay — kiểm chứng ở **Task 1**.
2. **Hạng ghế bị ngừng kích hoạt vẫn còn chuyến/booking cũ:** Khi Admin đặt `cabin_classes.active = false` cho một hạng ghế đã dùng, tìm kiếm khách hàng và form tạo chuyến mới phải ẩn hạng đó, nhưng booking đã xuất vé và thao tác hoàn/đổi trên chuyến cũ vẫn hiển thị đúng `cabin_class_name` đã snapshot và chạy bình thường — kiểm chứng ở **Task 3 & Task 4**.
3. **Chuẩn hóa giấy tờ định danh chống lách chặn trùng lịch bay:** Nhập `" 0792 0001 2345 "` vs `"079200012345"` hoặc `"b1234567"` vs `"B1234567"` phải chuẩn hóa giống hệt nhau trước khi validate, lưu DB, kiểm tra trùng trong booking và kiểm tra chồng lịch bay — kiểm chứng ở **Task 5**.
4. **Booking khứ hồi khác hãng áp voucher do hãng tài trợ (`AIRLINE`):** Chiều đi `VN` + chiều về `VJ` áp mã `VN150K` (`funded_by = 'AIRLINE'`, `airline_code = 'VN'`) → điều kiện `min_order_amount` và mức giảm chỉ tính trên `fare_total` của chiều `VN`, phân bổ `0` cho `VJ`, và tiền đối soát trả `VJ` không bị ảnh hưởng một đồng nào — kiểm chứng ở **Task 7 & Task 8**.
5. **Tham số tìm kiếm biên trên Dashboard (`fromDate > toDate`, ký tự wildcard `%`/`_`):** Truyền `fromDate > toDate` vào `/api/staff/flights` phải trả `400 VALIDATION_FAILED`, và tìm `q = "%"` hoặc `"_"` trên `/api/staff/flights` và `/api/staff/bookings` phải escape ký tự wildcard `ILIKE` để không trả nhầm toàn bộ bảng — kiểm chứng ở **Task 10**.

---

## Phase 1: Phân quyền động (Dynamic RBAC) & Giao diện quản trị thống nhất _(Hoàn thành — `a2fc9b9`, `fa14dd8`, `85b916f`, `e39fd66`)_

### Task 1: Backend Dynamic RBAC (`V2`), `AccessControlInterceptor` & `@RequirePermission`

**Files:**

- Create: `backend/src/main/resources/db/migration/V2__dynamic_rbac.sql`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/common/PermissionCode.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/common/RequirePermission.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/RoleEntity.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/PermissionEntity.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/infra/RoleRepository.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/infra/PermissionRepository.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/RoleService.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/PermissionService.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/AdminRoleController.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/AdminPermissionController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/common/CurrentUser.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/common/web/SecurityConfig.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/User.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/AccountService.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/LockedAccountInterceptor.java` (rename/upgrade to `AccessControlInterceptor.java`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/AuthController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/MeController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/AdminUserController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/UserResponse.java`
- Modify: All existing staff/admin controllers (`AdminSettingsController`, `AdminAirportController`, `AdminAirlineController`, `AdminFareFamilyController`, `AdminBaggageOptionController`, `FlightController`, `AdminVoucherController`, `StaffBookingController`, `StaffRefundController`, `AdminReportController`) to add `@RequirePermission(...)`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/identity/web/DynamicRbacTest.java`
- Test (update): `backend/src/test/java/vn/edu/uit/flightbooking/TestUsers.java`, `backend/src/test/java/vn/edu/uit/flightbooking/common/web/SecurityConfigTest.java`, `backend/src/test/java/vn/edu/uit/flightbooking/identity/web/AdminUserControllerTest.java`

**Interfaces:**

- Consumes: `common.BusinessException`, `common.ErrorCode`, `identity.UserRepository`
- Produces:
  - `common.PermissionCode` (14 enum values: `USER_MANAGE`, `ROLE_MANAGE`, `PERMISSION_MANAGE`, `SETTINGS_MANAGE`, `AIRPORT_MANAGE`, `AIRLINE_MANAGE`, `CABIN_CLASS_MANAGE`, `FARE_FAMILY_MANAGE`, `FLIGHT_MANAGE`, `VOUCHER_MANAGE`, `REPORT_VIEW`, `BOOKING_MANAGE`, `REFUND_MANAGE`, `FLIGHT_MANIFEST_VIEW`)
  - `@RequirePermission(PermissionCode[] value)` (OR semantics when multiple codes passed, e.g. `GET /api/staff/flights` allows `{FLIGHT_MANIFEST_VIEW, FLIGHT_MANAGE}`)
  - `common.CurrentUser(long id, long roleId, String roleCode, boolean customer)`
  - `UserResponse(long id, String email, String fullName, String phone, long roleId, String roleCode, String roleName, boolean customer, UserStatus status, List<String> permissions, Instant createdAt)`
  - Endpoints:
    - `GET/POST /api/admin/roles`, `PUT/DELETE /api/admin/roles/{id}` (`@RequirePermission(ROLE_MANAGE)`)
    - `GET /api/admin/permissions` (returns `{ permissions: PermissionItem[], roles: RoleMatrixColumn[] }`), `PUT /api/admin/permissions` (`@RequirePermission(PERMISSION_MANAGE)`, body `{ roleId, permissionCode, granted }`)

- [x] **Step 1: Write failing integration tests in `DynamicRbacTest.java`**
      Assert:
  1. `adminCanCreateCustomRoleAndAssignPermissions`: Admin creates role `PROMO_MGR` (_Quản lý khuyến mãi_), grants `VOUCHER_MANAGE` + `REPORT_VIEW`, creates user with that role → `GET /api/me` returns exact `roleCode`, `roleName`, `customer=false`, `permissions=["VOUCHER_MANAGE","REPORT_VIEW"]`; `GET /api/admin/vouchers` returns 200; `GET /api/admin/airports` returns 403 `FORBIDDEN`.
  2. `revokingPermissionOrChangingRoleAppliesImmediatelyOnExistingSession` _(Review Focus #1)_: While `PROMO_MGR` user holds an active session, Admin revokes `REPORT_VIEW` via `PUT /api/admin/permissions` → next `GET /api/admin/reports/cash-flow` with same session returns 403; Admin then changes user's `roleId` to a role with `AIRPORT_MANAGE` → next `GET /api/admin/airports` with same session returns 200.
  3. `coreAdminPermissionsCannotBeUncheckedAndSystemOrInUseRolesCannotBeDeleted`: `PUT /api/admin/permissions` unchecking `PERMISSION_MANAGE`/`ROLE_MANAGE`/`USER_MANAGE` on `ADMIN` returns 409 `INVALID_STATE`; deleting `STAFF`/`ADMIN` returns 409 `INVALID_STATE`; deleting custom role still assigned to a user returns 409 `RESOURCE_IN_USE`.
  4. `nonAdminWithUserOrPermissionManageCannotEscalatePrivileges`: Custom role granted `USER_MANAGE` + `PERMISSION_MANAGE` cannot edit/lock/delete an `ADMIN` user (403), cannot assign `ADMIN` role (403), cannot toggle any permission on `ADMIN` column (403), cannot grant a permission they do not possess (403), and cannot revoke `PERMISSION_MANAGE` from their own role (409).
  5. `lastActiveAdminCannotBeLockedOrDemoted`: Locking or demoting the only active `ADMIN` account returns 409 `INVALID_STATE`.

- [x] **Step 2: Run test to verify it fails**
      Run: `cd backend; ./mvnw test -Dtest=DynamicRbacTest`
      Expected: FAIL (missing `PermissionCode`, controllers, and migration).

- [x] **Step 3: Write `V2__dynamic_rbac.sql`**
      Create tables `roles`, `permissions`, `role_permissions`; seed 3 system roles (`CUSTOMER` with `is_customer=true, is_system=true`, `STAFF` with `is_system=true`, `ADMIN` with `is_admin=true, is_system=true`), all 14 `permissions` (with `locked_for_admin=true` for `USER_MANAGE`, `ROLE_MANAGE`, `PERMISSION_MANAGE`), default `role_permissions` (`ADMIN` gets all 14; `STAFF` gets `BOOKING_MANAGE`, `REFUND_MANAGE`, `FLIGHT_MANIFEST_VIEW`); add `users.role_id`, backfill from `users.role`, set `NOT NULL`, add FK `REFERENCES roles(id)`, drop old `users.role` column.

- [x] **Step 4: Implement `PermissionCode`, `@RequirePermission`, `CurrentUser`, and `SecurityConfig` in `common`**
      Update `SecurityConfig`: `/api/bookings/**` and `/api/reschedules/**` require `hasRole("CUSTOMER")`; `/api/staff/**` and `/api/admin/**` require authenticated non-customer (remove `RoleHierarchy` hardcoding `ADMIN > STAFF`).

- [x] **Step 5: Implement `RoleEntity`, `PermissionEntity`, `RoleService`, `PermissionService`, `AccessControlInterceptor`, and controllers in `identity`**
      In `AccessControlInterceptor`: on every authenticated `/api/**` request, load `(status, roleId, isAdmin, isCustomer)` live from DB by `user.id()`; if `LOCKED` invalidate session & throw `ACCOUNT_LOCKED`; if request path starts with `/api/staff/` or `/api/admin/`, reject if `isCustomer` (403), load live `Set<PermissionCode>` for live `roleId`, read `@RequirePermission` from handler method/class (deny-by-default if absent on `/api/staff/**` or `/api/admin/**`), and throw `FORBIDDEN` if none match. Enforce all anti-escalation and last-active-admin rules in `AccountService`, `RoleService`, `PermissionService`.

- [x] **Step 6: Annotate all existing `/api/staff/**`and`/api/admin/**`controllers with`@RequirePermission`and update`TestUsers` + existing security/user tests**
      Map every existing staff/admin endpoint to its exact `PermissionCode` from spec §3.6. Grant read-only cross-screen lookup permissions so single-permission roles never hit 403 on dropdowns: `GET /api/staff/flights` accepts `{FLIGHT_MANIFEST_VIEW, FLIGHT_MANAGE}`, `GET /api/admin/roles` accepts `{ROLE_MANAGE, USER_MANAGE}`, `GET /api/admin/airlines/{code}/fare-families` accepts `{FARE_FAMILY_MANAGE, AIRLINE_MANAGE, FLIGHT_MANAGE}`.

- [x] **Step 7: Run full backend verification**
      Run: `cd backend; ./mvnw verify`
      Expected: All unit, integration, and `ModularityTest` tests PASS.

- [x] **Step 8: Commit**
  ```bash
  git add backend/
  git commit -m "feat(rbac): add dynamic roles, permission matrix and live access control interceptor"
  ```

---

### Task 2: Frontend Unified Workspace Sidebar, `/admin/groups`, `/admin/permissions` & Dynamic Users UI

**Files:**

- Create: `frontend/src/components/workspace-shell.tsx`
- Create: `frontend/src/lib/permissions.ts`
- Create: `frontend/src/app/admin/groups/page.tsx`
- Create: `frontend/src/app/admin/groups/group-list.tsx`
- Create: `frontend/src/app/admin/permissions/page.tsx`
- Create: `frontend/src/app/admin/permissions/permission-matrix.tsx`
- Modify: `frontend/src/lib/api.ts` (update `User`, `homeOf(user)`, `safeNext(next, user)`)
- Modify: `frontend/src/lib/api-types.ts` (regenerated via `npm run gen:api`)
- Modify: `frontend/src/components/user-menu.tsx`
- Modify: `frontend/src/app/admin/admin-ui.tsx` (`AdminPage` delegates to `WorkspaceShell`)
- Modify: `frontend/src/app/staff/staff-ui.tsx` (`StaffPage` delegates to `WorkspaceShell`)
- Modify: `frontend/src/app/admin/users/user-list.tsx` (dynamic role dropdown, filter, anti-escalation hiding of `ADMIN` option for non-admin actors)
- Modify: `frontend/src/app/(auth)/login/page.tsx` & callers of `homeOf` / `safeNext`
- Modify: `frontend/e2e/smoke.spec.ts` (add `/admin/groups`, `/admin/permissions` to `PROTECTED`)

**Interfaces:**

- Consumes: Task 1 APIs (`GET /api/me`, `/api/admin/roles`, `/api/admin/permissions`, `/api/admin/users`)
- Produces:
  - `lib/permissions.ts`: `NAV_GROUPS` (ordered navigation registry with `permission`, `href`, `label`, `group`), `hasPermission(user, perm)`, `firstAllowedRoute(user)`
  - `WorkspaceShell({ requiredPermission?, children })`: renders left sidebar (grouped: _Vận hành_, _Danh mục & Lịch bay_, _Kinh doanh_, _Quản trị_, hiding empty groups) + mobile drawer + forbidden guard view when user lacks `requiredPermission`

- [x] **Step 1: Regenerate OpenAPI types**
      Start backend (`dev` profile) if not running, run `cd frontend; npm run gen:api`. Verify `UserResponse`, `RoleResponse`, `PermissionMatrixResponse` appear in `src/lib/api-types.ts`.

- [x] **Step 2: Implement `frontend/src/lib/permissions.ts` and update `frontend/src/lib/api.ts` & `user-menu.tsx`**
      Define ordered `NAV_GROUPS` matching spec §3.8; update `homeOf(user)` to return `"/bookings"` when `user.customer`, else `firstAllowedRoute(user)` (fallback `"/account"`).

- [x] **Step 3: Build `WorkspaceShell` and wire `AdminPage` & `StaffPage` to it**
      Keep `DESIGN.md` tokens (`bg-paper`, `bg-surface`, `border-line`, `text-ink`, `text-muted`, `bg-accent-soft`, `text-accent`). Pass each screen's required `PermissionCode` so unauthorized direct URL visits render a clear Vietnamese access-denied panel with a button back to `firstAllowedRoute(user)`.

- [x] **Step 4: Build `/admin/groups` (`group-list.tsx`) and `/admin/permissions` (`permission-matrix.tsx`)**
      `/admin/permissions` matches the ExamFlow reference: fixed columns `Chức năng` and `Màn hình`, dynamic columns per internal role, instant checkbox save via `PUT /api/admin/permissions` with optimistic rollback on error, locked checkbox + lock icon on the 3 core `Quản trị viên` permissions (and read-only `Quản trị viên` column for non-admin actors), and exact Vietnamese footer note from spec §3.8.

- [x] **Step 5: Update `/admin/users/user-list.tsx` to load roles dynamically from `/api/admin/roles`**
      Support creating/editing internal users with any dynamic role; prevent changing `CUSTOMER` users' role; hide `ADMIN` option when current user is not `ADMIN`.

- [x] **Step 6: Verify frontend lint & build**
      Run: `cd frontend; npm run lint; npm run build`
      Expected: Zero lint errors, clean production build.

- [x] **Step 7: Commit**
  ```bash
  git add frontend/
  git commit -m "feat(ui): add unified permission-driven workspace shell, groups and permission matrix"
  ```

---

## Phase 2: Hạng ghế động, Gói giá động & Cơ chế giá cơ sở theo hệ số _(Hoàn thành)_

### Task 3: Backend Dynamic `cabin_classes`, `fare_families` Multipliers/Benefits & `flights.base_price` (`V3`)

**Files:**

- Create: `backend/src/main/resources/db/migration/V3__dynamic_cabin_and_pricing_multipliers.sql`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/domain/CabinClassEntity.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/infra/CabinClassRepository.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/domain/CabinClassService.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/web/AdminCabinClassController.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/web/CabinClassResponse.java`
- Delete or deprecate: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/CabinClass.java` (replace enum usages with validated `String`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/CatalogApi.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/domain/FareFamily.java`, `FareFamilyFields.java`, `FareFamilyService.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/web/CatalogController.java`, `AdminFareFamilyController.java`, `FareFamilyResponse.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/flight/FlightApi.java`, `FlightSearch.java`, `flight/domain/FlightService.java`, `FlightQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/BookingApi.java`, `booking/domain/QuoteService.java`, `BookingService.java`, `BookingQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/aftersales/domain/RescheduleOptions.java`, `CustomerReschedules.java`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/catalog/web/CabinClassControllerTest.java`
- Test (update): `FareFamilyControllerTest`, `CreateFlightTest`, `FlightSearchTest`, `BookingQuoteTest`, `BookingHoldTest`

**Interfaces:**

- Consumes: Task 1 `@RequirePermission(CABIN_CLASS_MANAGE | FARE_FAMILY_MANAGE | FLIGHT_MANAGE)`
- Produces:
  - `GET /api/cabin-classes` (public, active only, ordered by `displayOrder, code`)
  - `GET /api/admin/cabin-classes` (`{CABIN_CLASS_MANAGE, FARE_FAMILY_MANAGE, FLIGHT_MANAGE}`), `POST /api/admin/cabin-classes`, `PUT/DELETE /api/admin/cabin-classes/{code}` (`CABIN_CLASS_MANAGE`)
  - `GET /api/admin/fare-families?airline=&cabinClass=&active=&q=` (`{FARE_FAMILY_MANAGE, FLIGHT_MANAGE}`)
  - `CatalogApi.cabinClass(String code) -> Optional<CabinClassRef(String code, String name, BigDecimal priceMultiplier, boolean active)>`
  - `CatalogApi.suggestedPrice(long basePrice, BigDecimal cabinMultiplier, BigDecimal fareMultiplier) -> long` (half-up to nearest `1_000`, min `1_000`)
  - `FlightService.NewFlights` / `FlightChanges` accept `basePrice` (`> 0`); `FlightDetail` returns `basePrice` and per-fare `price`

- [x] **Step 1: Write failing tests in `CabinClassControllerTest.java` and `CreateFlightTest.java`**
      Assert:
  1. `crudCustomCabinClassAndUseInFareFamilyAndFlight`: Create cabin `SKYBOSS` (`name="SkyBoss"`, `priceMultiplier=3.00`, `displayOrder=5`), create fare family `SkyBoss Flex` (`priceMultiplier=1.20`, `benefits="Phòng chờ VIP"`), create flight with `basePrice=1_000_000` and suggested price `3_600_000`, search with `cabinClass=SKYBOSS` finds flight, and `DELETE /api/admin/cabin-classes/SKYBOSS` returns 409 `RESOURCE_IN_USE`.
  2. `deactivatedCabinClassHiddenFromPublicSearchButPreservedOnExistingBookings` _(Review Focus #2)_: After booking & issuing on `SKYBOSS`, Admin sets `active=false` on `SKYBOSS` → `GET /api/cabin-classes` excludes `SKYBOSS`, new flight creation rejects `SKYBOSS`, while existing booking detail still returns `cabinClassName="SkyBoss"` and `benefits="Phòng chờ VIP"` and refund/reschedule works.
  3. `fareFamilyGlobalListFiltersByAirlineCabinStatusAndQuery`: `GET /api/admin/fare-families?airline=VN&cabinClass=ECONOMY&q=Flex` returns only matching fare families.

- [x] **Step 2: Run tests to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=CabinClassControllerTest`
      Expected: FAIL.

- [x] **Step 3: Write `V3__dynamic_cabin_and_pricing_multipliers.sql`**
      Create `cabin_classes` and seed `ECONOMY (1.00)`, `PREMIUM_ECONOMY (1.40)`, `BUSINESS (2.50)`, `FIRST (4.00)`; drop fixed `CHECK (cabin_class IN ...)` on `fare_families`, `flight_cabins`, `booking_journeys` and add FK `REFERENCES cabin_classes(code)`; add `fare_families.(price_multiplier, benefits)`, `flights.base_price` (backfill from min `flight_fares.price` or `1000000`), `booking_journeys.(cabin_class_name, benefits)` (backfill `cabin_class_name` from `cabin_classes.name`).

- [x] **Step 4: Implement `CabinClassService`, `AdminCabinClassController`, `CatalogController`, `CatalogApi`, and update `FareFamily`, `Flight`, `Booking`, `Aftersales` to use dynamic `cabin_class` String codes + `base_price` + snapshots**
      Validate `cabinClass` active on create; enforce `RESOURCE_IN_USE` on delete when referenced by `fare_families` or `flight_cabins`.

- [x] **Step 5: Run full backend verification**
      Run: `cd backend; ./mvnw verify`
      Expected: PASS (including `ModularityTest`).

- [x] **Step 6: Commit**
  ```bash
  git add backend/
  git commit -m "feat(catalog): add dynamic cabin classes, fare family multipliers/benefits and flight base price"
  ```

---

### Task 4: Frontend `/admin/cabin-classes`, `/admin/fare-families`, Dynamic Cabin Filters & Base-Price Auto-Pricing Form

**Files:**

- Create: `frontend/src/lib/cabin-classes.ts` (`useCabinClasses()` hook fetching `/cabin-classes`)
- Create: `frontend/src/app/admin/cabin-classes/page.tsx`
- Create: `frontend/src/app/admin/cabin-classes/cabin-class-list.tsx`
- Create: `frontend/src/app/admin/fare-families/page.tsx`
- Create: `frontend/src/app/admin/fare-families/fare-family-list.tsx`
- Modify: `frontend/src/lib/api-types.ts` (regenerated via `npm run gen:api`)
- Modify: `frontend/src/components/landing/search-dock.tsx` & `frontend/src/app/flights/search-bar.tsx` (load cabin classes dynamically)
- Modify: `frontend/src/app/flights/results.tsx` & `frontend/src/app/bookings/[code]/booking-body.tsx` (display `cabinClassName` and `benefits`)
- Modify: `frontend/src/app/admin/flights/new/flight-form.tsx` & `frontend/src/app/admin/flights/[id]/flight-detail.tsx` (`basePrice` input + auto-calculated suggested prices `roundTo1000(basePrice * cabinMult * fareMult)` + manual override badge + "Áp lại giá theo hệ số" button)
- Modify: `frontend/src/app/admin/airlines/[code]/airline-detail.tsx` (support `priceMultiplier` & `benefits` + link to `/admin/fare-families`)
- Modify: `frontend/e2e/smoke.spec.ts` (add `/admin/cabin-classes`, `/admin/fare-families`)

**Interfaces:**

- Consumes: Task 3 APIs (`GET /api/cabin-classes`, `/api/admin/cabin-classes`, `/api/admin/fare-families`, `/api/admin/flights`)
- Produces: Top-level CRUD screens for Cabin Classes & Fare Families, dynamic cabin dropdowns everywhere, and base-price multiplier calculator in Flight Form

- [x] **Step 1: Regenerate OpenAPI types (`npm run gen:api`)**
- [x] **Step 2: Create `lib/cabin-classes.ts` and replace hardcoded 4-cabin arrays in Landing, `/flights`, `/admin/airlines/[code]`, and `lib/staff.ts`**
- [x] **Step 3: Build `/admin/cabin-classes` (`cabin-class-list.tsx`) and `/admin/fare-families` (`fare-family-list.tsx`)**
      Include create/edit modal, active toggle, delete with `RESOURCE_IN_USE` error feedback, and filters (airline, cabin class, status, keyword).
- [x] **Step 4: Upgrade `/admin/flights/new/flight-form.tsx` and `/admin/flights/[id]/flight-detail.tsx`**
      Add `Giá cơ sở (VND)` field; auto-populate fare prices using `Math.max(1000, Math.round((basePrice * cabinMult * fareMult) / 1000) * 1000)`; track manually overridden fare IDs with a `"Tùy chỉnh"` badge and a `"Áp lại giá theo hệ số"` button.
- [x] **Step 5: Display `cabinClassName` and `benefits` on flight results and booking detail**
- [x] **Step 6: Run frontend lint & build**
      Run: `cd frontend; npm run lint; npm run build`
      Expected: PASS.
- [x] **Step 7: Commit**
  ```bash
  git add frontend/
  git commit -m "feat(ui): add dynamic cabin classes, fare families management and base-price auto-pricing"
  ```

---

## Phase 3: Định danh hành khách & Chặn trùng lịch bay _(Hoàn thành)_

### Task 5: Backend Passenger Identity (`V4`), Overlap Detection + Advisory Lock & Reschedule Check

**Files:**

- Create: `backend/src/main/resources/db/migration/V4__passenger_identity_and_overlap.sql`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/DocumentType.java` (`CCCD`, `PASSPORT`, `BIRTH_CERT`)
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/PassengerOverlapGuard.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/common/ErrorCode.java` (add `PASSENGER_SCHEDULE_CONFLICT(HttpStatus.CONFLICT)`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/common/SettingKey.java` (add `BOOKING_PASSENGER_OVERLAP_BUFFER_MINUTES("booking.passenger_overlap_buffer_minutes", 0, 360)`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/BookingRequest.java`, `PassengerRules.java`, `QuoteService.java`, `BookingService.java`, `BookingQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/BookingApi.java` (expose `checkPassengerOverlapForReschedule(long bookingId, long excludeJourneyId, List<TimeWindow> newSegments)` and include identity in `IssuedTicket` / manifest)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/flight/domain/FlightQueries.java` (include `idType`, `idNumber` in passenger manifest)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/aftersales/domain/CustomerReschedules.java` (call `BookingApi.checkPassengerOverlapForReschedule(...)` before holding new reschedule segments)
- Modify: `backend/src/main/resources/templates/mail/ticket.html` (show passenger ID type & number)
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/booking/domain/PassengerRulesTest.java`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/booking/BookingOverlapTest.java`
- Test (update): `TestBookings.java`, `BookingQuoteTest.java`, `BookingHoldTest.java`, `RescheduleTest.java`

**Interfaces:**

- Consumes: `SettingsApi.getInt(BOOKING_PASSENGER_OVERLAP_BUFFER_MINUTES)`
- Produces:
  - `BookingRequest.PassengerRequest` fields: `type`, `lastName`, `firstName`, `gender`, `dateOfBirth`, `idType` (`CCCD|PASSPORT|BIRTH_CERT`), `idNumber`, `nationality`, `passportExpiry`
  - `ErrorCode.PASSENGER_SCHEDULE_CONFLICT` (`409`)
  - `BookingApi.checkPassengerOverlapForReschedule(long bookingId, long excludeJourneyId, List<TimeWindow> newSegments)`

- [x] **Step 1: Write failing unit & integration tests (`PassengerRulesTest.java`, `BookingOverlapTest.java`)**
      Assert:
  1. Domestic `ADULT` without `CCCD`/`PASSPORT` or `CCCD` not 12 digits → `PASSENGER_RULES_VIOLATED`; domestic `CHILD`/`INFANT` with `BIRTH_CERT` succeeds; international requires `PASSPORT` + `nationality` + `passportExpiry >= lastDeparture + 6 months`.
  2. `normalizesWhitespaceAndCaseOnIdNumber` _(Review Focus #3)_: `" 0792 0001 2345 "` and `"079200012345"` (and `"b1234567"` / `"B1234567"`) are rejected as duplicates in same booking AND trigger `PASSENGER_SCHEDULE_CONFLICT` across bookings.
  3. `blocksOverlappingOrWithinBufferAcrossDifferentAccounts`: Account A holds/issues 08:00–10:00 for CCCD `079200012345`; Account B quoting/holding 09:30–11:30 OR 10:30–12:30 (within 60m buffer) for same CCCD fails with `409 PASSENGER_SCHEDULE_CONFLICT`; 11:05–13:05 succeeds.
  4. `allowsSameAccountOverlappingForDifferentPassengers`: Account A holds 08:00–10:00 for CCCD `079200012345` AND 08:30–10:30 for CCCD `079200099999` → both succeed.
  5. `concurrentHoldForSamePassengerAllowsOnlyOne`: Two threads simultaneously hold overlapping flights for same CCCD using `CountDownLatch` → exactly 1 succeeds and 1 receives `PASSENGER_SCHEDULE_CONFLICT`.
  6. `rescheduleBlocksConflictWithOtherBookingButNotOwnOldSegment`: Rescheduling journey to time overlapping another booking of same passenger returns `PASSENGER_SCHEDULE_CONFLICT`; rescheduling to time overlapping only its own old segment succeeds.

- [x] **Step 2: Run tests to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=PassengerRulesTest,BookingOverlapTest`
      Expected: FAIL.

- [x] **Step 3: Write `V4__passenger_identity_and_overlap.sql`**
      Add `passengers.id_type`, `passengers.id_number`, backfill existing rows (`passport_number IS NOT NULL` → `'PASSPORT'`, else `'CCCD'` + deterministic 12-digit placeholder), set `NOT NULL`, add `CHECK` constraints, drop `passengers.passport_number`, create `ix_passengers_identity ON passengers (id_type, id_number)`, and insert `booking.passenger_overlap_buffer_minutes = '60'` into `system_settings`.

- [x] **Step 4: Implement `DocumentType`, updated `PassengerRules`, and `PassengerOverlapGuard`**
      Normalize `idNumber` by removing all whitespace and uppercasing. In `PassengerOverlapGuard`: sort distinct `(idType, idNumber)` keys ascending, acquire `SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))` for each key (on write paths: hold & reschedule), then query active/pending segments of `PENDING_PAYMENT`/`ISSUED` bookings (excluding `excludeJourneyId` when rescheduling) checking `dep_a < arr_b + buffer AND dep_b < arr_a + buffer`, also checking outbound vs return buffer within a round-trip booking.

- [x] **Step 5: Wire `PassengerOverlapGuard` into `QuoteService`, `BookingService`, and `CustomerReschedules`, and update manifest & ticket email**
- [x] **Step 6: Run full backend verification**
      Run: `cd backend; ./mvnw verify`
      Expected: PASS.
- [x] **Step 7: Commit**
  ```bash
  git add backend/
  git commit -m "feat(booking): require passenger identity documents and enforce flight overlap guard"
  ```

---

### Task 6: Frontend Passenger Identity Form, Display & Conflict Error Handling

**Files:**

- Modify: `frontend/src/lib/api-types.ts` (regenerated via `npm run gen:api`)
- Modify: `frontend/src/app/checkout/booking-request.ts`
- Modify: `frontend/src/app/checkout/checkout-form.tsx`
- Modify: `frontend/src/app/bookings/[code]/booking-body.tsx`
- Modify: `frontend/src/app/staff/flights/[id]/passengers/manifest-view.tsx`
- Modify: `frontend/src/app/admin/settings/settings-view.tsx` (label for `booking.passenger_overlap_buffer_minutes` if mapped)

**Interfaces:**

- Consumes: Task 5 `BookingRequest` (`idType`, `idNumber`), `BookingDetail`, `Manifest`, `PASSENGER_SCHEDULE_CONFLICT`

- [x] **Step 1: Regenerate OpenAPI types (`npm run gen:api`)**
- [x] **Step 2: Update `/checkout` form (`checkout-form.tsx` & `booking-request.ts`)**
      For every passenger, render `Loại giấy tờ` (`CCCD` / `Hộ chiếu` for `ADULT`; `Giấy khai sinh` / `CCCD` / `Hộ chiếu` for `CHILD`/`INFANT`; locked to `Hộ chiếu` on international trips) and `Số giấy tờ` (auto-strip spaces & uppercase on submit). Show clear field/banner errors including `PASSENGER_SCHEDULE_CONFLICT`.
- [x] **Step 3: Show passenger `idType` & `idNumber` in `/bookings/[code]/booking-body.tsx` and `/staff/flights/[id]/passengers/manifest-view.tsx` (and CSV export)**
- [x] **Step 4: Run frontend lint & build**
      Run: `cd frontend; npm run lint; npm run build`
      Expected: PASS.
- [x] **Step 5: Commit**
  ```bash
  git add frontend/
  git commit -m "feat(ui): add passenger identity document fields and display across checkout, booking and manifest"
  ```

---

## Phase 4: Mô hình doanh thu đại lý (OTA), Voucher theo bên tài trợ & Báo cáo 3 lớp _(Hoàn thành)_

### Task 7: Backend OTA Schema (`V5`), Airline Commission, Service Fee Settings & Funded Vouchers

**Files:**

- Create: `backend/src/main/resources/db/migration/V5__ota_economics_vouchers_ledger.sql`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/promotion/domain/VoucherFunding.java` (`AGENCY`, `AIRLINE`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/common/SettingKey.java` (add `PRICING_SERVICE_FEE_DOMESTIC("pricing.service_fee_domestic", 0, 500_000)` and `PRICING_SERVICE_FEE_INTERNATIONAL("pricing.service_fee_international", 0, 1_000_000)`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/catalog/domain/Airline.java`, `AirlineService.java`, `CatalogApi.java`, `AdminAirlineController.java`, `AirlineResponse.java` (add `commissionRate`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/promotion/domain/Voucher.java`, `VoucherFields.java`, `VoucherService.java`, `VoucherApi.java`, `VoucherRejection.java`, `AdminVoucherController.java`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/promotion/VoucherRulesTest.java`, `VoucherApiTest.java`, `AdminVoucherControllerTest.java`, `AirlineControllerTest.java`

**Interfaces:**

- Consumes: `CatalogApi.airlineCommissionRate(String airlineCode) -> BigDecimal` and `CatalogApi.airlineActive(String code)`
- Produces:
  - `VoucherApi.JourneyCharge(String direction, String airlineCode, long fareTotal, long baggageTotal, long serviceFeeTotal)`
  - `VoucherApi.Applied(long voucherId, String code, String fundedBy, String airlineCode, long discountTotal, Map<String, Long> discountByDirection)`
  - `VoucherApi.check(String code, List<JourneyCharge> journeys) -> Applied`
  - `V5__ota_economics_vouchers_ledger.sql` DDL for `airlines.commission_rate`, `system_settings` service fees, `vouchers.(funded_by, airline_code)`, `bookings.service_fee_total`, `booking_journeys.(service_fee_per_seat, service_fee_total, commission_rate, agency_discount_amount, airline_discount_amount)`, `refund_requests.active_fare_total`, and `financial_entries` with `CHECK (agency_net_revenue + airline_net_payable = customer_net_amount)`

- [x] **Step 1: Write failing tests in `VoucherApiTest.java`, `AdminVoucherControllerTest.java`, and `AirlineControllerTest.java`**
      Assert:
  1. `airlineFundedVoucherRequiresAirlineCode`: Creating `AIRLINE` voucher with `airlineCode=null` fails validation (`400`); creating `AGENCY` voucher with `airlineCode=null` or specific airline succeeds.
  2. `airlineVoucherOnMixedRoundTripAppliesOnlyToMatchingAirlineFare` _(Review Focus #4)_: Round trip `OUTBOUND=VN (fare=1_000_000, bag=200_000, fee=50_000)` + `RETURN=VJ (fare=800_000, bag=0, fee=50_000)` with `AIRLINE` `VN` 10% voucher (`min_order_amount=900_000`) → eligible subtotal = `1_000_000` (only `VN` fare, excludes baggage/service fee/`VJ`), discount = `100_000` allocated 100% to `OUTBOUND` and `0` to `RETURN`.
  3. `airlineVoucherRejectedWhenBookingHasNoMatchingAirline`: Same `VN` voucher on a `VJ`-only booking throws `VOUCHER_INVALID` with Vietnamese message naming the airline.
  4. `agencyVoucherAllAirlinesProratesAcrossAllJourneys`: `AGENCY` voucher with `airlineCode=null` uses `fare + baggage + serviceFee` across both directions and prorates with remainder on last direction.
  5. `airlineCommissionRateCrud`: Admin creates/updates airline with `commissionRate=6.50`; invalid rate `<0` or `>50` fails validation.

- [x] **Step 2: Run tests to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=VoucherApiTest,AdminVoucherControllerTest,AirlineControllerTest`
      Expected: FAIL.

- [x] **Step 3: Write `V5__ota_economics_vouchers_ledger.sql`**
      Include all columns, `CHECK` constraints, `financial_entries` table + indexes (`ix_financial_entries_occurred`, `ix_financial_entries_airline_occurred`, `ix_financial_entries_journey`), and update `bookings` check constraint to `CHECK (total_amount = fare_total + baggage_total + service_fee_total - discount_total)`.

- [x] **Step 4: Implement `commissionRate` in `catalog` and `VoucherFunding`/`airlineCode`/journey-aware `VoucherApi.check` in `promotion`**
- [x] **Step 5: Run targeted tests**
      Run: `cd backend; ./mvnw test -Dtest=VoucherApiTest,VoucherRulesTest,AdminVoucherControllerTest,AirlineControllerTest`
      Expected: PASS.
- [x] **Step 6: Commit**
  ```bash
  git add backend/
  git commit -m "feat(ota): add airline commission, service fee settings, funded vouchers and ledger schema"
  ```

---

### Task 8: Backend Booking/Aftersales Financial Snapshots, Refund Rules & `financial_entries` Ledger

**Files:**

- Create: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/FinancialLedger.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/Pricing.java`, `Quote.java`, `QuoteService.java`, `BookingService.java`, `BookingPayments.java`, `BookingQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/BookingApi.java` (expose `recordRescheduleLedger(...)`, `recordRefundLedger(...)`, and `currentPaid` / `activeFareTotal` on `JourneyRef`)
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/aftersales/domain/CustomerRefunds.java`, `StaffRefunds.java`, `FlightCancellations.java`, `CustomerReschedules.java`, `RefundQueries.java`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/booking/OtaAccountingInvariantTest.java`
- Test (update): `PricingTest`, `BookingQuoteTest`, `BookingHoldTest`, `BookingPaymentTest`, `CustomerRefundTest`, `StaffRefundTest`, `FlightCancelledTest`, `RescheduleTest`

**Interfaces:**

- Consumes: Task 7 `VoucherApi.check(code, journeys)`, `CatalogApi.airlineCommissionRate(code)`, `SettingsApi` service fee keys
- Produces:
  - Quote & Booking detail responses include `serviceFeeTotal`, per-journey `serviceFeeTotal`, `agencyDiscountAmount`, `airlineDiscountAmount`, `voucherFundedBy`
  - `FinancialLedger` writes immutable `financial_entries` rows (`ISSUANCE`, `RESCHEDULE`, `REFUND_CUSTOMER`, `REFUND_CANCELLED`) inside the owning transaction

- [x] **Step 1: Write failing accounting-invariant integration tests in `OtaAccountingInvariantTest.java`**
      Assert exact VND values AND `SUM(agency_net_revenue) + SUM(airline_net_payable) == SUM(customer_net_amount)` in `financial_entries` for all 7 cases:
  1. Normal issuance (`fare=1_000_000, bag=200_000, serviceFee=50_000, comm=5%`): `agency=100_000`, `airline=1_150_000`, `customer=1_250_000`.
  2. `AGENCY` voucher `80_000`: `agency=20_000`, `airline=1_150_000` (unchanged!), `customer=1_170_000`.
  3. `AIRLINE` voucher `100_000` (`5%` on `900_000 = 45_000`): `agency=95_000`, `airline=1_055_000`, `customer=1_150_000`.
  4. Mixed round-trip `VN + VJ` with `VN` `AIRLINE` voucher _(Review Focus #4)_: `VJ` entry has `airline_discount=0` and full payable.
  5. `CUSTOMER` refund (`refundFee=300_000`) on Case 2: `refundAmount=820_000`, cumulative `agency=50_000` (`serviceFee`), cumulative `airline=300_000` (`refundFee`), cumulative `customer=350_000`.
  6. `CUSTOMER` refund on 100% `AGENCY` voucher (BR-40, `paid=0`) AND on `AGENCY` voucher > `fare + baggage` (`fare=180_000, serviceFee=50_000, agencyDiscount=200_000, paid=30_000`): cumulative `agency=0` (and `30_000` respectively), `airline=0`, zero imbalance.
  7. Reschedule to cheaper flight (`oldFare=1_500_000 -> newFare=1_200_000, changeFee=200_000`) followed by `FLIGHT_CANCELLED`: `FLIGHT_CANCELLED` refunds `1_200_000 + baggage + serviceFee - discounts`; cumulative `agency=0`, cumulative `airline = changeFee + retainedFareDiff (500_000)` + cumulative `customer = 500_000`, exact balance.

- [x] **Step 2: Run test to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=OtaAccountingInvariantTest`
      Expected: FAIL.

- [x] **Step 3: Implement `Pricing`, `QuoteService`, `BookingService` service fee & financial snapshots**
      Compute per-journey domestic/international `service_fee_per_seat` × seated passengers; call updated `VoucherApi.check`; persist `service_fee_total`, `commission_rate`, `agency_discount_amount`, `airline_discount_amount`; record `ISSUANCE` entry in `FinancialLedger` on `BookingPayments.issue(...)` (and on BR-40 zero-total instant issue).

- [x] **Step 4: Update `aftersales` refund/reschedule math & ledger hooks**
      Snapshot `active_fare_total` on `refund_requests`; compute `CUSTOMER` refund excluding `service_fee_total` and `FLIGHT_CANCELLED` refund including `service_fee_total`; call `BookingApi.recordRescheduleLedger(...)` when reschedule completes and `BookingApi.recordRefundLedger(...)` when refund transitions to `COMPLETED` (skipping `INVALID_PAYMENT`).

- [x] **Step 5: Run full backend verification**
      Run: `cd backend; ./mvnw verify`
      Expected: PASS (all existing & new tests + `ModularityTest`).

- [x] **Step 6: Commit**
  ```bash
  git add backend/
  git commit -m "feat(booking,aftersales): implement OTA service fees, financial ledger and balanced refund/reschedule accounting"
  ```

---

### Task 9: Backend 3-Layer Revenue Reports & Frontend OTA Pricing, Vouchers, Airlines & Reports UI

**Files:**

- Create: `backend/src/main/java/vn/edu/uit/flightbooking/report/domain/AgencyRevenueItem.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/report/domain/AgencyRevenueReport.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/report/domain/AirlineSettlementItem.java`
- Create: `backend/src/main/java/vn/edu/uit/flightbooking/report/domain/AirlineSettlementReport.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/report/domain/ReportService.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/report/web/AdminReportController.java`
- Modify: `frontend/src/lib/api-types.ts` (regenerated via `npm run gen:api`)
- Modify: `frontend/src/app/admin/airlines/airline-list.tsx` (show & edit `commissionRate %`)
- Modify: `frontend/src/app/admin/vouchers/voucher-list.tsx` (show & edit `fundedBy` + `airlineCode`)
- Modify: `frontend/src/app/checkout/checkout-view.tsx` & `frontend/src/app/bookings/[code]/booking-body.tsx` (display `Phí dịch vụ đại lý` & voucher sponsor label)
- Modify: `frontend/src/app/admin/reports/reports-view.tsx` (4 tabs: _Doanh thu đại lý_ default, _Đối soát hãng bay / Doanh số theo tuyến_, _Dòng tiền cổng thanh toán (GMV)_, _Tỉ lệ lấp đầy_, with CSV export & print)
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/report/ReportServiceTest.java`, `AdminReportControllerTest.java`

**Interfaces:**

- Consumes: Task 8 `financial_entries` table
- Produces:
  - `GET /api/admin/reports/agency-revenue?from=&to=&groupBy=DAY|MONTH|YEAR` (`@RequirePermission(REPORT_VIEW)`)
  - `GET /api/admin/reports/airline-settlement?from=&to=` (`@RequirePermission(REPORT_VIEW)`)
  - Existing `GET /api/admin/reports/sales?from=&to=&groupBy=ROUTE`, `/cash-flow`, `/load-factor`

- [x] **Step 1: Write failing report tests in `ReportServiceTest.java` & `AdminReportControllerTest.java`**
      Assert:
  1. `agencyRevenueAndAirlineSettlementReconcilePerPeriod`: With issuance in Month 1 and `CUSTOMER` refund in Month 2, Month 1 reports positive issuance figures, Month 2 reports negative reversal figures, and in BOTH Month 1 and Month 2: `agencyNetRevenue + airlineNetPayable == settledGmv`, and `SUM(airlineSettlement.netPayable) == agencyRevenue.totalAirlinePayable`.
  2. `invalidPaymentDoesNotPolluteAgencyRevenue`: An `INVALID_PAYMENT` charge appears in `cash-flow` but NOT in `agency-revenue` or `airline-settlement`.

- [x] **Step 2: Run report tests to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=ReportServiceTest,AdminReportControllerTest`
      Expected: FAIL.

- [x] **Step 3: Implement `getAgencyRevenue` & `getAirlineSettlement` in `ReportService` and endpoints in `AdminReportController`**
      Query `financial_entries` using `occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh'`.

- [x] **Step 4: Run backend verification and regenerate OpenAPI types (`npm run gen:api`)**
      Run: `cd backend; ./mvnw verify`
      Expected: PASS.

- [x] **Step 5: Update Frontend UI for Airlines (`commissionRate`), Vouchers (`fundedBy` + `airlineCode`), Checkout & Booking detail (`Phí dịch vụ đại lý`), and Reports (4 tabs + CSV/print)**
- [x] **Step 6: Verify frontend lint & build**
      Run: `cd frontend; npm run lint; npm run build`
      Expected: PASS.
- [x] **Step 7: Commit**
  ```bash
  git add backend/ frontend/
  git commit -m "feat(report,ui): add OTA agency revenue & airline settlement reports and update checkout, voucher and airline screens"
  ```

---

## Phase 5: Nâng cấp Tìm kiếm Dashboard, Seed dữ liệu & Đồng bộ Docs/E2E _(Hoàn thành)_

### Task 10: Backend Dashboard Search Upgrades (Flights, Bookings, Users)

**Files:**

- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/flight/web/FlightController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/flight/domain/FlightQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/web/StaffBookingController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/booking/domain/BookingQueries.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/web/AdminUserController.java`
- Modify: `backend/src/main/java/vn/edu/uit/flightbooking/identity/domain/AccountService.java`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/flight/web/FlightListTest.java`, `backend/src/test/java/vn/edu/uit/flightbooking/booking/web/BookingQueriesTest.java`, `backend/src/test/java/vn/edu/uit/flightbooking/identity/web/AdminUserControllerTest.java`

**Interfaces:**

- Produces:
  - `GET /api/staff/flights?q=&from=&to=&fromDate=&toDate=&date=&airline=&status=&sort=departure_asc|departure_desc|created_desc`
  - `GET /api/staff/bookings?q=&status=` (matches code, contact email/phone, passenger full name, passenger `id_number`)
  - `GET /api/admin/users?q=&roleId=&status=`

- [x] **Step 1: Write failing tests in `FlightListTest.java`, `BookingQueriesTest.java`, and `AdminUserControllerTest.java`**
      Assert:
  1. `flightSearchByFlightNumberWithoutDateAndByDateRangeAndSort`: `q=VN213` finds flight without needing `date`; `q=HAN-SGN` and `q=A321` match route and aircraft; `fromDate`..`toDate` filters inclusive date range in Vietnam timezone; `sort=created_desc` returns newest created first.
  2. `flightSearchRejectsInvalidDateRangeAndEscapesWildcards` _(Review Focus #5)_: `fromDate > toDate` returns `400 VALIDATION_FAILED`; `q=%` and `q=_` match only literal `%`/`_` (empty result on normal data, never dumping all rows).
  3. `staffBookingSearchMatchesPassengerNameAndIdNumberAndEscapesWildcards` _(Review Focus #5)_: `q=079200012345` and `q=NGUYEN VAN` find matching booking; `q=%` returns empty.
  4. `adminUserListFiltersByRoleIdAndStatus`: filters accurately by dynamic `roleId` and `ACTIVE`/`LOCKED`.

- [x] **Step 2: Run tests to verify failure**
      Run: `cd backend; ./mvnw test -Dtest=FlightListTest,BookingQueriesTest,AdminUserControllerTest`
      Expected: FAIL.

- [x] **Step 3: Implement search, date-range, sort, and `ILIKE ... ESCAPE '\'` escaping in `FlightQueries`, `BookingQueries`, and `AccountService`**
- [x] **Step 4: Run full backend verification**
      Run: `cd backend; ./mvnw verify`
      Expected: PASS.
- [x] **Step 5: Commit**
  ```bash
  git add backend/
  git commit -m "feat(search): upgrade dashboard search for flights, bookings and users with keyword, date-range and escaping"
  ```

---

### Task 11: Frontend Dashboard Search & Filter UX Across All Management Screens

**Files:**

- Modify: `frontend/src/lib/api-types.ts` (regenerated via `npm run gen:api`)
- Modify: `frontend/src/app/admin/flights/flight-list.tsx` & `frontend/src/app/staff/flights/flight-list.tsx` (keyword `q` input first, `fromDate`–`toDate` range, quick chips _Hôm nay / 7 ngày tới / 30 ngày tới / Tất cả_, sort dropdown, _Xóa bộ lọc_ button)
- Modify: `frontend/src/app/staff/bookings/booking-search.tsx` (update placeholder for passenger name/CCCD/passport + _Xóa bộ lọc_ button)
- Modify: `frontend/src/app/admin/airports/airport-list.tsx`, `frontend/src/app/admin/airlines/airline-list.tsx`, `frontend/src/app/admin/cabin-classes/cabin-class-list.tsx`, `frontend/src/app/admin/fare-families/fare-family-list.tsx`, `frontend/src/app/admin/vouchers/voucher-list.tsx`, `frontend/src/app/admin/users/user-list.tsx` (instant search, status/sponsor/airline/role filters, and _Xóa bộ lọc_ button)

**Interfaces:**

- Consumes: Task 10 expanded `/api/staff/flights`, `/api/staff/bookings`, `/api/admin/users`

- [x] **Step 1: Regenerate OpenAPI types (`npm run gen:api`)**
- [x] **Step 2: Upgrade `/admin/flights` and `/staff/flights` filter bar**
      Use client-safe date calculation after hydration (e.g., compute quick-chip dates in `onClick` handler only — never during render — to comply with Next.js 16 Cache Components).
- [x] **Step 3: Add instant search, domain filters, and _Xóa bộ lọc_ button to `/staff/bookings`, `/admin/airports`, `/admin/airlines`, `/admin/cabin-classes`, `/admin/fare-families`, `/admin/vouchers`, and `/admin/users`**
- [x] **Step 4: Verify frontend lint & build**
      Run: `cd frontend; npm run lint; npm run build`
      Expected: PASS.
- [x] **Step 5: Commit**
  ```bash
  git add frontend/
  git commit -m "feat(ui): add keyword search, date ranges, quick chips and reset filters across dashboard screens"
  ```

---

### Task 12: Dev Seeds Refresh, Technical Docs Sync (`docs/`) & Full Playwright E2E Suite

**Files:**

- Modify / Create: `backend/src/main/resources/db/seed/V101__seed_airlines.sql`, `V102__seed_fare_families.sql`, `V104__seed_vouchers.sql`, `V105__seed_accounts.sql`, `V106__seed_flights.sql` (or additive `V107__seed_ota_upgrade.sql` keeping existing seed tests green)
- Modify: `docs/PRD.md`, `docs/BACKEND_SCHEMA.md`, `docs/TDD.md`, `docs/APP_FLOW.md`, `docs/DEMO.md`
- Create: `frontend/e2e/ota-upgrade.spec.ts`
- Modify: `frontend/e2e/helpers.ts`, `frontend/e2e/admin.spec.ts`, `frontend/e2e/demo.spec.ts`, `frontend/e2e/aftersales.spec.ts`, `frontend/e2e/smoke.spec.ts`
- Test: `backend/src/test/java/vn/edu/uit/flightbooking/**/Seed*Test.java`

**Interfaces:**

- Consumes: All Tasks 1–11 APIs and screens
- Produces: Realistic dev seed (`VN: 5%`, `VJ: 4%`, `QH: 6%`, `SQ: 7%`; `WELCOME10` agency voucher + `VN150K` & `VJ100K` airline vouchers; `Kế toán` role + `accountant@demo.local` / `Demo@1234`), synced `docs/`, and green full-stack E2E suite

- [x] **Step 1: Update dev seeds and verify all `Seed*Test` tests pass**
      Run: `cd backend; ./mvnw test -Dtest=*Seed*Test`
      Expected: PASS.

- [x] **Step 2: Write Playwright E2E spec `frontend/e2e/ota-upgrade.spec.ts`**
      Cover end-to-end flows:
  1. Dynamic RBAC: Admin creates custom role, grants `VOUCHER_MANAGE` + `REPORT_VIEW`, logs in as new user → sidebar shows only 2 items; Admin revokes `REPORT_VIEW` → reload shows forbidden.
  2. Dynamic Cabin + Base Price: Admin creates custom cabin class + fare family, creates flight with `basePrice` verifying auto-calculated price + manual override, searches flight as customer.
  3. Passenger Identity & Overlap: Domestic checkout requires 12-digit CCCD; second booking for same CCCD at overlapping time is rejected with `PASSENGER_SCHEDULE_CONFLICT`; same account booking overlapping time for different CCCD succeeds.
  4. OTA Voucher & Reports: Checkout shows `Phí dịch vụ đại lý` + `AIRLINE` vs `AGENCY` voucher rules; after payment & refund, `/admin/reports` displays reconciled _Doanh thu đại lý_ and _Đối soát hãng bay_.
  5. Dashboard Search: `/admin/flights` finds flight by `flightNumber` without entering date; `/staff/bookings` finds booking by passenger CCCD.

- [x] **Step 3: Sync existing E2E specs (`demo.spec.ts`, `admin.spec.ts`, `aftersales.spec.ts`, `smoke.spec.ts`) for mandatory passenger `idType`/`idNumber`, `basePrice`, and unified sidebar**
- [x] **Step 4: Sync technical docs (`docs/PRD.md`, `docs/BACKEND_SCHEMA.md`, `docs/TDD.md`, `docs/APP_FLOW.md`, `docs/DEMO.md`)**
- [x] **Step 5: Run full verification (backend + frontend lint/build + E2E against live dev stack)**
      Run:
  - `cd backend; ./mvnw verify`
  - `cd frontend; npm run lint; npm run build; npm run e2e`
    Expected: All backend tests, `ModularityTest`, frontend lint/build, and Playwright E2E PASS.

- [x] **Step 6: Commit**
  ```bash
  git add backend/ frontend/ docs/
  git commit -m "docs,test: refresh dev seeds, sync technical docs and verify OTA upgrade E2E"
  ```
