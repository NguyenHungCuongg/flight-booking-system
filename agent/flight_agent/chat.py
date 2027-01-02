"""Một chat = lịch sử tin nhắn + harness, nằm trong bộ nhớ của service.

turn() chạy model; approve() thì không: khi khách bấm "Giữ chỗ", code gửi đúng body đã duyệt.
"""
import json
import logging
import re
import sqlite3
import threading
import time
from contextlib import contextmanager
from dataclasses import asdict, dataclass, field
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import uuid4

import openai
from langchain_core.exceptions import ModelAPIError, ModelConnectionError, ModelRateLimitError, ModelTimeoutError
from langchain_core.messages import AIMessage, HumanMessage, messages_from_dict, messages_to_dict

from flight_agent.backend import Backend, BackendError
from flight_agent.core import PROPOSAL_TTL_SECONDS, Constraints, Harness, Proposal, StopRun
from flight_agent.react import run_turn

VN = timezone(timedelta(hours=7))   # giờ Việt Nam, thống nhất với app.py
CHAT_TTL_SECONDS = 7 * 86_400.0     # giữ lịch sử chat tối đa 7 ngày
MAX_CHATS_PER_OWNER = 30            # giới hạn số chat lưu trữ cho mỗi chủ sở hữu
LIST_CHATS_LIMIT = 20               # số cuộc trò chuyện gần nhất trả về cho mỗi khách
TITLE_MAX = 60                      # độ dài tối đa của tiêu đề chat
HOURLY_TOKEN_LIMIT = 150_000        # trần token mỗi giờ cho mỗi chủ sở hữu
DAILY_TOKEN_LIMIT = 500_000         # trần token mỗi ngày cho mỗi chủ sở hữu
TOKEN_USAGE_RETENTION_SECONDS = 2 * 86_400.0  # giữ lịch sử token 2 ngày để tính cửa sổ 24h
DIGIT_RUN_RE = re.compile(r"(?<!\d)\d+(?:[ .\t\u00a0-]+\d+)*(?!\d)")
_DIGIT_GROUP_RE = re.compile(r"\d+")
CCCD_RE = re.compile(r"(?<!\d)0\d{11}(?!\d)")
PII_WARNING = (
    "(Lưu ý bảo mật: Hệ thống đã tự động ẩn thông tin nhạy cảm như số CCCD hoặc số thẻ ngân hàng. "
    "Vui lòng không nhập số CCCD, hộ chiếu hay thẻ ngân hàng vào khung chat.)"
)


def luhn_valid(digits: str) -> bool:
    """Kiểm tra chuỗi chữ số có thoả thuật toán Luhn của số thẻ thanh toán hay không."""
    if not digits.isdigit():
        return False
    total = 0
    for idx, ch in enumerate(reversed(digits)):
        n = int(ch)
        if idx % 2 == 1:
            n *= 2
            if n > 9:
                n -= 9
        total += n
    return total % 10 == 0


def redact_pii(text: str) -> tuple[str, list[str]]:
    """Ẩn số thẻ thanh toán hợp lệ Luhn (13–19 số) và CCCD 12 số trước khi lưu hoặc gửi LLM."""
    kinds: list[str] = []

    def _mask_card_run(m: re.Match) -> str:
        run = m.group(0)
        groups = list(_DIGIT_GROUP_RE.finditer(run))
        parts: list[str] = []
        pos = 0
        i = 0
        while i < len(groups):
            first = groups[i].group(0)
            # Theo ISO/IEC 7812, số thẻ thanh toán không bắt đầu bằng 0 (tránh che nhầm SĐT + năm hoặc 0000...).
            if first[0] == "0":
                i += 1
                continue
            digits = ""
            best_j: int | None = None
            # Quét theo biên nhóm chữ số để không bị hạn thẻ (08/29), CVV (123) hay số vé theo sau làm trượt Luhn.
            for j in range(i, len(groups)):
                digits += groups[j].group(0)
                if len(digits) > 19:
                    break
                if len(digits) >= 13 and luhn_valid(digits):
                    best_j = j
            if best_j is not None:
                parts.append(run[pos:groups[i].start()])
                parts.append("[ĐÃ ẨN SỐ THẺ]")
                pos = groups[best_j].end()
                if "card" not in kinds:
                    kinds.append("card")
                i = best_j + 1
            else:
                i += 1
        if not parts:
            return run
        parts.append(run[pos:])
        return "".join(parts)

    def _mask_cccd(m: re.Match) -> str:
        if "cccd" not in kinds:
            kinds.append("cccd")
        return "[ĐÃ ẨN CCCD]"

    cleaned = DIGIT_RUN_RE.sub(_mask_card_run, text)
    cleaned = CCCD_RE.sub(_mask_cccd, cleaned)
    return cleaned, kinds


class ChatLimitError(Exception):
    """Ném ra khi chủ sở hữu chạm trần lưu trữ và mọi chat đều đang giữ đề xuất còn hạn."""

# Lỗi tạm thời của API LLM không phải lỗi của agent. Key hay tên model sai (401/404) vẫn làm crash.
INFRA_ERRORS = (openai.RateLimitError, openai.APITimeoutError, openai.APIConnectionError,
                openai.InternalServerError,
                # bản không phụ thuộc nhà cung cấp (client Gemini ném các lỗi này)
                ModelRateLimitError, ModelTimeoutError, ModelConnectionError, ModelAPIError)


def make_title(text: str) -> str:
    """Rút gọn tin nhắn đầu tiên thành tiêu đề một dòng, tối đa TITLE_MAX ký tự."""
    clean = " ".join(str(text).split())
    return clean if len(clean) <= TITLE_MAX else clean[:TITLE_MAX - 1].rstrip() + "…"


@dataclass
class Chat:
    id: str
    owner: str                  # định danh chủ sở hữu (VD "user:3")
    title: str = ""
    harness: Harness = field(default_factory=Harness)
    history: list = field(default_factory=list)
    # Các lượt trang đã hiển thị (tin của khách, kết quả mỗi lượt) để dựng lại khung chat khi F5.
    shown: list = field(default_factory=list)
    updated_at: float = field(default_factory=time.time)
    synced_proposal_id: str | None = None
    deleted: bool = False
    lock: threading.RLock = field(default_factory=threading.RLock)


class Chats:
    def __init__(self, db_path: str | Path = ":memory:", max_chats_per_owner: int = MAX_CHATS_PER_OWNER):
        self._chats: dict[str, Chat] = {}
        self._max_chats_per_owner = max_chats_per_owner
        self._db_lock = threading.RLock()
        self._conn = sqlite3.connect(str(db_path), check_same_thread=False, isolation_level=None)
        # Thiết lập ngoài transaction vì SQLite không cho đổi journal_mode trong transaction.
        self._conn.execute("PRAGMA busy_timeout = 5000")
        if str(db_path) != ":memory:":
            self._conn.execute("PRAGMA journal_mode = WAL")
        with self._tx():
            cols = {r[1] for r in self._conn.execute("PRAGMA table_info(chats)").fetchall()}
            has_proposals = self._conn.execute(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='proposals'"
            ).fetchone() is not None
            # Bảng v2 cũ gắn chat theo cột `session` (JSESSIONID tạm): không thể quy về user_id an toàn nên tạo lại sạch.
            if cols and "owner" not in cols:
                self._conn.execute("DROP TABLE chats")
                cols = set()
            self._conn.execute(
                "CREATE TABLE IF NOT EXISTS chats ("
                "id TEXT PRIMARY KEY, owner TEXT NOT NULL, title TEXT NOT NULL DEFAULT '', "
                "updated_at REAL NOT NULL, payload TEXT NOT NULL, proposal_expires_at REAL)"
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_chats_owner_updated ON chats(owner, updated_at DESC)"
            )
            self._conn.execute(
                "CREATE TABLE IF NOT EXISTS proposals ("
                "id TEXT PRIMARY KEY, chat_id TEXT NOT NULL, owner TEXT NOT NULL, "
                "status TEXT NOT NULL, expires_at REAL NOT NULL, payload TEXT NOT NULL)"
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_proposals_chat_status ON proposals(chat_id, status)"
            )
            self._conn.execute(
                "CREATE TABLE IF NOT EXISTS token_usage ("
                "owner TEXT NOT NULL, recorded_at REAL NOT NULL, tokens INTEGER NOT NULL)"
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_token_usage_owner_time ON token_usage(owner, recorded_at)"
            )
            # Bảng v3 đã có `owner` nhưng chưa có cột `proposal_expires_at`: thêm cột và điền lại từ payload.
            if cols and "proposal_expires_at" not in cols:
                self._conn.execute("ALTER TABLE chats ADD COLUMN proposal_expires_at REAL")
                for cid, raw in self._conn.execute("SELECT id, payload FROM chats").fetchall():
                    prop = json.loads(raw).get("proposal")
                    if isinstance(prop, dict) and prop.get("created_at") is not None:
                        self._conn.execute(
                            "UPDATE chats SET proposal_expires_at = ? WHERE id = ?",
                            (prop["created_at"] + PROPOSAL_TTL_SECONDS, cid),
                        )
            # Nâng cấp DB cũ chưa có bảng `proposals`: backfill mọi đề xuất đang mở sang trạng thái PENDING.
            if not has_proposals and cols:
                for cid, owner, raw in self._conn.execute("SELECT id, owner, payload FROM chats").fetchall():
                    prop = json.loads(raw).get("proposal")
                    if isinstance(prop, dict) and prop.get("id") and prop.get("created_at") is not None:
                        self._conn.execute(
                            "INSERT OR IGNORE INTO proposals(id, chat_id, owner, status, expires_at, payload) "
                            "VALUES (?, ?, ?, 'PENDING', ?, ?)",
                            (prop["id"], cid, owner, prop["created_at"] + PROPOSAL_TTL_SECONDS,
                             json.dumps(prop, ensure_ascii=False)),
                        )

    @contextmanager
    def _tx(self):
        """Transaction ghi tường minh BEGIN IMMEDIATE dưới _db_lock để tránh deadlock nâng cấp khoá multi-worker."""
        with self._db_lock:
            self._conn.execute("BEGIN IMMEDIATE")
            try:
                yield
            except BaseException:
                self._conn.execute("ROLLBACK")
                raise
            else:
                self._conn.execute("COMMIT")

    def _has_live_proposal(self, chat_id: str, proposal_expires_at: float | None, now: float) -> bool:
        """Kiểm tra chat có đang giữ đề xuất PENDING còn hạn hay không (ưu tiên hết hạn trong RAM và trạng thái SQLite)."""
        chat = self._chats.get(chat_id)
        if chat is not None and chat.harness.proposal is not None:
            if chat.harness.proposal.is_expired(now):
                return False
            row = self._conn.execute(
                "SELECT status, expires_at FROM proposals WHERE id = ?",
                (chat.harness.proposal.id,),
            ).fetchone()
            if row is not None:
                return row[0] == "PENDING" and row[1] > now
            return True
        return self._conn.execute(
            "SELECT 1 FROM proposals WHERE chat_id = ? AND status = 'PENDING' AND expires_at > ? LIMIT 1",
            (chat_id, now),
        ).fetchone() is not None

    def _purge_expired(self, now: float) -> None:
        """Xoá mọi chat quá hạn CHAT_TTL_SECONDS trong RAM, bảng proposals và bảng chats."""
        cutoff = now - CHAT_TTL_SECONDS
        for cid in [k for k, c in self._chats.items() if c.updated_at < cutoff]:
            c = self._chats.pop(cid, None)
            if c is not None:
                c.deleted = True
        self._conn.execute(
            "DELETE FROM proposals WHERE chat_id IN (SELECT id FROM chats WHERE updated_at < ?)",
            (cutoff,),
        )
        self._conn.execute("DELETE FROM chats WHERE updated_at < ?", (cutoff,))

    def _evict_owner(self, owner: str, target_max: int, now: float,
                     keep_id: str | None = None, strict: bool = False) -> None:
        """Dọn bớt chat cũ nhất của riêng `owner` về tối đa `target_max`, giữ lại chat có đề xuất còn hạn."""
        rows = self._conn.execute(
            "SELECT id, proposal_expires_at FROM chats WHERE owner = ? ORDER BY updated_at ASC, rowid ASC",
            (owner,),
        ).fetchall()
        need = len(rows) - target_max
        if need <= 0:
            return
        evictable = [
            cid for cid, exp in rows
            if cid != keep_id and not self._has_live_proposal(cid, exp, now)
        ]
        if strict and len(evictable) < need:
            raise ChatLimitError(
                "Bạn đang có quá nhiều đề xuất chờ duyệt. Vui lòng duyệt, sửa hoặc xoá bớt cuộc trò chuyện cũ."
            )
        for cid in evictable[:need]:
            c = self._chats.pop(cid, None)
            if c is not None:
                c.deleted = True
            self._conn.execute("DELETE FROM proposals WHERE chat_id = ? AND owner = ?", (cid, owner))
            self._conn.execute("DELETE FROM chats WHERE id = ? AND owner = ?", (cid, owner))

    def _sync_proposal(self, chat: Chat, now: float) -> None:
        """Đồng bộ riêng đề xuất worker này đã biết xuống bảng `proposals` (không quét mù đề xuất của worker khác)."""
        prop = chat.harness.proposal
        prev = chat.synced_proposal_id
        if prop is None:
            if prev is not None:
                self._conn.execute(
                    "UPDATE proposals SET status = 'DISMISSED' WHERE id = ? AND chat_id = ? AND status = 'PENDING'",
                    (prev, chat.id),
                )
                chat.synced_proposal_id = None
            return
        if prev is not None and prev != prop.id:
            self._conn.execute(
                "UPDATE proposals SET status = 'SUPERSEDED' WHERE id = ? AND chat_id = ? AND status = 'PENDING'",
                (prev, chat.id),
            )
        self._conn.execute(
            "INSERT OR IGNORE INTO proposals(id, chat_id, owner, status, expires_at, payload) "
            "VALUES (?, ?, ?, 'PENDING', ?, ?)",
            (prop.id, chat.id, chat.owner, prop.created_at + PROPOSAL_TTL_SECONDS,
             json.dumps(asdict(prop), ensure_ascii=False)),
        )
        chat.synced_proposal_id = prop.id

    def _serialize(self, chat: Chat, now: float) -> tuple[str, float | None]:
        """Chuẩn hoá tiêu đề, dọn đề xuất hết hạn và tuần tự hoá payload kèm hạn đề xuất."""
        if not chat.title:
            first = next((e.get("text", "") for e in chat.shown if e.get("from") == "user"), "")
            if first:
                chat.title = make_title(first)
        h = chat.harness
        if h.proposal and h.proposal.is_expired(now):
            h.proposal = None
        proposal_expires_at = (h.proposal.created_at + PROPOSAL_TTL_SECONDS) if h.proposal else None
        payload = json.dumps({
            "shown": chat.shown,
            "history": messages_to_dict(chat.history),
            "constraints": asdict(h.constraints) if h.constraints else None,
            "found": h.found,
            "proposal": asdict(h.proposal) if h.proposal else None,
            "known_names": {k: list(v) for k, v in h.known_names.items()},
        }, ensure_ascii=False)
        return payload, proposal_expires_at

    def create(self, owner: str) -> Chat:
        now = time.time()
        with self._tx():
            self._purge_expired(now)
            self._evict_owner(owner, self._max_chats_per_owner - 1, now, strict=True)
            chat = Chat(uuid4().hex, owner, updated_at=now)
            self._chats[chat.id] = chat
            payload, proposal_expires_at = self._serialize(chat, now)
            self._conn.execute(
                "INSERT OR REPLACE INTO chats(id, owner, title, updated_at, payload, proposal_expires_at) "
                "VALUES (?, ?, ?, ?, ?, ?)",
                (chat.id, chat.owner, chat.title, now, payload, proposal_expires_at),
            )
            return chat

    def save(self, chat: Chat) -> None:
        if chat.deleted:
            return
        now = time.time()
        with self._tx():
            if chat.deleted:
                return
            payload, proposal_expires_at = self._serialize(chat, now)
            chat.updated_at = now
            self._purge_expired(now)
            self._conn.execute(
                "INSERT OR REPLACE INTO chats(id, owner, title, updated_at, payload, proposal_expires_at) "
                "VALUES (?, ?, ?, ?, ?, ?)",
                (chat.id, chat.owner, chat.title, now, payload, proposal_expires_at),
            )
            self._sync_proposal(chat, now)
            self._evict_owner(chat.owner, self._max_chats_per_owner, now, keep_id=chat.id, strict=False)

    def get(self, chat_id: str, owner: str) -> Chat | None:
        now = time.time()
        with self._db_lock:
            chat = self._chats.get(chat_id)
            if chat is not None and (chat.deleted or now - chat.updated_at > CHAT_TTL_SECONDS):
                self._chats.pop(chat_id, None)
                with self._tx():
                    self._conn.execute("DELETE FROM proposals WHERE chat_id = ?", (chat_id,))
                    self._conn.execute("DELETE FROM chats WHERE id = ?", (chat_id,))
                return None
            if chat is None:
                row = self._conn.execute(
                    "SELECT owner, title, updated_at, payload FROM chats WHERE id = ?", (chat_id,)
                ).fetchone()
                if not row or row[0] != owner or row[2] < now - CHAT_TTL_SECONDS:
                    return None
                data = json.loads(row[3])
                h = Harness(
                    constraints=Constraints(**data["constraints"]) if data.get("constraints") else None,
                    found=data.get("found") or [],
                    proposal=Proposal(**data["proposal"]) if data.get("proposal") else None,
                    known_names={k: (v[0], v[1]) for k, v in (data.get("known_names") or {}).items()},
                )
                chat = Chat(chat_id, owner, title=row[1], harness=h,
                            history=list(messages_from_dict(data.get("history") or [])),
                            shown=data.get("shown") or [], updated_at=row[2],
                            synced_proposal_id=h.proposal.id if h.proposal else None)
                self._chats[chat_id] = chat
            if chat.owner != owner:
                return None
            if chat.harness.proposal is not None:
                if chat.harness.proposal.is_expired(now):
                    chat.harness.proposal = None
                    chat.synced_proposal_id = None
                else:
                    prow = self._conn.execute(
                        "SELECT status, expires_at FROM proposals WHERE id = ?",
                        (chat.harness.proposal.id,),
                    ).fetchone()
                    if prow is not None and (prow[0] != "PENDING" or prow[1] <= now):
                        chat.harness.proposal = None
                        chat.synced_proposal_id = None
            return chat

    def refresh_chat(self, chat: Chat) -> None:
        """Nạp lại constraints, found, history, shown và known_names mới nhất từ SQLite vào object Chat đang giữ."""
        with self._db_lock:
            row = self._conn.execute(
                "SELECT title, updated_at, payload FROM chats WHERE id = ? AND owner = ?",
                (chat.id, chat.owner),
            ).fetchone()
            if not row:
                return
            data = json.loads(row[2])
            chat.title = row[0]
            chat.updated_at = row[1]
            chat.shown = data.get("shown") or []
            chat.history = list(messages_from_dict(data.get("history") or []))
            chat.harness.constraints = Constraints(**data["constraints"]) if data.get("constraints") else None
            chat.harness.found = data.get("found") or []
            chat.harness.known_names = {k: (v[0], v[1]) for k, v in (data.get("known_names") or {}).items()}

    def claim_proposal(self, chat_id: str, owner: str, proposal_id: str,
                       now: float | None = None) -> Proposal | None:
        """Chiếm quyền duyệt một đề xuất PENDING còn hạn một cách nguyên tử cấp SQLite multi-worker."""
        ts = time.time() if now is None else now
        with self._tx():
            cur = self._conn.execute(
                "UPDATE proposals SET status = 'IN_PROGRESS' "
                "WHERE id = ? AND chat_id = ? AND owner = ? AND status = 'PENDING' AND expires_at > ?",
                (proposal_id, chat_id, owner, ts),
            )
            if cur.rowcount != 1:
                return None
            row = self._conn.execute("SELECT payload FROM proposals WHERE id = ?", (proposal_id,)).fetchone()
            if row is None:
                return None
            return Proposal(**json.loads(row[0]))

    def finish_proposal(self, proposal_id: str, status: str) -> None:
        """Đóng đề xuất IN_PROGRESS sang USED (đã tạo/huỷ đơn) hoặc FAILED (dừng trước khi ghi)."""
        if status not in ("USED", "FAILED"):
            raise ValueError(f"Trạng thái đề xuất không hợp lệ: {status}")
        with self._tx():
            self._conn.execute(
                "UPDATE proposals SET status = ? WHERE id = ? AND status = 'IN_PROGRESS'",
                (status, proposal_id),
            )

    def dismiss_proposal(self, chat_id: str, owner: str, proposal_id: str) -> bool:
        """Đánh dấu DISMISSED một đề xuất PENDING và cập nhật ngay cột chats/RAM mà không ghi đè lượt mới của worker khác."""
        with self._tx():
            cur = self._conn.execute(
                "UPDATE proposals SET status = 'DISMISSED' "
                "WHERE id = ? AND chat_id = ? AND owner = ? AND status = 'PENDING'",
                (proposal_id, chat_id, owner),
            )
            if cur.rowcount > 0:
                row = self._conn.execute(
                    "SELECT payload FROM chats WHERE id = ? AND owner = ?",
                    (chat_id, owner),
                ).fetchone()
                if row is not None:
                    data = json.loads(row[0])
                    prop = data.get("proposal")
                    if isinstance(prop, dict) and prop.get("id") == proposal_id:
                        data["proposal"] = None
                        self._conn.execute(
                            "UPDATE chats SET payload = ?, proposal_expires_at = NULL WHERE id = ? AND owner = ?",
                            (json.dumps(data, ensure_ascii=False), chat_id, owner),
                        )
            chat = self._chats.get(chat_id)
            if (chat is not None and chat.owner == owner and chat.harness.proposal
                    and chat.harness.proposal.id == proposal_id):
                chat.harness.proposal = None
                chat.synced_proposal_id = None
            return cur.rowcount > 0

    def list_for(self, owner: str, limit: int = LIST_CHATS_LIMIT) -> list[dict]:
        """Các cuộc trò chuyện gần nhất có ít nhất một tin nhắn của chủ sở hữu."""
        cutoff = time.time() - CHAT_TTL_SECONDS
        with self._db_lock:
            rows = self._conn.execute(
                "SELECT id, title, updated_at FROM chats "
                "WHERE owner = ? AND title != '' AND updated_at >= ? "
                "ORDER BY updated_at DESC LIMIT ?",
                (owner, cutoff, limit),
            ).fetchall()
        return [
            {
                "chatId": cid,
                "title": title,
                "updatedAt": datetime.fromtimestamp(updated_at, VN).isoformat(timespec="seconds"),
            }
            for cid, title, updated_at in rows
        ]

    def delete(self, chat_id: str, owner: str) -> bool:
        """Xoá cuộc trò chuyện thuộc chủ sở hữu ngay lập tức (không chờ chat.lock);
        đặt deleted=True dưới _db_lock để luồng nền gọi save() không ghi hồi sinh."""
        with self._tx():
            chat = self._chats.get(chat_id)
            if chat is not None:
                if chat.owner != owner or chat.deleted:
                    return False
                chat.deleted = True
                self._chats.pop(chat_id, None)
                self._conn.execute("DELETE FROM proposals WHERE chat_id = ? AND owner = ?", (chat_id, owner))
                self._conn.execute("DELETE FROM chats WHERE id = ? AND owner = ?", (chat_id, owner))
                return True
            self._conn.execute("DELETE FROM proposals WHERE chat_id = ? AND owner = ?", (chat_id, owner))
            cur = self._conn.execute("DELETE FROM chats WHERE id = ? AND owner = ?", (chat_id, owner))
            return cur.rowcount > 0

    def record_tokens(self, owner: str, tokens: int, now: float | None = None) -> None:
        """Ghi nhận số token đã dùng cho `owner` và dọn các bản ghi quá hạn lưu trữ."""
        if tokens <= 0:
            return
        ts = time.time() if now is None else now
        with self._tx():
            self._conn.execute(
                "INSERT INTO token_usage(owner, recorded_at, tokens) VALUES (?, ?, ?)",
                (owner, ts, int(tokens)),
            )
            self._conn.execute(
                "DELETE FROM token_usage WHERE recorded_at < ?",
                (ts - TOKEN_USAGE_RETENTION_SECONDS,),
            )

    def token_usage(self, owner: str, now: float | None = None) -> tuple[int, int]:
        """Trả (hourly_used, daily_used) tổng token của `owner` trong 3.600s và 86.400s gần nhất."""
        ts = time.time() if now is None else now
        with self._db_lock:
            hourly, daily = self._conn.execute(
                "SELECT COALESCE(SUM(CASE WHEN recorded_at >= ? THEN tokens ELSE 0 END), 0), "
                "COALESCE(SUM(tokens), 0) "
                "FROM token_usage WHERE owner = ? AND recorded_at >= ?",
                (ts - 3_600.0, owner, ts - 86_400.0),
            ).fetchone()
        return int(hourly), int(daily)


trace_log = logging.getLogger("flight_agent.trace")


def log_turn(chat_id: str, action: str, harness: Harness, latency_ms: int) -> dict:
    """Ghi một dòng JSON trace cấu trúc sau mỗi lượt, không chứa tham số PII của hành khách."""
    entry = {
        "chat_id": chat_id,
        "action": action,
        "steps": [{"tool": t["tool"], "status": t["status"]} for t in harness.trace],
        "stop_reason": harness.stop_reason,
        "model_calls": harness.model_calls,
        "tokens": harness.tokens_used,
        "latency_ms": latency_ms,
    }
    trace_log.info(json.dumps(entry, ensure_ascii=False))
    return entry


def _result(chat: Chat, reply: str) -> dict:
    return {"reply": reply, "trace": chat.harness.trace, "cards": chat.harness.cards}


def _handoff(chat: Chat, *before) -> dict:
    """Harness đã dừng: thêm thẻ bàn giao, câu hỏi của thẻ là câu trả lời của lượt này."""
    card = chat.harness.handoff()
    chat.harness.cards.append(card)
    chat.history = [*chat.history, *before, AIMessage(card["question"])]
    return _result(chat, card["question"])


def turn(chat: Chat, model, text: str, backend: Backend, today: str, on_step=None,
         store: Chats | None = None, cancel_event: threading.Event | None = None) -> dict:
    with chat.lock:
        t0 = time.monotonic()
        text, redacted = redact_pii(text)
        h = chat.harness
        h.begin_turn(backend, today, on_step, cancel_event=cancel_event)
        before = h.proposal
        try:
            try:
                reply, chat.history = run_turn(h, model, chat.history, text)
            except StopRun:
                pass
            except INFRA_ERRORS:
                h.stop("infra")
            except Exception:
                h.proposal = before     # lượt hỏng không trả thẻ nào, nên đề xuất của nó không được duyệt
                raise
            if h.stop_reason == "cancelled":
                h.proposal = before     # đề xuất tạo ra trong lượt bị huỷ không được giữ lại
            if h.stop_reason:
                # Lần invoke bị huỷ có thể còn tool call chưa có kết quả: chỉ giữ tin nhắn của khách.
                out = _handoff(chat, HumanMessage(text))
                if redacted:
                    # UI ẩn turn.reply khi có thẻ handoff nên phải gắn cảnh báo vào cả card["question"].
                    card = h.cards[-1]
                    card["question"] = f"{card['question']}\n{PII_WARNING}"
                    out["reply"] = card["question"]
                    chat.history[-1] = AIMessage(card["question"])
            else:
                if redacted:
                    reply = f"{reply}\n\n{PII_WARNING}" if reply else PII_WARNING
                out = _result(chat, reply)
            if store is not None:
                store.save(chat)
            log_turn(chat.id, "turn", h, int((time.monotonic() - t0) * 1000))
            return out
        finally:
            # Ghi token ở finally để cả lượt lỗi/crash hay chat đã xoá vẫn bị tính vào hạn mức.
            if store is not None and h.tokens_used > 0:
                store.record_tokens(chat.owner, h.tokens_used)


def approve(chat: Chat, model, proposal_id: str, backend: Backend, today: str,
            store: Chats | None = None) -> dict:
    with chat.lock:
        t0 = time.monotonic()
        h = chat.harness
        h.begin_turn(backend, today)
        if store is not None:
            proposal = store.claim_proposal(chat.id, chat.owner, proposal_id)
            if proposal is None:
                if h.proposal is not None and h.proposal.id == proposal_id:
                    h.proposal = None
                    chat.synced_proposal_id = None
                raise LookupError(proposal_id)
            h.proposal = None       # đồng bộ RAM ngay sau khi SQLite đã khoá IN_PROGRESS
            chat.synced_proposal_id = None
            store.refresh_chat(chat)
        else:
            proposal = h.proposal
            if proposal is not None and proposal.is_expired():
                h.proposal = proposal = None
            if proposal is None or proposal.id != proposal_id:
                raise LookupError(proposal_id)
            h.proposal = None       # trước khi gọi backend: mỗi đề xuất chỉ duyệt được một lần

        def _finish(status: str) -> None:
            if store is not None:
                store.finish_proposal(proposal.id, status)

        if proposal.action == "cancel":
            code = proposal.body["code"]
            try:
                backend.post(f"/api/bookings/{code}/cancel")
                detail = backend.get(f"/api/bookings/{code}")
                done = detail.get("status") == "CANCELLED"
            except BackendError as e:
                if e.status in (401, 403):
                    _finish("FAILED")
                    h.backend_error(e)
                    out = _handoff(chat)
                    if store is not None:
                        store.save(chat)
                    log_turn(chat.id, "approve_cancel", h, int((time.monotonic() - t0) * 1000))
                    return out
                done = False
            if not done:
                _finish("FAILED")
                h.cancel_code = code
                h.stop("cancel_failed")
                out = _handoff(chat)
                if store is not None:
                    store.save(chat)
                log_turn(chat.id, "approve_cancel", h, int((time.monotonic() - t0) * 1000))
                return out
            _finish("USED")
            reply = f"Đã huỷ giữ chỗ {code}."
            chat.history = [*chat.history, AIMessage(reply)]
            h.cards.append({"type": "cancelled", "code": code})
            if store is not None:
                store.save(chat)
            log_turn(chat.id, "approve_cancel", h, int((time.monotonic() - t0) * 1000))
            return _result(chat, reply)

        def _abort_handoff(status: str) -> dict:
            _finish(status)
            out = _handoff(chat)
            if store is not None:
                store.save(chat)
            log_turn(chat.id, "approve", h, int((time.monotonic() - t0) * 1000))
            return out

        # Kiểm tra lại giá ngay trước khi giữ chỗ để chặn TOCTOU trong cửa sổ 15 phút.
        try:
            fresh = backend.post("/api/bookings/quote", proposal.body)
        except BackendError as e:
            if e.status in (401, 403):
                h.backend_error(e)
            else:
                h.requote_error = e.detail or e.code
                h.stop("requote_failed")
            return _abort_handoff("FAILED")
        if fresh.get("totalAmount") != proposal.total:
            h.price_change = (proposal.total, fresh.get("totalAmount"))
            h.stop("price_changed")
            return _abort_handoff("FAILED")
        try:
            created = backend.post("/api/bookings", proposal.body)
        except BackendError as e:
            if e.status == 0 or e.status >= 500:
                # Lỗi mạng/timeout hoặc 5xx sau khi đã gửi POST /api/bookings: kết quả chưa chắc chắn,
                # giữ nguyên IN_PROGRESS trong SQLite và bàn giao kiểm tra /bookings thay vì báo FAILED hay đề xuất đơn mới.
                h.stop("hold_uncertain")
                out = _handoff(chat)
                if store is not None:
                    store.save(chat)
                log_turn(chat.id, "approve", h, int((time.monotonic() - t0) * 1000))
                return out
            _finish("FAILED")
            if e.status in (401, 403):
                h.backend_error(e)
                out = _handoff(chat)
                if store is not None:
                    store.save(chat)
                log_turn(chat.id, "approve", h, int((time.monotonic() - t0) * 1000))
                return out
            return turn(chat, model, f"[Hệ thống] Giữ chỗ thất bại: {e.code}: {e.detail}. "
                                     "Đề xuất chuyến khác nếu còn chuyến thoả ràng buộc.", backend, today, store=store)
        code = created["code"]
        try:
            detail = backend.get(f"/api/bookings/{code}")
            done = h.is_done(detail, proposal)
        except BackendError:
            done = False
        if not done:
            # Kiểm tra lại bằng /quote đã chặn TOCTOU 15 phút; nếu vẫn lệch trong cửa sổ mili-giây
            # sau khi tạo đơn hoặc đọc lại lỗi thì bàn giao link /bookings/{code}, không tự ý huỷ mù đơn thật.
            h.held_code = code
            h.stop("hold_mismatch")
            return _abort_handoff("USED")
        _finish("USED")
        expires = detail["holdExpiresAt"]
        reply = f"Đã giữ chỗ {code}, hết hạn lúc {expires[11:16]} ngày {expires[8:10]}/{expires[5:7]}/{expires[:4]}."
        chat.history = [*chat.history, AIMessage(reply)]
        h.cards.append({"type": "held", "code": code, "holdExpiresAt": expires, "totalAmount": detail["totalAmount"]})
        if store is not None:
            store.save(chat)
        log_turn(chat.id, "approve", h, int((time.monotonic() - t0) * 1000))
        return _result(chat, reply)
