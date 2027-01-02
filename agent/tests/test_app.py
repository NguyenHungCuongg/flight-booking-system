import json
import threading
import time
from datetime import datetime, timezone

import httpx
import openai
from fastapi.testclient import TestClient
from langchain_core.messages import AIMessage

from flight_agent.app import create_app, vn_today
from tests.fakes import FakeBackend, call, scripted

ROUTE = dict(origin="SGN", destination="DAD", date="2026-10-30", depart_before="12:00", max_price=2_000_000)
PAX = dict(full_name="Nguyễn Hùng Cường", gender="MALE", date_of_birth="2004-03-12")
COOKIE = "JSESSIONID=s1; XSRF-TOKEN=from-cookie"


def client(fake, *replies):
    app = create_app(model=scripted(*replies), backend_url="http://be",
                     transport=fake.transport, today=lambda: "2026-10-26")
    return TestClient(app)


def events(r) -> list[dict]:
    assert r.status_code == 200 and r.headers["content-type"].startswith("text/event-stream")
    assert "no-transform" in r.headers["cache-control"]     # thiếu thì lớp gzip của Next.js gom cả stream
    return [json.loads(block.removeprefix("data: ")) for block in r.text.split("\n\n")
            if block and not block.startswith(":")]


def sent(c, chat, text, headers) -> dict:
    """Gửi tin, trả kết quả của lượt: sự kiện cuối của stream."""
    last = events(c.post(f"/agent/chats/{chat}/messages", json={"text": text}, headers=headers))[-1]
    assert last["type"] == "turn"
    return last["turn"]


def hold_flow():
    return (call("set_constraints", **ROUTE), call("search_flights"),
            call("propose_hold", flight_ids=[122], fare_family_id=1, passengers=[PAX]), AIMessage(content="Bấm Giữ chỗ nhé."))


def test_vn_today_uses_utc_plus_7():
    assert vn_today(datetime(2026, 10, 26, 18, 30, tzinfo=timezone.utc)) == "2026-10-27"


def test_creating_a_chat_needs_a_session():
    c = client(FakeBackend())
    assert c.post("/agent/chats").status_code == 401
    assert c.post("/agent/chats", headers={"Cookie": COOKIE}).status_code == 201


def test_another_user_cannot_use_the_chat():
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    c = client(fake, *hold_flow())
    chat = c.post("/agent/chats", headers={"Cookie": COOKIE}).json()["chatId"]
    r = c.post(f"/agent/chats/{chat}/messages", json={"text": "hi"}, headers={"Cookie": "JSESSIONID=s2"})
    assert r.status_code == 404
    assert c.get(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s2"}).status_code == 404


def test_full_flow_forwards_the_incoming_csrf_header_only():
    fake = FakeBackend()
    c = client(fake, *hold_flow())
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    out = sent(c, chat, "Đặt vé", h)
    pid = out["cards"][-1]["proposalId"]
    held = c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h)
    assert held.status_code == 200 and held.json()["cards"][0]["type"] == "held"
    posts = [q for q in fake.requests if q.method == "POST"]
    assert posts and all(q.headers["x-xsrf-token"] == "from-header" for q in posts)
    again = c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h)
    assert again.status_code == 404 and again.json()["detail"] == "Thẻ này đã hết hiệu lực."


def test_missing_csrf_header_is_not_invented():
    fake = FakeBackend()
    c = client(fake, *hold_flow())
    chat = c.post("/agent/chats", headers={"Cookie": COOKIE}).json()["chatId"]
    c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers={"Cookie": COOKIE})
    quote = [q for q in fake.requests if q.url.path == "/api/bookings/quote"][0]
    assert "x-xsrf-token" not in quote.headers


def test_empty_message_is_rejected():
    c = client(FakeBackend())
    chat = c.post("/agent/chats", headers={"Cookie": COOKIE}).json()["chatId"]
    assert c.post(f"/agent/chats/{chat}/messages", json={"text": ""}, headers={"Cookie": COOKIE}).status_code == 422


def test_owner_reads_back_every_turn_and_only_the_live_proposal_is_open():
    c = client(FakeBackend(), *hold_flow())
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    out = sent(c, chat, "Đặt vé", h)
    pid = out["cards"][-1]["proposalId"]
    view = c.get(f"/agent/chats/{chat}", headers=h).json()
    assert view == {"entries": [{"from": "user", "text": "Đặt vé"}, {"from": "agent", "turn": out}],
                    "proposalId": pid}
    held = c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h).json()
    view = c.get(f"/agent/chats/{chat}", headers=h).json()
    assert view["entries"][-1] == {"from": "agent", "turn": held} and len(view["entries"]) == 3
    assert view["proposalId"] is None


def test_a_new_proposal_closes_the_old_card_in_the_read_back():
    c = client(FakeBackend(), *hold_flow(), call("propose_hold", flight_ids=[104], fare_family_id=1, passengers=[PAX]),
               AIMessage(content="Mình đổi sang QH104."))
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    first = sent(c, chat, "Đặt vé", h)
    second = sent(c, chat, "Đổi chuyến sớm hơn", h)
    view = c.get(f"/agent/chats/{chat}", headers=h).json()
    assert view["proposalId"] == second["cards"][-1]["proposalId"] != first["cards"][-1]["proposalId"]


def test_failed_approval_does_not_show_the_system_message_as_the_customer():
    c = client(FakeBackend(hold_error=(409, "SEATS_UNAVAILABLE")), *hold_flow(),
               call("propose_hold", flight_ids=[104], fare_family_id=1, passengers=[PAX]), AIMessage(content="Duyệt QH104 nhé."))
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c, chat, "Đặt vé", h)["cards"][-1]["proposalId"]
    c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h)
    view = c.get(f"/agent/chats/{chat}", headers=h).json()
    assert [e["from"] for e in view["entries"]] == ["user", "agent", "agent"]


def test_reading_back_waits_for_the_running_turn():
    c = client(FakeBackend(search_delay=0.3), *hold_flow())
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    sending = threading.Thread(target=lambda: c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"},
                                                     headers=h))
    sending.start()
    time.sleep(0.1)                                     # lượt đang chờ search_flights
    view = c.get(f"/agent/chats/{chat}", headers=h).json()
    sending.join()
    assert [e["from"] for e in view["entries"]] == ["user", "agent"]


def test_crashed_turn_keeps_the_message_and_no_unseen_card_is_open():
    c = client(FakeBackend(), call("set_constraints", **ROUTE), call("search_flights"),
               call("propose_hold", flight_ids=[122], fare_family_id=1, passengers=[PAX]), RuntimeError("lỗi bất ngờ"))
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    r = c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h)
    assert "turn" not in [e["type"] for e in events(r)]
    assert c.get(f"/agent/chats/{chat}", headers=h).json() == {"entries": [{"from": "user", "text": "Đặt vé"}],
                                                               "proposalId": None}


def test_edit_closes_the_proposal_on_the_service_too():
    c = client(FakeBackend(), *hold_flow())
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c, chat, "Đặt vé", h)["cards"][-1]["proposalId"]
    assert c.post(f"/agent/chats/{chat}/proposals/{pid}/dismiss", headers=h).status_code == 200
    assert c.get(f"/agent/chats/{chat}", headers=h).json()["proposalId"] is None
    assert c.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h).status_code == 404


def test_each_tool_step_streams_before_the_turn():
    c = client(FakeBackend(), *hold_flow())
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    ev = events(c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h))
    assert [e["type"] for e in ev] == ["step", "step", "step", "turn"]
    assert [{k: v for k, v in e.items() if k != "type"} for e in ev[:-1]] == ev[-1]["turn"]["trace"]


def test_llm_outage_mid_stream_ends_with_a_handoff():
    err = openai.APITimeoutError(request=httpx.Request("POST", "http://llm"))
    c = client(FakeBackend(), call("set_constraints", **ROUTE), err)
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    ev = events(c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h))
    assert [e["type"] for e in ev] == ["step", "turn"]
    assert ev[-1]["turn"]["cards"][-1]["type"] == "handoff"


def test_rate_limit_blocks_excessive_messages_per_session():
    app = create_app(model=scripted(*hold_flow() * 3), backend_url="http://be",
                     transport=FakeBackend().transport, today=lambda: "2026-10-26", rate_limit=2)
    c = TestClient(app)
    chat = c.post("/agent/chats", headers={"Cookie": COOKIE}).json()["chatId"]
    assert c.post(f"/agent/chats/{chat}/messages", json={"text": "1"}, headers={"Cookie": COOKIE}).status_code == 200
    assert c.post(f"/agent/chats/{chat}/messages", json={"text": "2"}, headers={"Cookie": COOKIE}).status_code == 200
    r = c.post(f"/agent/chats/{chat}/messages", json={"text": "3"}, headers={"Cookie": COOKIE})
    assert r.status_code == 429 and "quá nhanh" in r.json()["detail"]


def test_app_persists_chat_across_restarts_with_db_path(tmp_path):
    db = str(tmp_path / "app.sqlite3")
    fake = FakeBackend()
    c1 = TestClient(create_app(model=scripted(*hold_flow()), backend_url="http://be",
                               transport=fake.transport, today=lambda: "2026-10-26", db_path=db))
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}
    chat = c1.post("/agent/chats", headers=h).json()["chatId"]
    pid = sent(c1, chat, "Đặt vé", h)["cards"][-1]["proposalId"]

    c2 = TestClient(create_app(model=scripted(), backend_url="http://be",
                               transport=fake.transport, today=lambda: "2026-10-26", db_path=db))
    view = c2.get(f"/agent/chats/{chat}", headers=h).json()
    assert view["proposalId"] == pid and len(view["entries"]) == 2
    held = c2.post(f"/agent/chats/{chat}/proposals/{pid}/approve", headers=h)
    assert held.status_code == 200 and held.json()["cards"][0]["type"] == "held"


def test_same_user_with_new_session_cookie_still_reads_and_lists_chats():
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s3": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    c = client(fake, *hold_flow())
    chat = c.post("/agent/chats", headers={"Cookie": "JSESSIONID=s1"}).json()["chatId"]
    sent(c, chat, "Tìm vé SGN đi Đà Nẵng", {"Cookie": "JSESSIONID=s1"})

    listed = c.get("/agent/chats", headers={"Cookie": "JSESSIONID=s2"})
    assert listed.status_code == 200 and [x["chatId"] for x in listed.json()["chats"]] == [chat]
    assert c.get(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s2"}).status_code == 200
    assert c.get("/agent/chats", headers={"Cookie": "JSESSIONID=s3"}).json()["chats"] == []
    assert c.get(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s3"}).status_code == 404


def test_expired_backend_session_returns_401_on_chat_endpoints():
    c = client(FakeBackend(me_status=401))
    assert c.get("/agent/chats", headers={"Cookie": COOKIE}).status_code == 401
    assert c.post("/agent/chats", headers={"Cookie": COOKIE}).status_code == 401


def test_delete_chat_endpoint_isolates_owners_and_returns_204():
    fake = FakeBackend(me_by_session={
        "s1": {"id": 3, "fullName": "A", "email": "a@demo.local", "phone": "090", "role": "CUSTOMER", "status": "ACTIVE"},
        "s2": {"id": 4, "fullName": "B", "email": "b@demo.local", "phone": "091", "role": "CUSTOMER", "status": "ACTIVE"},
    })
    c = client(fake, *hold_flow())
    chat = c.post("/agent/chats", headers={"Cookie": "JSESSIONID=s1"}).json()["chatId"]
    sent(c, chat, "Đặt vé", {"Cookie": "JSESSIONID=s1"})
    assert c.delete(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s2"}).status_code == 404
    assert c.delete(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s1"}).status_code == 204
    assert c.get(f"/agent/chats/{chat}", headers={"Cookie": "JSESSIONID=s1"}).status_code == 404
    assert c.get("/agent/chats", headers={"Cookie": "JSESSIONID=s1"}).json()["chats"] == []


def test_delete_chat_during_running_turn_returns_immediately_and_does_not_resurrect():
    c = client(FakeBackend(search_delay=0.4), *hold_flow())
    h = {"Cookie": COOKIE}
    chat = c.post("/agent/chats", headers=h).json()["chatId"]
    sending = threading.Thread(
        target=lambda: c.post(f"/agent/chats/{chat}/messages", json={"text": "Đặt vé"}, headers=h)
    )
    sending.start()
    time.sleep(0.08)  # lượt nền đang giữ chat.lock chờ search_flights
    t0 = time.monotonic()
    res = c.delete(f"/agent/chats/{chat}", headers=h)
    elapsed = time.monotonic() - t0
    sending.join()
    assert res.status_code == 204
    assert elapsed < 0.25
    assert c.get(f"/agent/chats/{chat}", headers=h).status_code == 404
    assert c.get("/agent/chats", headers=h).json()["chats"] == []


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
            # httpx.ASGITransport gom toàn bộ body rồi mới trả Response, nên gọi trực tiếp ASGI app
            # để phát sự kiện http.disconnect ngay sau khi nhận sự kiện SSE "data: " đầu tiên.
            body = json.dumps({"text": "Đặt vé"}).encode()
            sent_body = False
            disconnected = asyncio.Event()
            status_code = None

            async def receive():
                nonlocal sent_body
                if not sent_body:
                    sent_body = True
                    return {"type": "http.request", "body": body, "more_body": False}
                await disconnected.wait()
                return {"type": "http.disconnect"}

            async def send(message):
                nonlocal status_code
                if message["type"] == "http.response.start":
                    status_code = message["status"]
                elif message["type"] == "http.response.body":
                    if b"data: " in message.get("body", b""):
                        disconnected.set()

            scope = {
                "type": "http",
                "asgi": {"version": "3.0", "spec_version": "2.3"},
                "http_version": "1.1",
                "method": "POST",
                "scheme": "http",
                "path": f"/agent/chats/{chat}/messages",
                "raw_path": f"/agent/chats/{chat}/messages".encode(),
                "query_string": b"",
                "root_path": "",
                "headers": [(b"cookie", COOKIE.encode()), (b"content-type", b"application/json")],
                "client": ("127.0.0.1", 12345),
                "server": ("test", 80),
            }
            await app(scope, receive, send)
            assert status_code == 200
            # GET /agent/chats/{chat} chờ luồng nền nhả chat.lock xong hẳn.
            view = (await ac.get(f"/agent/chats/{chat}", headers=h)).json()
            return view

    view = asyncio.run(scenario())
    # Vòng ReAct dừng sớm: không gọi propose_hold (/api/bookings/quote); model còn ít nhất 2/4 câu trả lời chưa dùng.
    assert not any(q.url.path == "/api/bookings/quote" for q in fake.requests)
    assert len(list(m.messages)) >= 2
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


def test_send_redacts_pii_in_shown_title_and_sqlite_even_when_turn_crashes(tmp_path):
    import sqlite3
    db = str(tmp_path / "pii-app.sqlite3")
    fake = FakeBackend()
    h = {"Cookie": COOKIE}

    # Lượt bình thường: shown, title và payload trong SQLite đều đã che; reply có cảnh báo bảo mật.
    app = create_app(
        model=scripted(AIMessage(content="Bạn cho mình biết thêm ngày bay nhé.")),
        backend_url="http://be", transport=fake.transport, today=lambda: "2026-10-26", db_path=db,
    )
    c = TestClient(app)
    chat_id = c.post("/agent/chats", headers=h).json()["chatId"]
    out = sent(c, chat_id, "CCCD 079204001234 thẻ 4532-0151-1283-0366 đặt vé", h)
    assert "không nhập số CCCD" in out["reply"]
    view = c.get(f"/agent/chats/{chat_id}", headers=h).json()
    assert view["entries"][0] == {"from": "user", "text": "CCCD [ĐÃ ẨN CCCD] thẻ [ĐÃ ẨN SỐ THẺ] đặt vé"}
    listed = c.get("/agent/chats", headers=h).json()["chats"]
    assert "079204001234" not in listed[0]["title"] and "4532" not in listed[0]["title"]

    # Lượt crash ngay sau khi lưu tin khách: SQLite vẫn tuyệt đối không chứa PII thô.
    app_crash = create_app(
        model=scripted(RuntimeError("boom")),
        backend_url="http://be", transport=fake.transport, today=lambda: "2026-10-26", db_path=db,
    )
    c2 = TestClient(app_crash)
    chat2 = c2.post("/agent/chats", headers=h).json()["chatId"]
    c2.post(f"/agent/chats/{chat2}/messages", json={"text": "Thẻ 4532015112830366"}, headers=h)
    with sqlite3.connect(db) as conn:
        dump = " ".join(f"{t} {p}" for t, p in conn.execute("SELECT title, payload FROM chats").fetchall())
    assert "079204001234" not in dump and "4532" not in dump


def test_multi_worker_apps_sync_dismiss_and_prevent_double_booking(tmp_path):
    db = str(tmp_path / "workers-app.sqlite3")
    fake = FakeBackend(hold_delay=0.08)
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}

    app1 = create_app(model=scripted(*hold_flow(), *hold_flow()), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26", db_path=db)
    app2 = create_app(model=scripted(), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26", db_path=db)
    c1, c2 = TestClient(app1), TestClient(app2)

    # Kịch bản 1: Worker 1 tạo proposal -> Worker 2 gọi /dismiss -> Worker 1 thấy proposalId=None và approve bị 404.
    chat1 = c1.post("/agent/chats", headers=h).json()["chatId"]
    pid1 = sent(c1, chat1, "Đặt vé", h)["cards"][-1]["proposalId"]
    assert c2.post(f"/agent/chats/{chat1}/proposals/{pid1}/dismiss", headers=h).status_code == 200
    assert c1.get(f"/agent/chats/{chat1}", headers=h).json()["proposalId"] is None
    assert c1.post(f"/agent/chats/{chat1}/proposals/{pid1}/approve", headers=h).status_code == 404
    assert fake.holds == []

    # Kịch bản 2: Worker 1 tạo proposal mới -> cả 2 worker cùng đọc trước rồi gọi /approve đồng thời -> đúng 1 booking.
    chat2 = c1.post("/agent/chats", headers=h).json()["chatId"]
    pid2 = sent(c1, chat2, "Đặt vé", h)["cards"][-1]["proposalId"]
    assert c2.get(f"/agent/chats/{chat2}", headers=h).json()["proposalId"] == pid2

    barrier = threading.Barrier(2)
    statuses = []

    def hit(client_obj):
        barrier.wait()
        statuses.append(client_obj.post(f"/agent/chats/{chat2}/proposals/{pid2}/approve", headers=h).status_code)

    t1 = threading.Thread(target=hit, args=(c1,))
    t2 = threading.Thread(target=hit, args=(c2,))
    t1.start(); t2.start(); t1.join(); t2.join()

    assert sorted(statuses) == [200, 404]
    assert len(fake.holds) == 1


def test_dismiss_from_stale_worker_does_not_clobber_newer_turn_or_proposal_from_other_worker(tmp_path):
    from flight_agent.chat import Chats
    from flight_agent.core import Proposal

    db = str(tmp_path / "stale-dismiss.sqlite3")
    fake = FakeBackend()
    h = {"Cookie": COOKIE, "X-XSRF-TOKEN": "from-header"}

    app1 = create_app(model=scripted(*hold_flow()), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26", db_path=db)
    app2 = create_app(model=scripted(), backend_url="http://be",
                      transport=fake.transport, today=lambda: "2026-10-26", db_path=db)
    c1, c2 = TestClient(app1), TestClient(app2)

    chat = c1.post("/agent/chats", headers=h).json()["chatId"]
    pid1 = sent(c1, chat, "Lượt 1", h)["cards"][-1]["proposalId"]
    # Worker 2 cache chat ở lượt 1 (pid1 còn PENDING).
    assert c2.get(f"/agent/chats/{chat}", headers=h).json()["proposalId"] == pid1

    # Kịch bản A: Worker 1 thêm tin nhắn "Lượt 2" (giữ nguyên pid1 PENDING), rồi worker 2 gọi /dismiss pid1.
    s1 = Chats(db)
    c1_chat = s1.get(chat, "user:3")
    c1_chat.shown.append({"from": "user", "text": "Lượt 2"})
    s1.save(c1_chat)

    assert c2.post(f"/agent/chats/{chat}/proposals/{pid1}/dismiss", headers=h).status_code == 200
    after_dismiss = Chats(db).get(chat, "user:3")
    assert any(e.get("text") == "Lượt 2" for e in after_dismiss.shown)
    assert s1._conn.execute("SELECT status FROM proposals WHERE id = ?", (pid1,)).fetchone()[0] == "DISMISSED"

    # Kịch bản B: Worker 2 tạo đề xuất mới p2-newer trong SQLite, rồi worker 1 (cache cũ chỉ biết pid1) save().
    c2_fresh = Chats(db).get(chat, "user:3")
    c2_fresh.harness.proposal = Proposal("p2-newer", {"journeys": []}, 1_850_000, {"type": "proposal", "proposalId": "p2-newer"})
    s_other = Chats(db)
    s_other.save(c2_fresh)

    c1_stale = s1.get(chat, "user:3")
    c1_stale.shown.append({"from": "user", "text": "Câu hỏi phụ"})
    s1.save(c1_stale)

    assert s1._conn.execute("SELECT status FROM proposals WHERE id = 'p2-newer'").fetchone()[0] == "PENDING"




