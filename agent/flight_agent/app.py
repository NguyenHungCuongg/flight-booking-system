"""Service FastAPI: Next.js chuyển /agent/* tới đây. Chạy bằng
uv run uvicorn flight_agent.app:create_app --factory --port 8000
"""
import asyncio
import json
import logging
import os
import queue
import threading
import time
from collections import deque
from collections.abc import Callable
from datetime import datetime, timedelta, timezone

import httpx
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException, Request, Response
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from flight_agent.backend import Backend, BackendError
from flight_agent.chat import (
    Chat,
    ChatLimitError,
    Chats,
    DAILY_TOKEN_LIMIT,
    HOURLY_TOKEN_LIMIT,
    MAX_CHATS_PER_OWNER,
    approve,
    redact_pii,
    turn,
)
from flight_agent.model import make_model

log = logging.getLogger(__name__)
VN = timezone(timedelta(hours=7))   # Việt Nam không có giờ mùa hè; không dùng zoneinfo vì Windows thiếu tzdata
BUSY_DETAIL = "Trợ lý đang xử lý yêu cầu trước đó của bạn. Vui lòng chờ ít giây rồi thử lại."
MAX_CONCURRENT_STREAMS = 20
SSE_HEARTBEAT_SECONDS = 15.0
SSE_POLL_SECONDS = 0.05
STREAMS_FULL_DETAIL = "Trợ lý đang phục vụ nhiều yêu cầu cùng lúc. Vui lòng thử lại sau ít giây."


class _CancelOnCloseStream(StreamingResponse):
    """Đảm bảo `on_close()` luôn chạy khi stream SSE kết thúc hoặc client ngắt kết nối."""

    def __init__(self, *args, on_close: Callable[[], None], **kwargs):
        super().__init__(*args, **kwargs)
        self._on_close = on_close

    async def __call__(self, scope, receive, send) -> None:
        try:
            await super().__call__(scope, receive, send)
        finally:
            self._on_close()


def vn_today(now: datetime | None = None) -> str:
    return (now or datetime.now(timezone.utc)).astimezone(VN).date().isoformat()


def _env_int(name: str, default: int) -> int:
    """Đọc số nguyên dương từ biến môi trường; không hợp lệ hoặc <= 0 thì trả về `default`."""
    raw = os.environ.get(name)
    if raw is None:
        return default
    try:
        val = int(raw)
    except ValueError:
        return default
    return val if val > 0 else default


class Message(BaseModel):
    text: str = Field(min_length=1, max_length=1000)


def create_app(model=None, backend_url: str | None = None, transport: httpx.BaseTransport | None = None,
               today: Callable[[], str] = vn_today, rate_limit: int = 15,
               rate_window: float = 60.0, db_path: str | None = None,
               chat_rate_limit: int = 10, max_chats_per_owner: int = MAX_CHATS_PER_OWNER,
               hourly_token_limit: int | None = None, daily_token_limit: int | None = None,
               max_concurrent_streams: int | None = None,
               sse_heartbeat: float = SSE_HEARTBEAT_SECONDS) -> FastAPI:
    load_dotenv()
    model = model or make_model()
    backend_url = backend_url or os.environ.get("BACKEND_URL", "http://localhost:8080")
    hourly_limit = _env_int("AGENT_HOURLY_TOKEN_LIMIT", HOURLY_TOKEN_LIMIT) if hourly_token_limit is None else hourly_token_limit
    daily_limit = _env_int("AGENT_DAILY_TOKEN_LIMIT", DAILY_TOKEN_LIMIT) if daily_token_limit is None else daily_token_limit
    max_streams = (_env_int("AGENT_MAX_CONCURRENT_STREAMS", MAX_CONCURRENT_STREAMS)
                   if max_concurrent_streams is None else max_concurrent_streams)
    chats = Chats(db_path or os.environ.get("AGENT_DB_PATH", ":memory:"),
                  max_chats_per_owner=max_chats_per_owner)
    rate_buckets: dict[str, deque[float]] = {}
    chat_rate_buckets: dict[str, deque[float]] = {}
    rate_lock = threading.Lock()
    active_owners: set[str] = set()
    active_streams = 0
    active_lock = threading.Lock()
    app = FastAPI(title="SkyLine agent")

    def acquire_owner(owner: str) -> None:
        """Chiếm slot chạy cho `owner`; ném 409 nếu đang có lượt gửi tin hoặc duyệt đề xuất khác."""
        with active_lock:
            if owner in active_owners:
                raise HTTPException(409, BUSY_DETAIL)
            active_owners.add(owner)

    def acquire_stream(owner: str) -> None:
        """Chiếm đồng thời slot chạy của `owner` và slot SSE toàn service; ném 409/429 nguyên tử."""
        nonlocal active_streams
        with active_lock:
            if owner in active_owners:
                raise HTTPException(409, BUSY_DETAIL)
            if active_streams >= max_streams:
                raise HTTPException(429, STREAMS_FULL_DETAIL)
            active_owners.add(owner)
            active_streams += 1

    def release_owner(owner: str) -> None:
        """Nhả slot chạy của `owner`."""
        with active_lock:
            active_owners.discard(owner)

    def _check_bucket(buckets: dict[str, deque[float]], owner: str, limit: int, detail: str) -> None:
        """Giới hạn tần suất theo `owner` trên từng bucket riêng trong cửa sổ trượt `rate_window`."""
        now = time.monotonic()
        with rate_lock:
            bucket = buckets.setdefault(owner, deque())
            while bucket and now - bucket[0] > rate_window:
                bucket.popleft()
            if len(bucket) >= limit:
                raise HTTPException(429, detail)
            bucket.append(now)

    def check_token_quota(owner: str) -> None:
        """Chặn lượt mới bằng HTTP 429 khi `owner` đã chạm hạn mức token giờ hoặc ngày."""
        hourly_used, daily_used = chats.token_usage(owner)
        if hourly_limit > 0 and hourly_used >= hourly_limit:
            raise HTTPException(
                429,
                "Bạn đã dùng hết hạn mức trợ lý trong giờ này. Vui lòng thử lại sau hoặc tự đặt trên /flights.",
            )
        if daily_limit > 0 and daily_used >= daily_limit:
            raise HTTPException(
                429,
                "Bạn đã dùng hết hạn mức trợ lý trong hôm nay. Vui lòng thử lại ngày mai hoặc tự đặt trên /flights.",
            )

    def check_rate_limit(owner: str) -> None:
        _check_bucket(rate_buckets, owner, rate_limit,
                      "Bạn gửi tin nhắn quá nhanh. Vui lòng chờ ít giây rồi thử lại.")

    def check_chat_rate_limit(owner: str) -> None:
        _check_bucket(chat_rate_buckets, owner, chat_rate_limit,
                      "Bạn tạo cuộc trò chuyện mới quá nhanh. Vui lòng chờ ít giây rồi thử lại.")

    def backend(request: Request) -> Backend:
        # Cookie và X-XSRF-TOKEN chuyển tiếp nguyên từ request của trình duyệt (spec §5.2, §5.3).
        return Backend(backend_url, request.headers.get("cookie", ""), request.headers.get("x-xsrf-token"),
                       transport)

    def require_owner(request: Request) -> str:
        """Xác thực phiên với backend qua GET /api/me và trả về định danh tài khoản `user:<id>`."""
        if not request.cookies.get("JSESSIONID"):
            raise HTTPException(401, "Bạn cần đăng nhập.")
        try:
            me = backend(request).get("/api/me")
        except BackendError as e:
            if e.status == 401:
                raise HTTPException(401, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
            if e.status == 403:
                raise HTTPException(403, "Trợ lý chỉ dùng cho tài khoản khách hàng.")
            raise HTTPException(503, "Không kết nối được hệ thống. Hãy thử lại sau.")
        if me.get("role") != "CUSTOMER":
            raise HTTPException(403, "Trợ lý chỉ dùng cho tài khoản khách hàng.")
        return f"user:{me['id']}"

    def chat_of(request: Request, chat_id: str, owner: str | None = None) -> Chat:
        chat = chats.get(chat_id, owner or require_owner(request))
        if chat is None:
            raise HTTPException(404, "Không tìm thấy cuộc trò chuyện.")
        return chat

    # Endpoint dạng def (không async): FastAPI chạy trong threadpool, Chat.lock lo phần chạy song song.
    @app.get("/agent/chats")
    def list_chats(request: Request):
        return {"chats": chats.list_for(require_owner(request))}

    @app.post("/agent/chats", status_code=201)
    def create_chat(request: Request):
        owner = require_owner(request)
        check_chat_rate_limit(owner)
        try:
            return {"chatId": chats.create(owner).id}
        except ChatLimitError as e:
            raise HTTPException(409, str(e))

    @app.get("/agent/chats/{chat_id}")
    def read_chat(chat_id: str, request: Request):
        chat = chat_of(request, chat_id)
        with chat.lock:     # đang có lượt chạy thì chờ lượt xong
            if chat.deleted:
                raise HTTPException(404, "Không tìm thấy cuộc trò chuyện.")
            proposal = chat.harness.proposal
            # Bản sao: FastAPI chuyển sang JSON sau khi đã nhả lock.
            return {"entries": list(chat.shown), "proposalId": proposal.id if proposal else None}

    @app.delete("/agent/chats/{chat_id}", status_code=204)
    def delete_chat(chat_id: str, request: Request):
        if not chats.delete(chat_id, require_owner(request)):
            raise HTTPException(404, "Không tìm thấy cuộc trò chuyện.")
        return Response(status_code=204)

    # Tin của khách chỉ ghi ở đây: tin "[Hệ thống]" mà approve() tự gửi cho model không hiện ra.
    # Ghi trước khi chạy lượt: lượt hỏng thì trang vẫn đang hiện tin này.
    # Trả text/event-stream: mỗi bước tool xong là một sự kiện "step", cuối cùng là "turn".
    @app.post("/agent/chats/{chat_id}/messages")
    def send(chat_id: str, message: Message, request: Request):
        owner = require_owner(request)
        chat = chat_of(request, chat_id, owner)     # 404 trả JSON trước khi stream
        acquire_stream(owner)
        closed = False
        cancel_event = threading.Event()

        def on_close() -> None:
            """Idempotent: đặt cờ huỷ vòng ReAct và trả slot SSE đúng một lần."""
            nonlocal closed, active_streams
            cancel_event.set()
            with active_lock:
                if not closed:
                    closed = True
                    active_streams -= 1

        try:
            check_token_quota(owner)
            check_rate_limit(owner)
            back, day, events = backend(request), today(), queue.Queue()

            # Lượt chạy trong luồng riêng: RLock phải nhả trên đúng luồng đã lấy nó, còn generator bên dưới
            # bị Starlette gọi trên nhiều luồng khác nhau. Khách đóng stream thì cancel_event dừng sớm vòng ReAct.
            def run():
                try:
                    with chat.lock:
                        if chat.deleted:
                            return
                        clean_text, _ = redact_pii(message.text)
                        chat.shown.append({"from": "user", "text": clean_text})
                        chats.save(chat)
                        out = turn(chat, model, message.text, back, day,
                                   on_step=lambda t: events.put({"type": "step", **t}),
                                   store=chats, cancel_event=cancel_event)
                        if chat.deleted:
                            return
                        chat.shown.append({"from": "agent", "turn": out})
                        chats.save(chat)
                    events.put({"type": "turn", "turn": out})
                except Exception:
                    log.exception("Lượt chat hỏng")     # stream đóng không có "turn", trang báo lỗi
                finally:
                    # Nhả slot trước EOF để khách vừa nhận xong luồng không bị 409 khi gửi lượt kế tiếp.
                    release_owner(owner)
                    events.put(None)

            threading.Thread(target=run, daemon=True).start()
        except BaseException:
            release_owner(owner)
            on_close()
            raise

        async def stream():
            waited = 0.0
            try:
                while True:
                    try:
                        event = events.get_nowait()
                    except queue.Empty:
                        await asyncio.sleep(SSE_POLL_SECONDS)
                        waited += SSE_POLL_SECONDS
                        if sse_heartbeat > 0 and waited >= sse_heartbeat:
                            waited = 0.0
                            yield ": ping\n\n"
                        continue
                    if event is None:
                        return
                    waited = 0.0
                    yield f"data: {json.dumps(event, ensure_ascii=False)}\n\n"
            finally:
                on_close()

        # no-transform: lớp gzip của Next.js không nén nên không gom các sự kiện lại (plan Bước 6, Task 1).
        return _CancelOnCloseStream(stream(), on_close=on_close, media_type="text/event-stream",
                                    headers={"Cache-Control": "no-cache, no-transform"})

    # Khách bấm "Sửa": đề xuất hết hiệu lực, F5 thì thẻ không mở lại.
    @app.post("/agent/chats/{chat_id}/proposals/{proposal_id}/dismiss")
    def dismiss_proposal(chat_id: str, proposal_id: str, request: Request):
        owner = require_owner(request)
        chat = chat_of(request, chat_id, owner)
        with chat.lock:
            if chat.deleted:
                raise HTTPException(404, "Không tìm thấy cuộc trò chuyện.")
            dismissed = chats.dismiss_proposal(chat.id, owner, proposal_id)
            if dismissed or (chat.harness.proposal and chat.harness.proposal.id == proposal_id):
                if chat.harness.proposal and chat.harness.proposal.id == proposal_id:
                    chat.harness.proposal = None
                chats.save(chat)

    @app.post("/agent/chats/{chat_id}/proposals/{proposal_id}/approve")
    def approve_proposal(chat_id: str, proposal_id: str, request: Request):
        owner = require_owner(request)
        chat = chat_of(request, chat_id, owner)
        acquire_owner(owner)
        try:
            with chat.lock:
                if chat.deleted:
                    raise HTTPException(404, "Không tìm thấy cuộc trò chuyện.")
                try:
                    out = approve(chat, model, proposal_id, backend(request), today(), store=chats)
                except LookupError:
                    raise HTTPException(404, "Thẻ này đã hết hiệu lực.")
                chat.shown.append({"from": "agent", "turn": out})
                chats.save(chat)
                return out
        finally:
            release_owner(owner)

    return app
