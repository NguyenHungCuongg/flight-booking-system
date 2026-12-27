# Đợt 2 Hardening Trợ lý Đặt vé — Chống DoS, Denial of Wallet & Quản lý đồng thời Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Khắc phục trọn bộ 3 lỗ hổng mức P1 trong Đợt 2 kiểm toán Trợ lý Đặt vé: chặn chạy đồng thời theo `owner` (`409 Conflict`) kèm bật SQLite `WAL` và `busy_timeout` (H-04), áp hạn mức token theo giờ/ngày cho từng `owner` lưu bền vững trong SQLite chống Denial of Wallet (H-05), và giới hạn kết nối SSE toàn service kèm heartbeat `: ping` và huỷ sớm vòng ReAct qua `cancel_event` khi client ngắt kết nối hoặc bấm "Dừng" (H-06).

**Architecture:** Thay đổi tập trung chủ yếu ở `agent/flight_agent/` (`chat.py`, `core.py`, `react.py`, `app.py`) và 1 sửa nhỏ tương thích SSE comment trên `frontend/src/app/assistant/agent-api.ts` (không đụng `backend/`). `Chats` bật SQLite `WAL` + `busy_timeout = 5000` và thêm bảng `token_usage` cộng dồn `harness.tokens_used` theo cửa sổ trượt 1 giờ / 24 giờ trong khối `finally` của `turn()`. `Harness` nhận `cancel_event: threading.Event` qua `begin_turn()`: `before_model()` và middleware model ở `react.py` ném `StopRun` khi đã huỷ (đúng chỗ harness vốn ném `StopRun`), còn `_execute()` trả `denied` không chạy tool (giống nhánh `loop`), vì vậy không ném ngoại lệ từ bên trong bước tool của LangGraph. Tầng HTTP `app.py` dùng `active_lock` duy nhất quản lý `active_owners` (`409`) và `active_streams` (`429` khi chạm trần toàn service), chuyển SSE generator sang `async def` poll hàng đợi mỗi 50 ms kết hợp lớp `_CancelOnCloseStream(StreamingResponse)` để đảm bảo set `cancel_event` và nhả slot ngay khi client đóng kết nối, đồng thời gửi `: ping\n\n` sau mỗi `sse_heartbeat` giây không có sự kiện (và cập nhật `sseEvents()` ở frontend bỏ qua SSE comment `:`).

**Tech Stack:** Python 3.12+, FastAPI, Starlette, `sqlite3` (stdlib), `asyncio`/`threading` (stdlib), `httpx`, `pytest`, `uv`; TypeScript / Next.js 16 / Playwright unit test cho parser SSE phía frontend.

**Spec:** [docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md](../specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md) (Mục 1, 2, 3 — Đợt 2: H-04, H-05, H-06) · Thiết kế nền [docs/superpowers/specs/2026-10-26-tro-ly-dat-ve-agent-design.md](../specs/2026-10-26-tro-ly-dat-ve-agent-design.md).

## Global Constraints

- **Giữ nguyên 5 bất biến an toàn của Trợ lý (spec §1):** không có lệnh ghi (`POST /api/bookings`, `POST /api/bookings/{code}/cancel`) khi khách chưa duyệt thẻ và dữ liệu thực thi khớp 100% thẻ đã duyệt; `is_done()` vẫn đọc lại `GET /api/bookings/{code}` để xác nhận; `Backend` chỉ chuyển tiếp nguyên header `X-XSRF-TOKEN` từ trình duyệt (không tự đọc từ cookie); service `agent` lỗi không ảnh hưởng các trang khác; mọi điểm dừng bất thường trả về thẻ `handoff`.
- **Phạm vi sửa tối thiểu:** chỉ sửa `agent/flight_agent/`, `agent/tests/`, `frontend/src/app/assistant/agent-api.ts`, `frontend/e2e/agent-stream.spec.ts` và tích `[x]` vào file spec; không sửa `backend/`, không thêm dependency mới vào `agent/pyproject.toml` hay `frontend/package.json`.
- **Tương thích ngược chữ ký hàm:** mọi tham số mới trên `create_app()`, `Harness.begin_turn()`, `turn()` đều có giá trị mặc định, không làm vỡ toàn bộ 192 test agent và test frontend hiện có (`GET /agent/chats/{id}` vẫn chờ `chat.lock`, `DELETE /agent/chats/{id}` vẫn trả `204` ngay lập tức).
- **Ngôn ngữ:** mọi thông báo lỗi HTTP, câu hỏi thẻ `handoff`, docstring và comment đều viết bằng tiếng Việt.
- **Môi trường lệnh:** Windows PowerShell 5.1 — chạy lệnh bằng `cd agent; uv run pytest ...` hoặc `cd frontend; ...` (không dùng `&&`).

## Review Focus

1. **Frontend `sseEvents()` nhận heartbeat `: ping\n\n` từ server:** hiện tại `frontend/src/app/assistant/agent-api.ts:241` gọi thẳng `JSON.parse(block.replace(/^data: /, ""))`, nên bất kỳ comment SSE `: ping\n\n` nào cũng ném `SyntaxError` làm gãy phiên chat trên UI; phải bỏ qua block rỗng và block bắt đầu bằng `:` kể cả khi bị cắt giữa các chunk (được kiểm trong Task 5).
2. **Chồng chéo giữa `send` và `approve` theo cả hai chiều, và cô lập theo `owner`:** cùng `owner` gọi `send` khi `approve` đang chạy (hoặc ngược lại) phải nhận ngay `409 Conflict` mà không chờ `chat.lock`, đồng thời không làm rò rỉ slot `active_owners` khi `send`/`approve` gặp `429`/`404`/crash; trong lúc đó `owner` khác vẫn chạy song song bình thường (được kiểm trong Task 1).
3. **Kế toán token khi lượt lỗi/huỷ/xoá chat giữa chừng và tính bền vững qua restart:** mọi token đã tiêu thụ trước khi lượt crash, timeout, bị huỷ (`cancel_event`) hoặc bị xoá chat giữa chừng đều phải được ghi vào SQLite `token_usage` trong `finally` của `turn()`, tồn tại sau khi khởi tạo lại `Chats(db_path)`, tự hết hiệu lực sau 1 giờ / 24 giờ, và không để user A vượt hạn mức chặn user B (được kiểm trong Task 2 & Task 3).
4. **Hạn mức token bị `429` không tiêu hao `rate_buckets` và không rò rỉ slot đồng thời:** khi `check_token_quota(owner)` ném `429`, slot `active_owners` (và `active_streams` ở Task 5) phải được giải phóng ngay để khi cửa sổ hết hạn hoặc user gửi lại không bị kẹt `409` hoặc `429` "nhiều yêu cầu cùng lúc" (được kiểm trong Task 3 & Task 5).
5. **Huỷ sớm bằng `cancel_event` không ghi đè lỗi trước đó và không rò rỉ `Proposal` chưa hiển thị:** nếu tool đã đặt `stop_reason` (vd `"unauthenticated"`, `"no_match"`) trước khi `cancel_event` bật thì giữ nguyên lý do gốc; nếu `cancel_event` dừng lượt sau khi `propose_hold` đã tạo đề xuất mới thì phải khôi phục `h.proposal = before` để F5 không mở thẻ duyệt ma (được kiểm trong Task 4 & Task 5).

## File Structure

```text
agent/flight_agent/chat.py      H-04: bật PRAGMA busy_timeout=5000 và PRAGMA journal_mode=WAL (khi không
                                phải :memory:) trong Chats.__init__ (Task 1).
                                H-05: bảng SQLite token_usage + index, hằng số HOURLY_TOKEN_LIMIT=150_000,
                                DAILY_TOKEN_LIMIT=500_000, Chats.record_tokens(), Chats.token_usage(),
                                ghi nhận tokens_used trong finally của turn() (Task 2).
                                H-06: nhận cancel_event trong turn(), truyền vào begin_turn(), khôi phục
                                h.proposal = before khi stop_reason == "cancelled" (Task 4).
agent/flight_agent/core.py      H-06: field cancel_event trên Harness, nhận qua begin_turn(), helper
                                cancelled() / check_cancelled(), StopRun trong before_model(), trả denied
                                trước khi chạy tool trong _execute(), câu hỏi handoff "cancelled" (Task 4).
agent/flight_agent/react.py     H-06: gọi harness.check_cancelled() sau khi cộng tokens_used trong
                                middleware budget (Task 4).
agent/flight_agent/app.py       H-04: active_owners + active_lock chặn chạy đồng thời theo owner (409)
                                trên send() và approve_proposal(), nhả slot trước events.put(None) (Task 1).
                                H-05: tham số hourly_token_limit / daily_token_limit (đọc env tương ứng),
                                check_token_quota(owner) -> 429 trước khi mở stream (Task 3).
                                H-06: MAX_CONCURRENT_STREAMS=20, SSE_HEARTBEAT_SECONDS=15.0,
                                SSE_POLL_SECONDS=0.05, lớp _CancelOnCloseStream(StreamingResponse), async
                                stream() gửi ": ping\n\n", set cancel_event và giảm active_streams khi đóng
                                kết nối, trả 429 khi chạm trần SSE toàn service (Task 5).
frontend/src/app/assistant/agent-api.ts
                                H-06: bỏ qua SSE comment (bắt đầu bằng ":") và block rỗng trong sseEvents()
                                để tương thích heartbeat ": ping\n\n" (Task 5).
agent/tests/test_chat.py        Test H-04 SQLite WAL & busy_timeout (Task 1); H-05 token_usage cửa sổ
                                giờ/ngày, restart, crash/delete (Task 2); H-06 turn() huỷ sớm & khôi phục
                                proposal (Task 4).
agent/tests/test_harness.py     Test H-06 cancel_event trong before_model() và _execute() (không gọi
                                backend), không ghi đè stop_reason có sẵn (Task 4).
agent/tests/test_app.py         Test H-04 409 cùng/khác chat_id, send↔approve, cô lập owner, không rò rỉ
                                slot (Task 1); H-05 429 theo ngày/giờ, env var, restart, cô lập owner
                                (Task 3); H-06 đóng stream giữa chừng huỷ ReAct, heartbeat : ping, trần
                                max_concurrent_streams trả 429 và hồi phục (Task 5).
frontend/e2e/agent-stream.spec.ts
                                Test H-06 sseEvents() bỏ qua heartbeat ": ping\n\n" kể cả bị cắt chunk (Task 5).
docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
                                Tích [x] trạng thái H-04 (Task 1), H-05 (Task 3), H-06 (Task 5).
```

---

### Task 1: Bật SQLite `WAL` + `busy_timeout` và chặn chạy đồng thời theo `owner` (`409 Conflict`) (H-04)

**Files:**
- Modify: `agent/flight_agent/chat.py:60-76`
- Modify: `agent/flight_agent/app.py:45-49, 129-191`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:31`
- Test: `agent/tests/test_chat.py`, `agent/tests/test_app.py`

**Interfaces:**
- Consumes: `Chats.__init__`, `require_owner`, `chat_of`, `check_rate_limit` hiện có.
- Produces:
  - Trong `Chats.__init__` (`agent/flight_agent/chat.py`): cấu hình `PRAGMA busy_timeout = 5000` (luôn bật) và `PRAGMA journal_mode = WAL` (khi `str(db_path) != ":memory:"`) ngay sau `sqlite3.connect(...)`, trước khi mở giao dịch `with self._conn:`.
  - Trong `create_app()` (`agent/flight_agent/app.py`):
    - `active_owners: set[str] = set()` và `active_lock = threading.Lock()` (dùng lại ở Task 5 để bảo vệ thêm `active_streams`).
    - `BUSY_DETAIL = "Trợ lý đang xử lý yêu cầu trước đó của bạn. Vui lòng chờ ít giây rồi thử lại."` (hằng số module; sau khi bấm "Dừng", luồng nền cần tới bước kiểm tra kế tiếp mới nhả slot nên khách có thể gặp câu này vài giây).
    - `acquire_owner(owner: str) -> None`: dưới `active_lock`, nếu `owner in active_owners` ném `HTTPException(409, BUSY_DETAIL)`; ngược lại thêm `owner` vào `active_owners`.
    - `release_owner(owner: str) -> None`: dưới `active_lock`, gọi `active_owners.discard(owner)`.
    - `POST /agent/chats/{chat_id}/messages` (`send`) và `POST /agent/chats/{chat_id}/proposals/{proposal_id}/approve` (`approve_proposal`) đều gọi `acquire_owner(owner)` ngay sau `chat_of(...)` và nhả bằng `release_owner(owner)` trong `finally` (ở `send`, nhả trước `events.put(None)` trong `run()`, và nhả trong `except BaseException:` nếu `check_rate_limit` hoặc khởi chạy thread ném lỗi trước khi `run` chạy).

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_chat.py` và `agent/tests/test_app.py`

Thêm vào cuối `agent/tests/test_chat.py`:

```python
def test_sqlite_enables_busy_timeout_and_wal_for_file_db(tmp_path):
    file_store = Chats(tmp_path / "wal.sqlite3")
    assert file_store._conn.execute("PRAGMA busy_timeout").fetchone()[0] == 5000
    assert file_store._conn.execute("PRAGMA journal_mode").fetchone()[0].lower() == "wal"

    mem_store = Chats(":memory:")
    assert mem_store._conn.execute("PRAGMA busy_timeout").fetchone()[0] == 5000
    assert mem_store._conn.execute("PRAGMA journal_mode").fetchone()[0].lower() == "memory"
```

Thêm vào cuối `agent/tests/test_app.py`:

```python
def test_concurrent_messages_from_same_owner_return_409_immediately_while_other_owner_runs():
    fake = FakeBackend(
        search_delay=0.35,
        me_by_session={
            "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
            "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
        },
    )
    # Hai lượt chạy song song dùng chung một model kịch bản, nên thứ tự câu trả lời bám theo thời gian:
    # A: set_constraints, search_flights (backend chậm 0,35s) ... B chen vào giữa: "Chào B" ... A: "Xong A".
    c = client(fake, call("set_constraints", **ROUTE), call("search_flights"),
               AIMessage(content="Chào B"), AIMessage(content="Xong A"))
    h_a, h_b = {"Cookie": "JSESSIONID=s1"}, {"Cookie": "JSESSIONID=s2"}
    chat_a1 = c.post("/agent/chats", headers=h_a).json()["chatId"]
    chat_a2 = c.post("/agent/chats", headers=h_a).json()["chatId"]
    chat_b = c.post("/agent/chats", headers=h_b).json()["chatId"]

    first_res = []
    t = threading.Thread(
        target=lambda: first_res.append(c.post(f"/agent/chats/{chat_a1}/messages", json={"text": "Đặt vé"}, headers=h_a))
    )
    t.start()
    time.sleep(0.08)

    # Cùng owner trên cùng chat_id và khác chat_id đều nhận 409 ngay lập tức (không chờ request 1 xong).
    t0 = time.monotonic()
    r_same = c.post(f"/agent/chats/{chat_a1}/messages", json={"text": "Gửi đè"}, headers=h_a)
    r_other_chat = c.post(f"/agent/chats/{chat_a2}/messages", json={"text": "Chat khác"}, headers=h_a)
    elapsed = time.monotonic() - t0
    assert r_same.status_code == 409 and "đang xử lý" in r_same.json()["detail"]
    assert r_other_chat.status_code == 409 and "đang xử lý" in r_other_chat.json()["detail"]
    assert elapsed < 0.2

    # Owner khác không bị chặn và chạy xong trong lúc lượt của A vẫn đang chờ search_flights.
    r_b = c.post(f"/agent/chats/{chat_b}/messages", json={"text": "Chào"}, headers=h_b)
    assert events(r_b)[-1]["turn"]["reply"] == "Chào B"
    t.join()
    assert events(first_res[0])[-1]["turn"]["reply"] == "Xong A"


def test_send_and_approve_cannot_overlap_for_same_owner_and_release_slot_on_error():
    fake = FakeBackend(hold_delay=0.35, search_delay=0.0)
    app = create_app(model=scripted(*hold_flow(), AIMessage(content="Chào")), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26", rate_limit=10)
    c = TestClient(app)
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c, chat, "Đặt vé", h)["cards"][-1]["proposalId"]

    # approve đang chạy -> send bị 409 ngay lập tức.
    held_res = []
    t = threading.Thread(
        target=lambda: held_res.append(c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h))
    )
    t.start()
    time.sleep(0.08)
    t0 = time.monotonic()
    r_send = c.post(f"/agent/chats/{chat}/messages", json={"text": "Nhắn đè"}, headers=h)
    assert r_send.status_code == 409 and (time.monotonic() - t0) < 0.2
    t.join()
    assert held_res[0].status_code == 200

    # Sau khi approve lỗi 404 (proposal đã dùng) thì slot owner vẫn phải được nhả, send kế tiếp chạy bình thường.
    assert c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h).status_code == 404
    assert c.post(f"/agent/chats/{chat}/messages", json={"text": "Sau lỗi"}, headers=h).status_code == 200


def test_approve_returns_409_while_send_is_running_for_same_owner():
    fake = FakeBackend(search_delay=0.35)
    c = client(fake, *hold_flow(), *hold_flow())
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}
    chat1 = c.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c, chat1, "Đặt vé", h)["cards"][-1]["proposalId"]
    chat2 = c.post("/agent/chats", headers=h).json()["chatId"]

    t = threading.Thread(
        target=lambda: c.post(f"/agent/chats/{chat2}/messages", json={"text": "Tìm tiếp"}, headers=h)
    )
    t.start()
    time.sleep(0.08)
    t0 = time.monotonic()
    r = c.post(f"/agent/chats/{chat1}/proposals/{pid}/approve", headers=h)
    assert r.status_code == 409 and (time.monotonic() - t0) < 0.2
    t.join()
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_chat.py tests/test_app.py -k "busy_timeout_and_wal or concurrent_messages or cannot_overlap or approve_returns_409" -v`
Expected: FAIL (`PRAGMA busy_timeout` trả `0`, `journal_mode` trả `delete`, và các request song song chờ xong rồi trả `200` thay vì `409`).

- [ ] **Step 3: Implement SQLite WAL/`busy_timeout` trong `agent/flight_agent/chat.py` và chặn đồng thời theo `owner` trong `agent/flight_agent/app.py`**

1. Trong `Chats.__init__` ở `agent/flight_agent/chat.py`, ngay sau `self._conn = sqlite3.connect(str(db_path), check_same_thread=False)` (bên ngoài `with self._conn:` vì SQLite không cho đổi `journal_mode` trong transaction):
   - Chạy `self._conn.execute("PRAGMA busy_timeout = 5000")`.
   - Nếu `str(db_path) != ":memory:"`: chạy `self._conn.execute("PRAGMA journal_mode = WAL")`.
2. Trong `create_app()` ở `agent/flight_agent/app.py`:
   - Thêm `BUSY_DETAIL`, `active_owners: set[str] = set()`, `active_lock = threading.Lock()`, cùng `acquire_owner(owner: str) -> None` (ném `HTTPException(409, BUSY_DETAIL)`) và `release_owner(owner: str) -> None`.
   - Trong `send()`: sau `chat = chat_of(request, chat_id, owner)`, gọi `acquire_owner(owner)`; bọc `check_rate_limit(owner)` + `threading.Thread(target=run, daemon=True).start()` trong `try ... except BaseException: release_owner(owner); raise`; trong `run()` đặt `release_owner(owner)` ở `finally:` **trước** `events.put(None)` để client vừa nhận EOF có thể gửi lượt kế tiếp mà không bị race `409`.
   - Trong `approve_proposal()`: tách `owner = require_owner(request)` → `chat = chat_of(request, chat_id, owner)` → `acquire_owner(owner)` → bọc toàn bộ `with chat.lock:` trong `try ... finally: release_owner(owner)`.

- [ ] **Step 4: Run test suite to verify it passes**

Run: `cd agent; uv run pytest tests/test_chat.py tests/test_app.py -v`
Expected: PASS toàn bộ test trong `test_chat.py` và `test_app.py`, gồm 4 test mới và các test đồng thời hiện có (`test_reading_back_waits_for_the_running_turn`, `test_delete_chat_during_running_turn_returns_immediately_and_does_not_resurrect`).

- [ ] **Step 5: Tick H-04 trong spec và Commit**

Cập nhật dòng `**H-04**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/chat.py agent/flight_agent/app.py agent/tests/test_chat.py agent/tests/test_app.py docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): chan chay dong thoi theo owner (409) va bat SQLite WAL (H-04)"
```

---

### Task 2: Bảng SQLite `token_usage` và kế toán token trong `turn()` (H-05 phần lưu trữ)

**Files:**
- Modify: `agent/flight_agent/chat.py:24-28, 60-95, 248-308`
- Test: `agent/tests/test_chat.py`

**Interfaces:**
- Consumes: `Harness.tokens_used` (đã cộng trong `react.py`).
- Produces (trong `agent/flight_agent/chat.py`):
  - `HOURLY_TOKEN_LIMIT = 150_000`, `DAILY_TOKEN_LIMIT = 500_000`, `TOKEN_USAGE_RETENTION_SECONDS = 2 * 86_400.0`.
  - Trong `Chats.__init__`: tạo thêm bảng `token_usage (owner TEXT NOT NULL, recorded_at REAL NOT NULL, tokens INTEGER NOT NULL)` và index `idx_token_usage_owner_time ON token_usage(owner, recorded_at)`.
  - `Chats.record_tokens(self, owner: str, tokens: int, now: float | None = None) -> None`: bỏ qua nếu `tokens <= 0`; ngược lại `INSERT INTO token_usage` và dọn các dòng `recorded_at < ts - TOKEN_USAGE_RETENTION_SECONDS` dưới `with self._db_lock, self._conn:`.
  - `Chats.token_usage(self, owner: str, now: float | None = None) -> tuple[int, int]`: trả `(hourly_used, daily_used)` tổng `tokens` của `owner` trong 3.600s và 86.400s gần nhất (1 truy vấn SQL dưới `self._db_lock`).
  - Trong `turn()`: đặt khối `finally:` ghi `store.record_tokens(chat.owner, h.tokens_used)` khi `store is not None and h.tokens_used > 0` — chạy cả khi lượt thành công, gặp `StopRun`/`INFRA_ERRORS`, crash `Exception`, hay `chat.deleted == True`.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_chat.py`

Thêm vào cuối `agent/tests/test_chat.py`:

```python
def test_token_usage_tracks_hourly_daily_windows_isolates_owners_and_survives_restart(tmp_path):
    db = tmp_path / "tokens.sqlite3"
    store = Chats(db)
    t0 = 1_700_000_000.0

    # 25 giờ trước: quá cả cửa sổ ngày; 3 giờ trước: còn trong ngày, ngoài giờ; hiện tại: trong cả 2.
    store.record_tokens("user:A", 1_000, now=t0 - 25 * 3600)
    store.record_tokens("user:A", 400, now=t0 - 3 * 3600)
    store.record_tokens("user:A", 250, now=t0 - 60)
    store.record_tokens("user:A", 0, now=t0)  # bỏ qua số <= 0
    store.record_tokens("user:B", 999, now=t0 - 30)

    assert store.token_usage("user:A", now=t0) == (250, 650)
    assert store.token_usage("user:B", now=t0) == (999, 999)

    # Bền vững sau khi khởi động lại service và mở lại SQLite.
    reloaded = Chats(db)
    assert reloaded.token_usage("user:A", now=t0) == (250, 650)
    assert reloaded.token_usage("user:B", now=t0) == (999, 999)


def test_turn_records_tokens_even_when_turn_crashes_or_chat_deleted(tmp_path):
    db = tmp_path / "turn-tokens.sqlite3"
    store = Chats(db)
    fake = FakeBackend()
    chat = store.create("user:3")
    step1 = AIMessage(
        content="",
        tool_calls=[{"name": "set_constraints", "args": ROUTE, "id": "call-tok-1"}],
        usage_metadata={"input_tokens": 200, "output_tokens": 120, "total_tokens": 320},
    )
    # Sau khi gọi model 1 lần tốn 320 token, model crash bất ngờ.
    with pytest.raises(RuntimeError):
        turn(chat, scripted(step1, RuntimeError("boom")), "Tìm vé", fake.backend(), TODAY, store=store)
    assert store.token_usage("user:3") == (320, 320)

    # Xoá chat vẫn không trốn được kế toán token cho lượt tiếp theo.
    chat2 = store.create("user:3")
    chat2.deleted = True
    reply = AIMessage(content="Chào", usage_metadata={"input_tokens": 100, "output_tokens": 80, "total_tokens": 180})
    turn(chat2, scripted(reply), "Xin chào", fake.backend(), TODAY, store=store)
    assert store.token_usage("user:3") == (500, 500)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_chat.py -k "token_usage_tracks or turn_records_tokens" -v`
Expected: FAIL với `AttributeError: 'Chats' object has no attribute 'record_tokens'`.

- [ ] **Step 3: Implement bảng `token_usage`, `record_tokens()`, `token_usage()` và kế toán trong `turn()` ở `agent/flight_agent/chat.py`**

1. Thêm các hằng số `HOURLY_TOKEN_LIMIT = 150_000`, `DAILY_TOKEN_LIMIT = 500_000`, `TOKEN_USAGE_RETENTION_SECONDS = 2 * 86_400.0` ở đầu `agent/flight_agent/chat.py`.
2. Trong `Chats.__init__`: tạo bảng `token_usage` và index `idx_token_usage_owner_time` bên trong cùng khối `with self._db_lock, self._conn:`.
3. Thêm `Chats.record_tokens(self, owner: str, tokens: int, now: float | None = None) -> None` và `Chats.token_usage(self, owner: str, now: float | None = None) -> tuple[int, int]` đúng chữ ký và hành vi ở mục **Interfaces** (dùng 1 câu `SELECT COALESCE(SUM(CASE WHEN recorded_at >= ? THEN tokens ELSE 0 END), 0), COALESCE(SUM(tokens), 0) FROM token_usage WHERE owner = ? AND recorded_at >= ?`).
4. Trong `turn()`: bọc phần thân sau `h.begin_turn(...)` bằng `try ... finally:` sao cho `if store is not None and h.tokens_used > 0: store.record_tokens(chat.owner, h.tokens_used)` luôn chạy kể cả khi nhánh `except Exception:` re-raise; vẫn giữ nguyên `store.save(chat)` và `log_turn(...)` trên đường chạy bình thường/handoff.

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd agent; uv run pytest tests/test_chat.py -v`
Expected: PASS toàn bộ test trong `test_chat.py`.

- [ ] **Step 5: Commit**

```powershell
git add agent/flight_agent/chat.py agent/tests/test_chat.py
git commit -m "feat(agent): luu tru va ke toan token theo owner trong SQLite (H-05)"
```

---

### Task 3: Chặn vượt hạn mức token theo giờ/ngày (`429`) ở HTTP API `app.py` (H-05 phần HTTP API)

**Files:**
- Modify: `agent/flight_agent/app.py:20-75, 130-166`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:32`
- Test: `agent/tests/test_app.py`

**Interfaces:**
- Consumes: `DAILY_TOKEN_LIMIT`, `HOURLY_TOKEN_LIMIT`, `Chats.token_usage(owner)` từ `flight_agent.chat` (Task 2).
- Produces (trong `agent/flight_agent/app.py`):
  - Helper `_env_int(name: str, default: int) -> int`: đọc `os.environ.get(name)`, trả về `int(val)` nếu hợp lệ và `> 0`, ngược lại trả `default`.
  - `create_app(..., hourly_token_limit: int | None = None, daily_token_limit: int | None = None) -> FastAPI`:
    - `hourly_limit = _env_int("AGENT_HOURLY_TOKEN_LIMIT", HOURLY_TOKEN_LIMIT) if hourly_token_limit is None else hourly_token_limit`
    - `daily_limit = _env_int("AGENT_DAILY_TOKEN_LIMIT", DAILY_TOKEN_LIMIT) if daily_token_limit is None else daily_token_limit`
  - `check_token_quota(owner: str) -> None`: đọc `hourly_used, daily_used = chats.token_usage(owner)`:
    - Nếu `hourly_limit > 0 and hourly_used >= hourly_limit`: ném `HTTPException(429, "Bạn đã dùng hết hạn mức trợ lý trong giờ này. Vui lòng thử lại sau hoặc tự đặt trên /flights.")`.
    - Nếu `daily_limit > 0 and daily_used >= daily_limit`: ném `HTTPException(429, "Bạn đã dùng hết hạn mức trợ lý trong hôm nay. Vui lòng thử lại ngày mai hoặc tự đặt trên /flights.")`.
  - Trong `send()`: gọi `check_token_quota(owner)` bên trong khối `try:` ngay **trước** `check_rate_limit(owner)` (nên bị `429` do hết token sẽ nhả `active_owners` và không tiêu hao `rate_buckets`, đồng thời không gọi model).

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_app.py`

Thêm vào cuối `agent/tests/test_app.py`:

```python
def test_daily_token_limit_blocks_next_turn_with_429_persists_across_restart_and_isolates_owners(tmp_path):
    db = str(tmp_path / "quota.sqlite3")
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    heavy = AIMessage(content="Xong lượt 1", usage_metadata={"input_tokens": 300, "output_tokens": 250, "total_tokens": 550})
    light = AIMessage(content="Chào B", usage_metadata={"input_tokens": 50, "output_tokens": 50, "total_tokens": 100})
    # Chỉ có 1 câu trả lời cho A và 1 cho B: nếu lượt 2 của A lọt qua tới model sẽ ném StopIteration.
    app1 = create_app(model=scripted(heavy, light), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26",
                      db_path=db, daily_token_limit=500, rate_limit=2)
    c1 = TestClient(app1)
    h_a, h_b = {"Cookie": "JSESSIONID=s1"}, {"Cookie": "JSESSIONID=s2"}
    chat_a = c1.post("/agent/chats", headers=h_a).json()["chatId"]
    chat_b = c1.post("/agent/chats", headers=h_b).json()["chatId"]

    assert sent(c1, chat_a, "Lượt 1", h_a)["reply"] == "Xong lượt 1"
    blocked = c1.post(f"/agent/chats/{chat_a}/messages", json={"text": "Lượt 2"}, headers=h_a)
    assert blocked.status_code == 429 and "hạn mức" in blocked.json()["detail"]

    # Gửi lại thêm lần nữa vẫn nhận 429 (không bị kẹt 409 do rò rỉ active_owners).
    blocked_again = c1.post(f"/agent/chats/{chat_a}/messages", json={"text": "Lượt 3"}, headers=h_a)
    assert blocked_again.status_code == 429

    # Owner B không bị ảnh hưởng.
    assert sent(c1, chat_b, "Chào", h_b)["reply"] == "Chào B"

    # Sau khi restart service với cùng db_path, user A vẫn bị chặn 429 và không gọi model.
    app2 = create_app(model=scripted(), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26",
                      db_path=db, daily_token_limit=500)
    c2 = TestClient(app2)
    after_restart = c2.post(f"/agent/chats/{chat_a}/messages", json={"text": "Sau restart"}, headers=h_a)
    assert after_restart.status_code == 429 and "hôm nay" in after_restart.json()["detail"]


def test_hourly_token_limit_from_env_blocks_before_model(monkeypatch):
    monkeypatch.setenv("AGENT_HOURLY_TOKEN_LIMIT", "400")
    monkeypatch.setenv("AGENT_DAILY_TOKEN_LIMIT", "5000")
    heavy = AIMessage(content="OK", usage_metadata={"input_tokens": 250, "output_tokens": 200, "total_tokens": 450})
    app = create_app(model=scripted(heavy), backend_url="http://be",
                     transport=FakeBackend().transport, today=lambda: "2026-10-26")
    c = TestClient(app)
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]

    assert sent(c, chat, "1", h)["reply"] == "OK"
    r = c.post(f"/agent/chats/{chat}/messages", json={"text": "2"}, headers=h)
    assert r.status_code == 429 and "giờ này" in r.json()["detail"]
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_app.py -k "token_limit" -v`
Expected: FAIL với `TypeError: create_app() got an unexpected keyword argument 'daily_token_limit'`.

- [ ] **Step 3: Implement `hourly_token_limit`, `daily_token_limit` và `check_token_quota()` trong `agent/flight_agent/app.py`**

1. Import `DAILY_TOKEN_LIMIT`, `HOURLY_TOKEN_LIMIT` từ `flight_agent.chat`.
2. Thêm helper `_env_int(name: str, default: int) -> int` ở cấp module.
3. Thêm 2 tham số cuối tuỳ chọn vào `create_app`: `hourly_token_limit: int | None = None, daily_token_limit: int | None = None`, đọc từ `AGENT_HOURLY_TOKEN_LIMIT` / `AGENT_DAILY_TOKEN_LIMIT` khi tham số là `None`.
4. Thêm `check_token_quota(owner: str) -> None` kiểm tra `hourly_used` trước, `daily_used` sau với đúng câu thông báo tiếng Việt ở mục **Interfaces**.
5. Gọi `check_token_quota(owner)` trong `send()` ngay sau `acquire_owner(owner)` bên trong khối `try:` (trước `check_rate_limit(owner)`).

- [ ] **Step 4: Run test suite to verify it passes**

Run: `cd agent; uv run pytest tests/test_app.py tests/test_chat.py -v`
Expected: PASS toàn bộ test trong `test_app.py` và `test_chat.py`.

- [ ] **Step 5: Tick H-05 trong spec và Commit**

Cập nhật dòng `**H-05**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/app.py agent/tests/test_app.py docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): ap han muc token gio/ngay theo owner trong app (H-05)"
```

---

### Task 4: Huỷ sớm vòng ReAct qua `cancel_event` trong `Harness`, `react.py` và `chat.py` (H-06 phần core)

**Files:**
- Modify: `agent/flight_agent/core.py:265-282, 734-807, 888-908`
- Modify: `agent/flight_agent/react.py:112-122`
- Modify: `agent/flight_agent/chat.py:280-305`
- Test: `agent/tests/test_harness.py`, `agent/tests/test_chat.py`

**Interfaces:**
- Consumes: `StopRun`, `Harness.stop()`, `Chats.record_tokens()` (Task 2).
- Produces:
  - Trong `Harness` (`agent/flight_agent/core.py`):
    - Field mới (đặt lại mỗi lượt trong `begin_turn()`): `cancel_event: threading.Event | None = None`.
    - `begin_turn(self, backend: Backend, today: str, on_step: Callable[[dict], None] | None = None, cancel_event: threading.Event | None = None) -> None`.
    - `cancelled(self) -> bool`: `self.cancel_event is not None and self.cancel_event.is_set()`.
    - `check_cancelled(self) -> None`: nếu `self.cancelled()` thì gọi `self.stop("cancelled")` (không ghi đè `stop_reason` đã có) rồi `raise StopRun`. Chỉ gọi trong đường gọi model (nơi harness vốn ném `StopRun`), không gọi trong bước tool.
    - `before_model(self)`: sau `if self.stop_reason: raise StopRun`, gọi `self.check_cancelled()` trước khi kiểm tra `timeout`/`budget` hay tăng `model_calls`.
    - `_execute(self, tool: str, args: dict) -> dict`: nhánh đầu tiên của chuỗi `if/elif` (trước `is_looping`): `if self.cancelled(): self.stop("cancelled"); result = {"status": "denied", "hint": "Khách đã dừng lượt xử lý."}` — không gọi tool/backend, đi tiếp đường ghi trace như nhánh `loop`. "Sau mỗi bước tool" (spec H-06 AC 2) do `before_model()` của lần gọi model kế tiếp và nhánh này của tool kế tiếp đảm nhiệm, nên không thêm kiểm tra thứ hai.
    - `handoff()`: thêm mục `"cancelled": f"Bạn đã dừng lượt xử lý này. Bạn nhắn lại yêu cầu mới hay tự đặt trên {url}?"`.
  - Trong `run_turn()` (`agent/flight_agent/react.py`): sau khi cộng `usage["total_tokens"]` vào `harness.tokens_used` trong middleware `budget`, gọi `harness.check_cancelled()`.
  - Trong `turn()` (`agent/flight_agent/chat.py`): chữ ký `turn(chat: Chat, model, text: str, backend: Backend, today: str, on_step=None, store: Chats | None = None, cancel_event: threading.Event | None = None) -> dict`; truyền `cancel_event` vào `h.begin_turn(...)`; nếu `h.stop_reason == "cancelled"` thì khôi phục `h.proposal = before` trước khi gọi `_handoff(chat, HumanMessage(text))` và `store.save(chat)`.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_harness.py` và `agent/tests/test_chat.py`

Thêm vào cuối `agent/tests/test_harness.py`:

```python
def test_cancel_event_stops_model_calls_skips_tools_and_keeps_earlier_stop_reason():
    import threading
    import pytest
    from flight_agent.core import StopRun

    ev = threading.Event()
    ev.set()
    h, fake = ready()
    h.begin_turn(fake.backend(), "2026-10-26", cancel_event=ev)
    with pytest.raises(StopRun):
        h.before_model()
    assert h.stop_reason == "cancelled" and h.model_calls == 0
    assert "dừng lượt xử lý" in h.handoff()["question"]

    # Tool sau khi huỷ: trả denied, không gọi backend.
    h2, fake2 = ready()
    h2.begin_turn(fake2.backend(), "2026-10-26", cancel_event=ev)
    assert h2.execute("set_constraints", ROUTE)["status"] == "denied"
    assert h2.stop_reason == "cancelled" and fake2.requests == [] and h2.constraints is None

    # Đã có stop_reason trước đó (international) thì huỷ không ghi đè.
    ev3 = threading.Event()
    h3, fake3 = ready()
    h3.begin_turn(fake3.backend(), "2026-10-26", cancel_event=ev3)
    h3.execute("set_constraints", {**ROUTE, "destination": "BKK"})
    assert h3.stop_reason == "international"
    ev3.set()
    with pytest.raises(StopRun):
        h3.before_model()
    assert h3.stop_reason == "international"
```

Thêm vào cuối `agent/tests/test_chat.py`:

```python
def test_turn_stops_early_on_cancel_event_records_tokens_and_restores_previous_proposal(tmp_path):
    import threading
    db = tmp_path / "cancel.sqlite3"
    store = Chats(db)
    fake = FakeBackend()
    chat = store.create("user:3")
    ev = threading.Event()

    def on_step(step):
        if step["tool"] == "propose_hold":
            ev.set()  # giả lập khách bấm Dừng ngay sau khi propose_hold chạy xong

    m = scripted(
        AIMessage(content="", tool_calls=[{"name": "set_constraints", "args": ROUTE, "id": "c1"}],
                  usage_metadata={"input_tokens": 100, "output_tokens": 50, "total_tokens": 150}),
        AIMessage(content="", tool_calls=[{"name": "search_flights", "args": {}, "id": "c2"}],
                  usage_metadata={"input_tokens": 120, "output_tokens": 60, "total_tokens": 180}),
        AIMessage(content="", tool_calls=[{"name": "propose_hold", "args": {"flight_ids": [122], "fare_family_id": 1, "passengers": [PAX]}, "id": "c3"}],
                  usage_metadata={"input_tokens": 130, "output_tokens": 70, "total_tokens": 200}),
        AIMessage(content="Bấm Giữ chỗ nhé."),  # không được gọi tới
    )
    out = turn(chat, m, "Đặt vé", fake.backend(), TODAY, on_step=on_step, store=store, cancel_event=ev)

    assert chat.harness.stop_reason == "cancelled"
    assert out["cards"][-1]["type"] == "handoff"
    assert "dừng lượt xử lý" in out["cards"][-1]["question"]
    # Lần gọi model cuối cùng chưa hề bị tiêu thụ.
    assert len(list(m.messages)) == 1
    # Proposal tạo ra trong lượt bị huỷ không được giữ lại trên harness/SQLite.
    assert chat.harness.proposal is None
    assert Chats(db).get(chat.id, "user:3").harness.proposal is None
    # Token đã dùng trước khi huỷ vẫn phải được ghi vào token_usage.
    assert store.token_usage("user:3") == (530, 530)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd agent; uv run pytest tests/test_harness.py tests/test_chat.py -k "cancel_event" -v`
Expected: FAIL với `TypeError: Harness.begin_turn() got an unexpected keyword argument 'cancel_event'`.

- [ ] **Step 3: Implement `cancel_event` trong `core.py`, `react.py` và `chat.py`**

1. Trong `agent/flight_agent/core.py`:
   - Thêm field `cancel_event: threading.Event | None = None` trên `Harness` và tham số tuỳ chọn `cancel_event: threading.Event | None = None` vào `begin_turn()`.
   - Thêm `cancelled(self) -> bool` và `check_cancelled(self) -> None` đúng mục **Interfaces**.
   - Trong `before_model()`: gọi `self.check_cancelled()` ngay sau `if self.stop_reason: raise StopRun`.
   - Trong `_execute()`: thêm nhánh `if self.cancelled():` đứng trước `if self.is_looping(...)` (đổi nhánh loop thành `elif`), trả `denied` với hint `"Khách đã dừng lượt xử lý."`.
   - Trong `handoff()`: thêm `"cancelled": f"Bạn đã dừng lượt xử lý này. Bạn nhắn lại yêu cầu mới hay tự đặt trên {url}?"`.
2. Trong `agent/flight_agent/react.py`:
   - Trong middleware `budget` của `run_turn()`, ngay sau vòng `for` cộng `harness.tokens_used`, gọi `harness.check_cancelled()`.
3. Trong `agent/flight_agent/chat.py`:
   - Thêm `cancel_event: threading.Event | None = None` vào `turn()`, truyền vào `h.begin_turn(backend, today, on_step, cancel_event=cancel_event)`.
   - Trước `if h.stop_reason:` trong `turn()`, nếu `h.stop_reason == "cancelled"`, khôi phục `h.proposal = before`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd agent; uv run pytest tests/test_harness.py tests/test_chat.py -v`
Expected: PASS toàn bộ test trong `test_harness.py` và `test_chat.py`.

- [ ] **Step 5: Commit**

```powershell
git add agent/flight_agent/core.py agent/flight_agent/react.py agent/flight_agent/chat.py agent/tests/test_harness.py agent/tests/test_chat.py
git commit -m "feat(agent): ho tro huy som vong ReAct qua cancel_event (H-06)"
```

---

### Task 5: Giới hạn SSE toàn service, heartbeat `: ping`, huỷ luồng khi đóng stream và tương thích parser frontend (H-06 phần SSE & frontend)

**Files:**
- Modify: `agent/flight_agent/app.py:1-60, 129-185`
- Modify: `frontend/src/app/assistant/agent-api.ts:224-244`
- Modify: `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md:33`
- Test: `agent/tests/test_app.py`, `frontend/e2e/agent-stream.spec.ts`

**Interfaces:**
- Consumes: `turn(..., cancel_event=...)` (Task 4), `active_owners`, `active_lock`, `_env_int` (Task 1 & Task 3).
- Produces:
  - Trong `agent/flight_agent/app.py`:
    - `MAX_CONCURRENT_STREAMS = 20`, `SSE_HEARTBEAT_SECONDS = 15.0`, `SSE_POLL_SECONDS = 0.05`, `STREAMS_FULL_DETAIL = "Trợ lý đang phục vụ nhiều yêu cầu cùng lúc. Vui lòng thử lại sau ít giây."`.
    - Lớp `_CancelOnCloseStream(StreamingResponse)`: nhận thêm `on_close: Callable[[], None]`, ghi đè `async def __call__(self, scope, receive, send)` gọi `try: await super().__call__(scope, receive, send)` và `finally: self._on_close()` để đảm bảo `on_close()` luôn chạy dù client ngắt ở ASGI 2.3 (`CancelledError`) hay ASGI 2.4 (`OSError` trong `send`).
    - `create_app(..., max_concurrent_streams: int | None = None, sse_heartbeat: float = SSE_HEARTBEAT_SECONDS) -> FastAPI`:
      - `max_streams = _env_int("AGENT_MAX_CONCURRENT_STREAMS", MAX_CONCURRENT_STREAMS) if max_concurrent_streams is None else max_concurrent_streams`.
    - Trong `send()`:
      - `acquire_stream(owner: str) -> None`: dưới `active_lock`, kiểm tra nguyên tử: nếu `owner in active_owners` → `HTTPException(409, BUSY_DETAIL)`; nếu `active_streams >= max_streams` → `HTTPException(429, STREAMS_FULL_DETAIL)` (dùng `429` chứ không dùng `503`: `agentResponse()` ở frontend thay mọi `503` bằng câu chung "Trợ lý đang không hoạt động" và đánh mất `detail`); ngược lại thêm `owner` vào `active_owners` và tăng `active_streams += 1`. `send()` gọi `acquire_stream(owner)` thay cho `acquire_owner(owner)`; `approve_proposal()` giữ `acquire_owner(owner)`.
      - Tạo `cancel_event = threading.Event()` và `on_close()` idempotent (gọi `cancel_event.set()`, rồi dưới `active_lock` giảm `active_streams -= 1` đúng 1 lần duy nhất).
      - Giữ `events = queue.Queue()` do luồng nền `run()` ghi như hiện tại.
      - `async def stream()`: vòng lặp `events.get_nowait()`; hàng đợi rỗng thì `await asyncio.sleep(SSE_POLL_SECONDS)` và cộng dồn thời gian chờ, đủ `sse_heartbeat` giây không có sự kiện thì `yield ": ping\n\n"` và đặt lại bộ đếm; nhận sự kiện thì `yield f"data: {json}\n\n"` và đặt lại bộ đếm; nhận `None` thì thoát; luôn gọi `on_close()` trong `finally:`. (Poll 50 ms thay vì cầu nối `call_soon_threadsafe`: với tối đa 20 stream thì chi phí không đáng kể, và việc huỷ `await asyncio.sleep` khi client đóng là tức thì.)
      - `run()` truyền `cancel_event=cancel_event` vào `turn(...)`, và trong `finally:` luôn gọi `release_owner(owner)` **trước** `events.put(None)`.
      - Trả `_CancelOnCloseStream(stream(), on_close=on_close, media_type="text/event-stream", headers={"Cache-Control": "no-cache, no-transform"})`.
  - Trong `frontend/src/app/assistant/agent-api.ts`:
    - `sseEvents()` bỏ qua mọi block rỗng và mọi block comment SSE bắt đầu bằng `:` (`const line = block.trim(); if (!line || line.startsWith(":")) continue;`), sau đó parse `line.replace(/^data:\s*/, "")`.

- [ ] **Step 1: Write the failing tests** trong `agent/tests/test_app.py` và `frontend/e2e/agent-stream.spec.ts`

Cập nhật helper `events(r)` ở `agent/tests/test_app.py:28` để bỏ qua dòng comment SSE bắt đầu bằng `:` (`if block and not block.startswith(":")`), rồi thêm 3 test mới vào cuối `agent/tests/test_app.py`:

```python
def test_client_disconnect_mid_stream_cancels_react_loop_before_next_model_call():
    import asyncio
    fake = FakeBackend(search_delay=0.25)
    m = scripted(*hold_flow())
    app = create_app(model=m, backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26",
                     sse_heartbeat=0.05)
    h = {"Cookie": COOKIE}

    async def scenario():
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app=app), base_url="http://test") as ac:
            chat = (await ac.post("/agent/chats", headers=h)).json()["chatId"]
            async with ac.stream("POST", f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h) as r:
                assert r.status_code == 200
                async for line in r.aiter_lines():
                    if line.startswith("data: "):
                        break  # đọc đúng step 1 rồi đóng kết nối ngay như bấm nút "Dừng"
            # GET /agent/chats/{chat} chờ luồng nền nhả chat.lock xong hẳn.
            view = (await ac.get(f"/agent/chats/{chat}", headers=h)).json()
            return view

    view = asyncio.run(scenario())
    # Vòng ReAct dừng sớm: không gọi propose_hold (/api/bookings/quote); model mới dùng 2/4 câu trả lời.
    assert not any(q.url.path == "/api/bookings/quote" for q in fake.requests)
    assert len(list(m.messages)) == 2
    assert view["proposalId"] is None
    assert view["entries"][-1]["turn"]["cards"][-1]["type"] == "handoff"
    assert "dừng lượt xử lý" in view["entries"][-1]["turn"]["cards"][-1]["question"]


def test_sse_stream_emits_ping_heartbeat_while_waiting_for_slow_step():
    fake = FakeBackend(search_delay=0.18)
    app = create_app(model=scripted(*hold_flow()), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26",
                     sse_heartbeat=0.04)
    c = TestClient(app)
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    r = c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h)
    assert r.status_code == 200
    assert ": ping\n\n" in r.text
    ev = events(r)
    assert ev[-1]["type"] == "turn"


def test_global_max_concurrent_streams_returns_429_and_recovers_after_close():
    fake = FakeBackend(
        search_delay=0.3,
        me_by_session={
            "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
            "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
        },
    )
    app = create_app(model=scripted(*(hold_flow() * 2)), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26",
                     max_concurrent_streams=1)
    c = TestClient(app)
    h_a, h_b = {"Cookie": "JSESSIONID=s1"}, {"Cookie": "JSESSIONID=s2"}
    chat_a = c.post("/agent/chats", headers=h_a).json()["chatId"]
    chat_b = c.post("/agent/chats", headers=h_b).json()["chatId"]

    res_a = []
    t = threading.Thread(
        target=lambda: res_a.append(c.post(f"/agent/chats/{chat_a}/messages", json={"text": "A"}, headers=h_a))
    )
    t.start()
    time.sleep(0.08)

    # User B (owner khác) chạm trần SSE toàn service -> 429 ngay lập tức.
    t0 = time.monotonic()
    busy_b = c.post(f"/agent/chats/{chat_b}/messages", json={"text": "B"}, headers=h_b)
    assert busy_b.status_code == 429 and "nhiều yêu cầu" in busy_b.json()["detail"]
    assert (time.monotonic() - t0) < 0.2

    t.join()
    assert res_a[0].status_code == 200
    # Khi stream của A đã đóng, slot SSE được giải phóng và B gửi thành công.
    ok_b = c.post(f"/agent/chats/{chat_b}/messages", json={"text": "B sau"}, headers=h_b)
    assert ok_b.status_code == 200
```

Thêm vào cuối `frontend/e2e/agent-stream.spec.ts`:

```ts
test("bỏ qua comment heartbeat : ping kể cả khi bị cắt giữa chunk", async () => {
  const bytes = new TextEncoder().encode(
    `: ping\n\ndata: ${JSON.stringify(STEP)}\n\n: ping\n\ndata: ${JSON.stringify(TURN)}\n\n`,
  );
  const events = [];
  for await (const event of sseEvents(
    stream(bytes.slice(0, 4), bytes.slice(4, 25), bytes.slice(25)),
  ))
    events.push(event);
  expect(events).toEqual([STEP, TURN]);
});
```

- [ ] **Step 2: Run tests to verify they fail**

Run:
- `cd agent; uv run pytest tests/test_app.py -k "client_disconnect or ping_heartbeat or max_concurrent_streams" -v`
- `cd frontend; npx playwright test agent-stream`

Expected: FAIL ở cả 2 bên (`create_app()` chưa có `sse_heartbeat` / `max_concurrent_streams`; frontend `sseEvents()` ném `SyntaxError` khi `JSON.parse(": ping")`).

- [ ] **Step 3: Implement SSE cancel/heartbeat/limit trong `agent/flight_agent/app.py` và bỏ qua comment trong `frontend/src/app/assistant/agent-api.ts`**

1. Trong `agent/flight_agent/app.py`:
   - Import `asyncio`, khai báo các hằng số ở mục **Interfaces** và lớp `_CancelOnCloseStream(StreamingResponse)` (gọi `self._on_close()` trong `finally:` của `__call__`).
   - Thêm tham số `max_concurrent_streams: int | None = None, sse_heartbeat: float = SSE_HEARTBEAT_SECONDS` vào `create_app`, đọc `AGENT_MAX_CONCURRENT_STREAMS` khi `max_concurrent_streams is None`.
   - Khai báo `active_streams = 0` cùng `active_lock`, thêm `acquire_stream(owner)`; trong `send()` thay `acquire_owner` bằng `acquire_stream`, tạo `cancel_event`, `on_close()` idempotent, `async def stream()` poll hàng đợi và gửi `": ping\n\n"`, truyền `cancel_event` vào `turn(...)`, gọi `release_owner(owner)` trước `events.put(None)` trong `run()`, và trả `_CancelOnCloseStream(stream(), on_close=on_close, media_type="text/event-stream", headers={"Cache-Control": "no-cache, no-transform"})`.
   - Lưu ý: nếu `check_token_quota`, `check_rate_limit` hoặc khởi tạo thread lỗi trước khi trả response, gọi cả `release_owner(owner)` và `on_close()` trong `except BaseException:` để không rò rỉ cả 2 bộ đếm.
2. Trong `frontend/src/app/assistant/agent-api.ts`:
   - Cập nhật vòng `for (const block of blocks)` trong `sseEvents()`: `const line = block.trim(); if (!line || line.startsWith(":")) continue; yield JSON.parse(line.replace(/^data:\s*/, "")) as StreamEvent;`.

- [ ] **Step 4: Run full verification suites (agent + frontend)**

Run:
```powershell
cd agent; uv run pytest -v
cd ..\frontend; npx playwright test agent-stream; npm run lint; npm run build
```
Expected:
- Agent: PASS toàn bộ test suite (192 test cũ + 13 test mới = 205 passed, 0 failed).
- Frontend: `agent-stream.spec.ts` (2/2 passed), `npm run lint` 0 errors, `npm run build` thành công.

- [ ] **Step 5: Tick H-06 trong spec và Commit**

Cập nhật dòng `**H-06**` trong `docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md` từ `[ ]` thành `[x]`, sau đó commit:

```powershell
git add agent/flight_agent/app.py agent/tests/test_app.py frontend/src/app/assistant/agent-api.ts frontend/e2e/agent-stream.spec.ts docs/superpowers/specs/2026-12-17-tro-ly-dat-ve-agent-hardening-audit.md
git commit -m "fix(agent): gioi han SSE, heartbeat ping va huy som ReAct khi ngat ket noi (H-06)"
```
