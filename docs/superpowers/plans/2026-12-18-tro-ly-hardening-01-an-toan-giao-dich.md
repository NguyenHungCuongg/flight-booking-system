# Đợt 1 Hardening Trợ lý Đặt vé — An toàn dữ liệu, Phân quyền & TOCTOU giao dịch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Khắc phục trọn bộ 3 lỗ hổng mức P0 trong Đợt 1 kiểm toán Trợ lý Đặt vé: chặn tài khoản `STAFF`/`ADMIN` dùng trợ lý (H-03), chuyển giới hạn lưu trữ chat sang theo từng `owner` kèm bảo vệ chat có `Proposal` còn hạn và rate-limit `POST /agent/chats` (H-01), và chặn TOCTOU trong cửa sổ 15 phút bằng cách gọi lại `/api/bookings/quote` trước khi giữ chỗ trong `approve()` (H-02).

**Architecture:** Toàn bộ thay đổi nằm gọn trong service Python `agent/flight_agent/` (`app.py`, `chat.py`, `core.py`), không đụng `backend/` hay `frontend/` (phương án mở rộng `expectedTotalAmount` ở Java là tuỳ chọn và giữ nguyên ngoài phạm vi đợt này để không thay đổi schema OpenAPI). Tầng xác thực `require_owner()` kiểm tra fail-closed `role == "CUSTOMER"`; tầng lưu trữ `Chats` theo dõi `proposal_expires_at` trong SQLite để evict theo `owner` mà không chạm tài khoản khác hay thẻ duyệt đang mở; tầng duyệt `approve()` báo giá lại qua `POST /api/bookings/quote` ngay trước `POST /api/bookings` và trả thẻ `handoff` rõ ràng nếu giá thay đổi hoặc báo giá lỗi.

**Tech Stack:** Python 3.12+, FastAPI, `sqlite3` (stdlib), `httpx`, `pytest`, `uv`.

**Spec:** [docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md](../specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md) (Mục 1, 2, 3 — Đợt 1: H-01, H-02, H-03) · Thiết kế nền [docs/superpowers/specs/2026-10-26-tro-ly-dat-ve-agent-design.md](../specs/2026-10-26-tro-ly-dat-ve-agent-design.md).

## Global Constraints

- **Giữ nguyên 5 bất biến an toàn của Trợ lý (spec §1):** không có lệnh ghi (`POST /api/bookings`, `POST /api/bookings/{code}/cancel`) khi khách chưa duyệt thẻ và dữ liệu thực thi khớp 100% thẻ đã duyệt; `is_done()` vẫn đọc lại `GET /api/bookings/{code}` để xác nhận; `Backend` chỉ chuyển tiếp nguyên header `X-XSRF-TOKEN` từ trình duyệt (không tự đọc từ cookie); service `agent` lỗi không ảnh hưởng các trang khác; mọi điểm dừng bất thường trả về thẻ `handoff`.
- **Chỉ sửa trong `agent/` (và tích trạng thái ở file spec):** không sửa `backend/`, không sửa `frontend/`, không thêm dependency mới vào `agent/pyproject.toml`.
- **Tương thích ngược cho `create_app()` và `Chats()`:** mọi tham số mới (`chat_rate_limit`, `max_chats_per_owner`) đều là tham số tuỳ chọn có giá trị mặc định, giữ nguyên toàn bộ 183 test hiện có.
- **Ngôn ngữ:** mọi thông báo lỗi HTTP, câu hỏi thẻ `handoff`, docstring và comment đều viết bằng tiếng Việt.
- **Môi trường lệnh:** Windows PowerShell 5.1 — chạy lệnh test bằng `cd agent; uv run pytest ...` (không dùng `&&`).

## Review Focus

1. **Payload `/api/me` thiếu trường `role` hoặc `role` khác `"CUSTOMER"` (`"STAFF"`, `"ADMIN"`, `None`, `"customer"`):** `require_owner()` kiểm tra fail-closed (`me.get("role") != "CUSTOMER"`) và trả `403` trên mọi endpoint trước khi chạm store, rate-limit hay LLM (được kiểm trong Task 1).
2. **Nâng cấp DB SQLite v3 đã có sẵn bảng `chats` (có `owner`, chưa có cột `proposal_expires_at`) đang chứa `Proposal` còn hạn:** `Chats.__init__()` tự `ALTER TABLE` và backfill `proposal_expires_at` từ JSON `payload` để chat có proposal còn hạn trước khi restart không bị evict nhầm (được kiểm trong Task 2).
3. **Toàn bộ `max_chats_per_owner` slot của một `owner` đều đang có `Proposal` còn hạn, rồi một `Proposal` hết hạn sau 15 phút:** khi tất cả đang còn hạn, tạo chat mới bị từ chối (`ChatLimitError` → HTTP `409`) và không evict bất kỳ proposal nào; ngay khi một proposal quá `PROPOSAL_TTL_SECONDS`, slot đó tự trở thành evictable và tạo chat mới thành công trở lại (được kiểm trong Task 2 & Task 3).
4. **Tạo chat quá nhanh (`429`) không ảnh hưởng tài khoản khác và không ăn vào hạn mức gửi tin nhắn (`rate_limit`):** `POST /agent/chats` dùng bucket riêng theo `owner` (`chat_rate_limit = 10` / `rate_window`), nên user A bị `429` không chặn user B, và user A gửi đủ `rate_limit` tin nhắn vẫn thành công (được kiểm trong Task 3).
5. **Giá thay đổi theo cả hai chiều (tăng lẫn giảm) hoặc `/api/bookings/quote` báo lỗi `401`/`403`/`409`/`503` khi `approve()`:** mọi sai khác giá hoặc lỗi re-quote đều **không** gọi `POST /api/bookings`, huỷ và lưu `proposal = None` xuống SQLite; lỗi `401`/`403` dừng bằng lý do `unauthenticated`/`forbidden`, còn `409`/`503` dừng bằng `requote_failed` với thẻ `handoff` rõ ràng (được kiểm trong Task 4).

## File Structure

```text
agent/flight_agent/app.py       H-03: kiểm tra role == "CUSTOMER" trong require_owner() (Task 1).
                                H-01: bucket rate-limit riêng cho POST /agent/chats (chat_rate_limit=10),
                                truyền max_chats_per_owner vào Chats, bắt ChatLimitError -> 409 (Task 3).
agent/flight_agent/chat.py      H-01: bỏ MAX_CHATS toàn cục, thêm MAX_CHATS_PER_OWNER=30, ChatLimitError,
                                cột proposal_expires_at + migration backfill, evict theo owner ưu tiên giữ
                                chat có Proposal còn hạn (Task 2).
                                H-02: re-quote POST /api/bookings/quote trước khi POST /api/bookings trong
                                approve(), trả handoff khi giá lệch hoặc re-quote lỗi, giữ fallback an toàn
                                cho hold_mismatch (Task 4).
agent/flight_agent/core.py      H-02: thêm field price_change, requote_error (reset trong begin_turn) và
                                câu hỏi handoff cho stop_reason "price_changed", "requote_failed" (Task 4).
agent/tests/test_app.py         Test H-03 (Task 1), H-01 HTTP 429/409 & cách ly multi-owner (Task 3),
                                H-02 approve qua HTTP khi giá đổi không tạo đơn và khoá proposal (Task 4).
agent/tests/test_chat.py        Test H-01 per-owner eviction, bảo vệ proposal, hết hạn proposal, migration
                                SQLite (Task 2); test H-02 tăng/giảm giá, lỗi 409/503/401/403 ở re-quote
                                và lưu proposal=None vào SQLite (Task 4).
docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
                                Tích [x] trạng thái H-03 (Task 1), H-01 (Task 3), H-02 (Task 4).
```

---

### Task 1: Chặn tài khoản `STAFF` / `ADMIN` và role không hợp lệ ngay trong `require_owner()` (H-03)

**Files:**
- Modify: `agent/flight_agent/app.py:62-75`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:30`
- Test: `agent/tests/test_app.py`

**Interfaces:**
- Consumes: `backend(request).get("/api/me")` trong `agent/flight_agent/app.py` (trả dict có `"id"` và `"role"`).
- Produces: `require_owner(request: Request) -> str` trong `agent/flight_agent/app.py` chỉ chấp nhận `me.get("role") == "CUSTOMER"`, mọi giá trị khác (kể cả `"STAFF"`, `"ADMIN"`, `None`, chữ thường) ném `HTTPException(403, "Trợ lý chỉ dùng cho tài khoản khách hàng.")`.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_app.py`

Thêm vào cuối `agent/tests/test_app.py`:

```python
def test_non_customer_roles_are_rejected_with_403_across_agent_endpoints():
    fake = FakeBackend(me_by_session={
        "cust": {"id": 3, "fullName": "Khách", "email": "c@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "staff": {"id": 2, "fullName": "Nhân viên", "email": "s@demo.local", "phone": "091", "role": "STAFF", "status": "ACTIVE"},
        "admin": {"id": 1, "fullName": "Quản trị", "email": "a@demo.local", "phone": "092", "role": "ADMIN", "status": "ACTIVE"},
        "norole": {"id": 5, "fullName": "Lạ", "email": "x@demo.local", "phone": "093", "status": "ACTIVE"},
        "lower": {"id": 6, "fullName": "Lạ 2", "email": "y@demo.local", "phone": "094", "role": "customer", "status": "ACTIVE"},
    })
    # Model không có câu trả lời: nếu STAFF/ADMIN lọt qua tới LLM thì test sẽ ném StopIteration.
    c = client(fake)
    chat = c.post("/agent/chats", headers={"Cookie": "JSESSIONID=cust"}).json()["chatId"]

    for sid in ("staff", "admin", "norole", "lower"):
        h = {"Cookie": f"JSESSIONID={sid}"}
        for res in (
            c.get("/agent/chats", headers=h),
            c.post("/agent/chats", headers=h),
            c.get(f"/agent/chats/{chat}", headers=h),
            c.delete(f"/agent/chats/{chat}", headers=h),
            c.post(f"/agent/chats/{chat}/messages", json={"text": "Tìm vé"}, headers=h),
            c.post(f"/agent/chats/{chat}/proposals/p1/dismiss", headers=h),
            c.post(f"/agent/chats/{chat}/proposals/p1/approve", headers=h),
        ):
            assert res.status_code == 403
            assert res.json()["detail"] == "Trợ lý chỉ dùng cho tài khoản khách hàng."
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd agent; uv run pytest tests/test_app.py -k test_non_customer_roles_are_rejected_with_403_across_agent_endpoints -v`
Expected: FAIL với `assert 200 == 403` (trên `GET /agent/chats` cho session `staff`).

- [ ] **Step 3: Implement kiểm tra `role` trong `require_owner()` ở `agent/flight_agent/app.py`**

Ngay sau khối `try ... except BackendError` (trước `return f"user:{me['id']}"`) trong `require_owner(request: Request) -> str` ở `agent/flight_agent/app.py`:
- Kiểm tra `if me.get("role") != "CUSTOMER": raise HTTPException(403, "Trợ lý chỉ dùng cho tài khoản khách hàng.")`.

- [ ] **Step 4: Run test suite to verify it passes**

Run: `cd agent; uv run pytest tests/test_app.py -v`
Expected: PASS toàn bộ test trong `test_app.py`, bao gồm `test_non_customer_roles_are_rejected_with_403_across_agent_endpoints`.

- [ ] **Step 5: Tick H-03 trong spec và Commit**

Cập nhật dòng `**H-03**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/app.py agent/tests/test_app.py docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): chan STAFF va ADMIN truy cap tro ly trong require_owner (H-03)"
```

---

### Task 2: Chuyển giới hạn lưu trữ `Chats` sang theo từng `owner` và bảo vệ chat có `Proposal` còn hạn (H-01 phần lưu trữ)

**Files:**
- Modify: `agent/flight_agent/chat.py:19-186`
- Test: `agent/tests/test_chat.py`

**Interfaces:**
- Consumes: `PROPOSAL_TTL_SECONDS`, `Proposal` từ `flight_agent.core`.
- Produces (trong `agent/flight_agent/chat.py`):
  - `MAX_CHATS_PER_OWNER = 30` (thay cho `MAX_CHATS = 500` toàn cục).
  - `class ChatLimitError(Exception):` — ném ra khi `owner` đã chạm `max_chats_per_owner` và mọi chat của `owner` đó đều đang giữ `Proposal` chưa hết hạn.
  - `Chats.__init__(self, db_path: str | Path = ":memory:", max_chats_per_owner: int = MAX_CHATS_PER_OWNER)`:
    - Schema bảng `chats` thêm cột `proposal_expires_at REAL` (`NULL` khi không có proposal; `proposal.created_at + PROPOSAL_TTL_SECONDS` khi có proposal).
    - Migration an toàn cho DB v2 (thiếu `owner` → `DROP TABLE chats` và tạo mới) và DB v3 (đã có `owner`, thiếu `proposal_expires_at` → `ALTER TABLE chats ADD COLUMN proposal_expires_at REAL` rồi backfill `proposal_expires_at` từ `json.loads(payload).get("proposal")` cho các dòng có sẵn).
  - `Chats.create(self, owner: str) -> Chat`:
    - Trong một giao dịch `with self._db_lock, self._conn:`: dọn chat quá `CHAT_TTL_SECONDS`, sau đó chỉ xét các chat của `owner` sắp theo `ORDER BY updated_at ASC, rowid ASC`.
    - Nếu số chat hiện có của `owner` `>= self._max_chats_per_owner`: lọc các chat **không** có `Proposal` còn hạn (kiểm cả RAM nếu có trong `self._chats`, ngược lại kiểm `proposal_expires_at is not None and proposal_expires_at > now`).
    - Nếu số chat evictable nhỏ hơn số chỗ cần giải phóng (`len(rows) - self._max_chats_per_owner + 1`): **không xoá chat nào** và ném `ChatLimitError("Bạn đang có quá nhiều đề xuất chờ duyệt. Vui lòng duyệt, sửa hoặc xoá bớt cuộc trò chuyện cũ.")`.
    - Ngược lại, evict đúng số chat cũ nhất không có proposal (đặt `deleted = True` nếu đang nằm trong `self._chats`, xoá khỏi `self._chats` và `DELETE FROM chats WHERE id = ? AND owner = ?`), rồi tạo và ghi chat mới.
  - `Chats.save(self, chat: Chat) -> None`:
    - Chỉ dọn chat quá `CHAT_TTL_SECONDS` và evict phần dư của **riêng `chat.owner`** (không bao giờ evict `chat.id`, không bao giờ evict chat có `Proposal` còn hạn, tuyệt đối không xoá chat của `owner` khác trong cả RAM lẫn SQLite).

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_chat.py`

Thêm các test sau vào cuối `agent/tests/test_chat.py`:

```python
def test_per_owner_cap_evicts_only_same_owner_and_never_touches_other_owners(tmp_path):
    from flight_agent.chat import Chats
    from flight_agent.core import Proposal
    store = Chats(tmp_path / "chats.sqlite3", max_chats_per_owner=3)
    b1 = store.create("user:B")
    b1.shown.append({"from": "user", "text": "Chat của B"})
    b1.harness.proposal = Proposal("p-b", {"journeys": []}, 1_850_000, {"type": "proposal"})
    store.save(b1)

    created_a = [store.create("user:A") for _ in range(6)]
    # User A chỉ còn 3 chat mới nhất; User B vẫn còn nguyên chat và proposal trong cả RAM lẫn SQLite.
    assert [store.get(c.id, "user:A") is not None for c in created_a] == [False, False, False, True, True, True]
    assert created_a[0].deleted is True
    assert store.get(b1.id, "user:B") is b1
    assert store.get(b1.id, "user:B").harness.proposal.id == "p-b"

    reloaded = Chats(tmp_path / "chats.sqlite3", max_chats_per_owner=3)
    b_after = reloaded.get(b1.id, "user:B")
    assert b_after is not None and b_after.harness.proposal is not None and b_after.harness.proposal.id == "p-b"


def test_per_owner_eviction_preserves_live_proposals_and_rejects_when_all_locked(tmp_path):
    from flight_agent.chat import ChatLimitError, Chats
    from flight_agent.core import PROPOSAL_TTL_SECONDS, Proposal
    store = Chats(tmp_path / "chats.sqlite3", max_chats_per_owner=2)
    c1 = store.create("user:A")
    c1.harness.proposal = Proposal("p1", {"journeys": []}, 1_850_000, {"type": "proposal"})
    store.save(c1)
    c2 = store.create("user:A")

    # Tạo c3: c1 cũ hơn nhưng có proposal đang mở -> phải giữ c1 và evict c2.
    c3 = store.create("user:A")
    assert store.get(c1.id, "user:A") is c1
    assert store.get(c2.id, "user:A") is None
    assert store.get(c3.id, "user:A") is c3

    # Gắn proposal cho c3 -> cả 2 slot của user:A đều có proposal còn hạn -> từ chối tạo mới.
    c3.harness.proposal = Proposal("p3", {"journeys": []}, 1_900_000, {"type": "proposal"})
    store.save(c3)
    with pytest.raises(ChatLimitError):
        store.create("user:A")
    assert store.get(c1.id, "user:A") is c1 and store.get(c3.id, "user:A") is c3

    # Sau khi proposal của c1 hết hạn 15 phút, c1 tự trở nên evictable và tạo chat mới thành công.
    c1.harness.proposal.created_at -= PROPOSAL_TTL_SECONDS + 10.0
    c4 = store.create("user:A")
    assert store.get(c1.id, "user:A") is None
    assert store.get(c3.id, "user:A") is c3
    assert store.get(c4.id, "user:A") is c4


def test_sqlite_v3_migration_backfills_proposal_expires_at_and_protects_live_proposal(tmp_path):
    import json
    import sqlite3
    import time
    from flight_agent.chat import Chats
    db = tmp_path / "v3.sqlite3"
    now = time.time()
    payload_with_prop = json.dumps({
        "shown": [{"from": "user", "text": "Đặt vé"}],
        "history": [],
        "constraints": None,
        "found": [],
        "proposal": {
            "id": "p-old", "body": {"journeys": []}, "total": 1_850_000,
            "card": {"type": "proposal"}, "action": "hold", "created_at": now,
        },
        "known_names": {},
    })
    payload_plain = json.dumps({"shown": [], "history": [], "constraints": None, "found": [],
                                "proposal": None, "known_names": {}})
    with sqlite3.connect(db) as conn:
        conn.execute(
            "CREATE TABLE chats (id TEXT PRIMARY KEY, owner TEXT NOT NULL, title TEXT NOT NULL DEFAULT '', "
            "updated_at REAL NOT NULL, payload TEXT NOT NULL)"
        )
        conn.execute("INSERT INTO chats VALUES ('c-prop', 'user:3', 'Đặt vé', ?, ?)", (now - 50, payload_with_prop))
        conn.execute("INSERT INTO chats VALUES ('c-plain', 'user:3', '', ?, ?)", (now - 10, payload_plain))

    store = Chats(db, max_chats_per_owner=2)
    c_new = store.create("user:3")
    # c-prop cũ hơn nhưng có proposal còn hạn từ DB v3 -> phải được giữ lại, c-plain bị evict.
    kept = store.get("c-prop", "user:3")
    assert kept is not None and kept.harness.proposal is not None and kept.harness.proposal.id == "p-old"
    assert store.get("c-plain", "user:3") is None
    assert store.get(c_new.id, "user:3") is c_new
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_chat.py -k "per_owner or v3_migration" -v`
Expected: FAIL với `TypeError: Chats.__init__() got an unexpected keyword argument 'max_chats_per_owner'` / `ImportError: cannot import name 'ChatLimitError'`.

- [ ] **Step 3: Implement giới hạn theo `owner` và bảo vệ `Proposal` trong `agent/flight_agent/chat.py`**

Cập nhật `agent/flight_agent/chat.py`:
1. Import thêm `PROPOSAL_TTL_SECONDS` từ `flight_agent.core`.
2. Thay `MAX_CHATS = 500` bằng `MAX_CHATS_PER_OWNER = 30`, định nghĩa `class ChatLimitError(Exception): pass`.
3. Cập nhật `Chats.__init__(self, db_path: str | Path = ":memory:", max_chats_per_owner: int = MAX_CHATS_PER_OWNER)`:
   - Lưu `self._max_chats_per_owner = max_chats_per_owner`.
   - Nếu bảng cũ thiếu `owner`: `DROP TABLE chats` rồi đặt `cols = set()`.
   - Tạo bảng `chats` có thêm cột `proposal_expires_at REAL`.
   - Nếu bảng đã tồn tại (`cols` không rỗng) và `"proposal_expires_at" not in cols`: chạy `ALTER TABLE chats ADD COLUMN proposal_expires_at REAL`, rồi duyệt `SELECT id, payload FROM chats` để cập nhật `proposal_expires_at = prop["created_at"] + PROPOSAL_TTL_SECONDS` cho các dòng có `proposal`.
4. Viết các helper nội bộ (gọi bên trong `with self._db_lock, self._conn:`, **không** lồng `with self._conn:` lồng nhau):
   - `_has_live_proposal(self, chat_id: str, proposal_expires_at: float | None, now: float) -> bool`: nếu `chat_id` đang ở `self._chats` thì kiểm `bool(c.harness.proposal and not c.harness.proposal.is_expired(now))`; ngược lại kiểm `proposal_expires_at is not None and proposal_expires_at > now`.
   - `_purge_expired(self, now: float) -> None`: xoá mọi chat quá `CHAT_TTL_SECONDS` khỏi `self._chats` (đặt `c.deleted = True`) và `DELETE FROM chats WHERE updated_at < ?`.
   - `_evict_owner(self, owner: str, target_max: int, now: float, keep_id: str | None = None, strict: bool = False) -> None`: đọc `SELECT id, proposal_expires_at FROM chats WHERE owner = ? ORDER BY updated_at ASC, rowid ASC`; tính `need = len(rows) - target_max`; nếu `need <= 0` thì thoát; lọc `evictable` (bỏ `keep_id` và mọi chat đang có live proposal); nếu `strict and len(evictable) < need` thì ném `ChatLimitError("Bạn đang có quá nhiều đề xuất chờ duyệt. Vui lòng duyệt, sửa hoặc xoá bớt cuộc trò chuyện cũ.")` trước khi xoá bất kỳ dòng nào; sau đó evict `evictable[:need]` (đặt `deleted = True` nếu có trong RAM, pop khỏi `self._chats`, `DELETE FROM chats WHERE id = ? AND owner = ?`).
   - `_serialize(self, chat: Chat, now: float) -> tuple[str, float | None]`: cập nhật `chat.title` nếu trống, xoá `h.proposal` nếu `is_expired(now)`, trả `(payload_json, proposal_expires_at)`.
5. Cập nhật `create(self, owner: str) -> Chat` và `save(self, chat: Chat) -> None` dùng các helper trên (trong đúng 1 khối `with self._db_lock, self._conn:`):
   - `create`: `_purge_expired(now)` → `_evict_owner(owner, self._max_chats_per_owner - 1, now, strict=True)` → khởi tạo `Chat(uuid4().hex, owner, updated_at=now)` → ghi vào `self._chats` và `INSERT OR REPLACE` kèm `proposal_expires_at`.
   - `save`: bỏ qua nếu `chat.deleted`; `_purge_expired(now)` → `INSERT OR REPLACE` kèm `proposal_expires_at` → `_evict_owner(chat.owner, self._max_chats_per_owner, now, keep_id=chat.id, strict=False)`.
   - Xoá hoàn toàn 2 khối evict toàn cục cũ (`if len(self._chats) > MAX_CHATS` và `DELETE FROM chats WHERE id NOT IN (...)`).

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd agent; uv run pytest tests/test_chat.py -v`
Expected: PASS toàn bộ test trong `test_chat.py`, gồm 3 test mới và toàn bộ test cũ.

- [ ] **Step 5: Commit**

```powershell
git add agent/flight_agent/chat.py agent/tests/test_chat.py
git commit -m "fix(agent): gioi han so chat theo owner va bao ve proposal dang mo (H-01)"
```

---

### Task 3: Rate-limit `POST /agent/chats` và trả HTTP `409` khi chạm trần `Proposal` (H-01 phần HTTP API)

**Files:**
- Modify: `agent/flight_agent/app.py:20-91`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:28`
- Test: `agent/tests/test_app.py`

**Interfaces:**
- Consumes: `ChatLimitError`, `MAX_CHATS_PER_OWNER`, `Chats(db_path, max_chats_per_owner=...)` từ `flight_agent.chat` (Task 2).
- Produces (trong `agent/flight_agent/app.py`):
  - `create_app(..., chat_rate_limit: int = 10, max_chats_per_owner: int = MAX_CHATS_PER_OWNER) -> FastAPI`
  - `POST /agent/chats`:
    - Gọi `owner = require_owner(request)` (401/403 trước).
    - Gọi `check_chat_rate_limit(owner)` dùng bucket riêng theo `owner` (`chat_rate_limit` / `rate_window`); vượt ngưỡng ném `HTTPException(429, "Bạn tạo cuộc trò chuyện mới quá nhanh. Vui lòng chờ ít giây rồi thử lại.")`.
    - Gọi `chats.create(owner)`; nếu dính `ChatLimitError as e` thì ném `HTTPException(409, str(e))`.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_app.py`

Thêm các test sau vào cuối `agent/tests/test_app.py`:

```python
def test_create_chat_is_rate_limited_per_owner_independently_of_messages():
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    app = create_app(model=scripted(*hold_flow() * 2), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26",
                     rate_limit=2, chat_rate_limit=2)
    c = TestClient(app)
    h_a, h_b = {"Cookie": "JSESSIONID=s1"}, {"Cookie": "JSESSIONID=s2"}

    chat_a1 = c.post("/agent/chats", headers=h_a)
    chat_a2 = c.post("/agent/chats", headers=h_a)
    blocked_a = c.post("/agent/chats", headers=h_a)
    assert chat_a1.status_code == 201 and chat_a2.status_code == 201
    assert blocked_a.status_code == 429 and "quá nhanh" in blocked_a.json()["detail"]

    # Bucket theo owner độc lập: user B vẫn tạo chat bình thường, và user A vẫn gửi đủ 2 tin nhắn.
    assert c.post("/agent/chats", headers=h_b).status_code == 201
    cid = chat_a1.json()["chatId"]
    assert c.post(f"/agent/chats/{cid}/messages", json={"text": "1"}, headers=h_a).status_code == 200
    assert c.post(f"/agent/chats/{cid}/messages", json={"text": "2"}, headers=h_a).status_code == 200


def test_create_chat_returns_409_when_all_owner_slots_have_open_proposals_and_isolates_other_users():
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    app = create_app(model=scripted(*hold_flow() * 3), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26",
                     chat_rate_limit=20, max_chats_per_owner=2)
    c = TestClient(app)
    h_a, h_b = {"Cookie": "JSESSIONID=s1"}, {"Cookie": "JSESSIONID=s2"}

    # User B tạo 1 chat có proposal đang mở.
    chat_b = c.post("/agent/chats", headers=h_b).json()["chatId"]
    pid_b = sent(c, chat_b, "Đặt vé", h_b)["cards"][-1]["proposalId"]

    # User A tạo 2 chat đều có proposal đang mở -> chat thứ 3 của A bị 409.
    for _ in range(2):
        cid = c.post("/agent/chats", headers=h_a).json()["chatId"]
        sent(c, cid, "Đặt vé", h_a)
    r = c.post("/agent/chats", headers=h_a)
    assert r.status_code == 409 and "đề xuất" in r.json()["detail"]

    # User B hoàn toàn không bị ảnh hưởng và vẫn duyệt được proposal của mình.
    assert c.get(f"/agent/chats/{chat_b}", headers=h_b).json()["proposalId"] == pid_b
    held = c.post(f"/agent/chats/{chat_b}/proposals/{pid_b}/approve", headers=h_b)
    assert held.status_code == 200 and held.json()["cards"][0]["type"] == "held"
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_app.py -k "create_chat_is_rate_limited or all_owner_slots" -v`
Expected: FAIL với `TypeError: create_app() got an unexpected keyword argument 'chat_rate_limit'`.

- [ ] **Step 3: Implement `chat_rate_limit` và xử lý `ChatLimitError` trong `agent/flight_agent/app.py`**

Cập nhật `agent/flight_agent/app.py`:
1. Import thêm `ChatLimitError`, `MAX_CHATS_PER_OWNER` từ `flight_agent.chat`.
2. Thêm 2 tham số cuối có mặc định vào `create_app`: `chat_rate_limit: int = 10, max_chats_per_owner: int = MAX_CHATS_PER_OWNER`.
3. Khởi tạo `chats = Chats(db_path or os.environ.get("AGENT_DB_PATH", ":memory:"), max_chats_per_owner=max_chats_per_owner)`.
4. Tách helper `_check_bucket(buckets: dict[str, deque[float]], owner: str, limit: int, detail: str) -> None` dùng chung `rate_lock` và `rate_window` cho 2 dict riêng `rate_buckets` (nhắn tin, giữ nguyên thông báo `"Bạn gửi tin nhắn quá nhanh. Vui lòng chờ ít giây rồi thử lại."`) và `chat_rate_buckets` (tạo chat mới, thông báo `"Bạn tạo cuộc trò chuyện mới quá nhanh. Vui lòng chờ ít giây rồi thử lại."`).
5. Trong `create_chat(request: Request)`:
   - Gọi `owner = require_owner(request)` → `check_chat_rate_limit(owner)` → `chats.create(owner)` trong `try ... except ChatLimitError as e: raise HTTPException(409, str(e))`.

- [ ] **Step 4: Run test suite to verify it passes**

Run: `cd agent; uv run pytest tests/test_app.py tests/test_chat.py -v`
Expected: PASS toàn bộ test trong `test_app.py` và `test_chat.py`.

- [ ] **Step 5: Tick H-01 trong spec và Commit**

Cập nhật dòng `**H-01**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/app.py agent/tests/test_app.py docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): rate-limit POST /agent/chats va tra 409 khi day slot proposal (H-01)"
```

---

### Task 4: Chống TOCTOU khi `approve()` bằng re-quote trước khi gọi `POST /api/bookings` (H-02)

**Files:**
- Modify: `agent/flight_agent/core.py:265-278, 851-893`
- Modify: `agent/flight_agent/chat.py:287-320`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:29`
- Test: `agent/tests/test_chat.py`, `agent/tests/test_app.py`

**Interfaces:**
- Consumes: `Backend.post("/api/bookings/quote", proposal.body)` (trả dict có `"totalAmount"` hoặc ném `BackendError`), `_vnd()` trong `agent/flight_agent/core.py`.
- Produces:
  - Trong `Harness` (`agent/flight_agent/core.py`):
    - Thêm 2 field đặt lại mỗi lượt trong `begin_turn()`: `price_change: tuple[int, int | None] | None = None` và `requote_error: str | None = None`.
    - Trong `Harness.handoff()`: hỗ trợ 2 `stop_reason` mới:
      - `"price_changed"`: nếu `self.price_change` là `(old, new)` với `new is not None` thì câu hỏi là `f"Giá vé đã thay đổi từ {_vnd(old)} đ sang {_vnd(new)} đ so với thẻ đã duyệt, nên hệ thống chưa giữ chỗ. Bạn nhắn mình báo giá lại hay tự đặt trên {url}?"`; ngược lại `f"Giá vé đã thay đổi so với thẻ đã duyệt, nên hệ thống chưa giữ chỗ. Bạn nhắn mình báo giá lại hay tự đặt trên {url}?"`.
      - `"requote_failed"`: nếu có `self.requote_error` thì `f"Không thể giữ chỗ theo thẻ đã duyệt vì kiểm tra lại giá thất bại ({self.requote_error}). Bạn nhắn mình tìm lại hay tự đặt trên {url}?"`; ngược lại `f"Không thể giữ chỗ theo thẻ đã duyệt vì kiểm tra lại giá thất bại. Bạn nhắn mình tìm lại hay tự đặt trên {url}?"`.
    - Cả hai lý do đều giữ `doneSoFar` chứa `"Chưa giữ chỗ, chưa trừ tiền."` (vì `held_code` và `cancel_code` đều là `None`).
  - Trong `approve()` (`agent/flight_agent/chat.py`, nhánh `proposal.action != "cancel"`):
    - Ngay trước `backend.post("/api/bookings", proposal.body)`, gọi `fresh = backend.post("/api/bookings/quote", proposal.body)`:
      - Nếu `BackendError as e`: nếu `e.status in (401, 403)` thì gọi `h.backend_error(e)`; ngược lại gán `h.requote_error = e.detail or e.code` và `h.stop("requote_failed")`. Sau đó trả `_handoff(chat)`, gọi `store.save(chat)` (nếu `store is not None`) và `log_turn(chat.id, "approve", h, ...)`. Tuyệt đối không gọi `POST /api/bookings`.
      - Nếu `fresh.get("totalAmount") != proposal.total`: gán `h.price_change = (proposal.total, fresh.get("totalAmount"))`, `h.stop("price_changed")`, trả `_handoff(chat)`, lưu `store.save(chat)` và `log_turn(chat.id, "approve", h, ...)`. Tuyệt đối không gọi `POST /api/bookings`.
    - Nhánh `hold_mismatch` phía sau (khi đọc lại booking sau `POST /api/bookings` bị lệch trong khoảng mili-giây giữa re-quote và hold) giữ nguyên hành vi an toàn không tự xoá mù booking thật, có comment giải thích rõ ràng.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_chat.py` và `agent/tests/test_app.py`

Thêm vào cuối `agent/tests/test_chat.py`:

```python
def test_approve_aborts_before_hold_when_price_changes_up_or_down(tmp_path):
    from tests.fakes import itinerary
    for new_price, expected_text in ((2_100_000, "2.100.000 đ"), (1_650_000, "1.650.000 đ")):
        db = tmp_path / f"price-{new_price}.sqlite3"
        store = Chats(db)
        fake = FakeBackend(flights=[itinerary(122, "VN122", "08:10", 1_850_000)])
        chat = store.create("user:3")
        model = scripted(
            call("set_constraints", **ROUTE),
            call("search_flights"),
            call("propose_hold", flight_ids=[122], fare_family_id=1, passengers=[PAX]),
            AIMessage(content="Bấm Giữ chỗ nhé."),
        )
        out = turn(chat, model, "Đặt vé", fake.backend(), TODAY, store=store)
        pid = out["cards"][-1]["proposalId"]

        # Giá đổi trong cửa sổ 15 phút trước khi khách bấm Giữ chỗ.
        fake.flights = [itinerary(122, "VN122", "08:10", new_price)]
        result = approve(chat, scripted(), pid, fake.backend(), TODAY, store=store)

        assert fake.holds == []
        assert chat.harness.stop_reason == "price_changed"
        assert [c["type"] for c in result["cards"]] == ["handoff"]
        card = result["cards"][0]
        assert "Chưa giữ chỗ, chưa trừ tiền." in card["doneSoFar"]
        assert "1.850.000 đ" in card["question"] and expected_text in card["question"]
        # Proposal đã bị huỷ bền vững cả trên SQLite.
        reloaded = Chats(db).get(chat.id, "user:3")
        assert reloaded is not None and reloaded.harness.proposal is None


def test_approve_aborts_before_hold_when_requote_fails():
    for err, expected_reason, expected_substr in (
        ((409, "VOUCHER_INVALID"), "requote_failed", "Lỗi VOUCHER_INVALID"),
        ((409, "SEATS_UNAVAILABLE"), "requote_failed", "Lỗi SEATS_UNAVAILABLE"),
        ((503, "SERVICE_UNAVAILABLE"), "requote_failed", "Lỗi SERVICE_UNAVAILABLE"),
        ((401, "UNAUTHENTICATED"), "unauthenticated", "Phiên đăng nhập đã hết hạn"),
        ((403, "FORBIDDEN"), "forbidden", "tài khoản khách hàng"),
    ):
        fake = FakeBackend()
        chat, _, out = proposed(fake)
        pid = out["cards"][-1]["proposalId"]
        fake.quote_error = err

        result = approve(chat, scripted(), pid, fake.backend(), TODAY)
        assert fake.holds == []
        assert chat.harness.stop_reason == expected_reason
        assert [c["type"] for c in result["cards"]] == ["handoff"]
        assert "Chưa giữ chỗ, chưa trừ tiền." in result["cards"][0]["doneSoFar"]
        assert expected_substr in result["cards"][0]["question"]
        with pytest.raises(LookupError):
            approve(chat, scripted(), pid, fake.backend(), TODAY)
```

Thêm vào cuối `agent/tests/test_app.py`:

```python
def test_approve_endpoint_stops_on_price_change_without_creating_booking():
    from tests.fakes import itinerary
    fake = FakeBackend(flights=[itinerary(122, "VN122", "08:10", 1_850_000)])
    c = client(fake, *hold_flow())
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c, chat, "Đặt vé", h)["cards"][-1]["proposalId"]

    fake.flights = [itinerary(122, "VN122", "08:10", 2_050_000)]
    res = c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h)
    assert res.status_code == 200
    assert res.json()["cards"][0]["type"] == "handoff"
    assert "2.050.000 đ" in res.json()["cards"][0]["question"]
    assert fake.holds == []
    # Thẻ duyệt đã đóng trong read-back và không thể duyệt lại.
    assert c.get(f"/agent/chats/{chat}", headers=h).json()["proposalId"] is None
    assert c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h).status_code == 404
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_chat.py tests/test_app.py -k "price_change or requote_fails" -v`
Expected: FAIL vì `POST /api/bookings` vẫn bị gọi (`assert fake.holds == []` thất bại).

- [ ] **Step 3: Implement re-quote trong `approve()` (`agent/flight_agent/chat.py`) và stop reasons trong `Harness` (`agent/flight_agent/core.py`)**

1. Trong `agent/flight_agent/core.py`:
   - Thêm 2 field vào `Harness`: `price_change: tuple[int, int | None] | None = None` và `requote_error: str | None = None`, và reset cả 2 về `None` trong `Harness.begin_turn()`.
   - Trong `Harness.handoff()`: tính câu hỏi cho `"price_changed"` và `"requote_failed"` đúng nội dung tiếng Việt đã chốt ở khối **Interfaces**, đưa vào dict `questions`.
2. Trong `agent/flight_agent/chat.py`:
   - Trong `approve()`, ngay đầu nhánh `hold` (sau khối `if proposal.action == "cancel":`, trước `backend.post("/api/bookings", proposal.body)`), thêm khối re-quote `fresh = backend.post("/api/bookings/quote", proposal.body)` xử lý `BackendError` (`401`/`403` → `h.backend_error(e)`, lỗi khác → `h.requote_error = e.detail or e.code; h.stop("requote_failed")`) và lệch giá (`fresh.get("totalAmount") != proposal.total` → `h.price_change = (proposal.total, fresh.get("totalAmount")); h.stop("price_changed")`). Cả hai nhánh đều gọi `_handoff(chat)`, `store.save(chat)` (khi `store is not None`), `log_turn(chat.id, "approve", h, ...)` rồi `return out`.
   - Tại nhánh `if not done:` (`hold_mismatch`), thêm comment 1–2 dòng ghi rõ: kiểm tra lại bằng `/quote` đã chặn TOCTOU 15 phút; nếu vẫn lệch trong cửa sổ mili-giây sau khi tạo đơn hoặc đọc lại lỗi thì bàn giao link `/bookings/{code}`, không tự ý huỷ mù đơn thật.

- [ ] **Step 4: Run full agent test suite to verify everything passes**

Run: `cd agent; uv run pytest -v`
Expected: PASS toàn bộ test suite (183 test cũ + 9 test mới, 0 failed).

- [ ] **Step 5: Tick H-02 trong spec và Commit**

Cập nhật dòng `**H-02**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/core.py agent/flight_agent/chat.py agent/tests/test_chat.py agent/tests/test_app.py docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): re-quote truoc khi giu cho trong approve() de chong TOCTOU (H-02)"
```
