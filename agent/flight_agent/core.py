"""Ràng buộc, chuẩn hoá và harness của trợ lý đặt vé.

    Agent = Model + Harness

MODEL đề xuất lời gọi tool. HARNESS (file này) quyết định lời gọi có được chạy không, ghi lại,
dừng lượt chat, và dùng CODE để quyết định việc đã xong hay chưa.
"""
import json
import re
import threading
import time
import unicodedata
from collections import deque
from collections.abc import Callable
from dataclasses import dataclass, field
from datetime import date as Date, datetime
from typing import TypedDict
from uuid import uuid4

from flight_agent.backend import Backend, BackendError
from flight_agent.policies import fill, load_sections

KEYS = ("depart_before", "depart_after", "max_price")
BUDGET = 10          # tối đa số lần gọi model mỗi lượt chat
TURN_TIMEOUT_SECONDS = 90.0  # trần thời gian tổng cho một lượt chat
TOKEN_BUDGET = 40_000        # trần token tổng cho một lượt chat
PROPOSAL_TTL_SECONDS = 900.0 # thời hạn hiệu lực của thẻ đề xuất (15 phút)
LOOP_WINDOW = 6      # xét 6 lời gọi tool gần nhất ...
LOOP_REPEAT = 3      # ... cùng (tool, args) 3 lần = lặp
STALL_LIMIT = 4      # 4 lời gọi tool liên tiếp đều lỗi = bế tắc (stall)
LOOP_PRICE_STEP = 50_000      # làm tròn max_price theo bậc 50.000đ khi tính fingerprint chống lặp
DEFAULT_TOOL_CALL_LIMIT = 4   # trần gọi mặc định cho mỗi loại tool trong một lượt
TOOL_CALL_LIMITS: dict[str, int] = {
    "search_flights": 3,
    "propose_hold": 3,
    "set_constraints": 4,
    "read_policy": 3,
    "airline_rules": 4,
    "list_recent_passengers": 2,
    "list_my_bookings": 2,
    "get_booking": 4,
    "refund_quote": 4,
    "reschedule_options": 4,
    "propose_cancel": 3,
}
_UPPER_KEYS = frozenset({"origin", "destination", "airline", "cabin", "code", "direction", "voucher_code", "gender"})
_CLEARABLE_KEYS = frozenset({"depart_before", "depart_after", "max_price", "return_date", "airline"})
RECENT_BOOKINGS = 3  # số booking gần nhất mà list_recent_passengers đọc
MY_BOOKINGS = 10     # số booking gần nhất mà list_my_bookings đọc
STATES = {"PENDING_PAYMENT": "chờ thanh toán", "ISSUED": "đã xuất vé", "EXPIRED": "hết hạn giữ chỗ",
          "CANCELLED": "đã huỷ", "REFUNDED": "đã hoàn"}
BOOKING_CODE = re.compile(r"[A-HJ-NP-Z2-9]{6}")     # BR-46, như BookingCodes.ALPHABET của backend
BAD_CODE = {"status": "invalid_param", "hint": "Mã booking gồm 6 chữ và số, ví dụ K7M2QX."}
PAX_KEYS = ("type", "lastName", "firstName", "gender", "dateOfBirth")
MATCHING = 5         # số mục tối đa của matching: khứ hồi ghép mọi cặp nên số mục tăng theo tích
DIRECTIONS = ("OUTBOUND", "RETURN")
MAX_SECTIONS = 4     # số mục chính sách tối đa mỗi lần read_policy
CABINS = {"ECONOMY": "phổ thông", "PREMIUM_ECONOMY": "phổ thông đặc biệt", "BUSINESS": "thương gia",
          "FIRST": "hạng nhất"}


# =====================================================================
# 1. RÀNG BUỘC LÀ DỮ LIỆU
# =====================================================================
def _vnd(n: int) -> str:
    return f"{n:,}".replace(",", ".")


def _money(n: int) -> str:
    return f"{_vnd(n)} đ"


def _conditions(f: dict) -> str:
    """Điều kiện của một gói giá (FareOption hoặc FareFamilyResponse) trên một dòng."""
    refund = ("không hoàn vé" if not f["refundable"] else "hoàn vé miễn phí" if not f["refundFee"]
              else f"hoàn vé phí {_money(f['refundFee'])} mỗi khách")
    change = ("không đổi vé" if not f["changeable"] else "đổi vé miễn phí" if not f["changeFee"]
              else f"đổi vé phí {_money(f['changeFee'])} mỗi khách")
    checked = f"ký gửi {f['checkedBaggageKg']} kg" if f["checkedBaggageKg"] else "không có ký gửi"
    return f"xách tay {f['carryOnKg']} kg, {checked}, {refund}, {change}"


def _when(iso: str) -> str:
    """Giờ ISO có offset của API → "08:10 ngày 30/10/2026", giữ nguyên múi giờ API đã trả."""
    return f"{iso[11:16]} ngày {iso[8:10]}/{iso[5:7]}/{iso[:4]}"


@dataclass(frozen=True)
class Constraints:
    origin: str
    destination: str
    date: str                           # ngày cất cánh theo giờ sân bay đi, YYYY-MM-DD
    depart_before: str | None = None    # HH:MM có số 0 ở đầu; None = không giới hạn
    depart_after: str | None = None     # HH:MM có số 0 ở đầu; None = không giới hạn
    max_price: int | None = None        # VND, tổng cả booking; None = không giới hạn
    adults: int = 1
    children: int = 0
    infants: int = 0
    return_date: str | None = None      # ngày cất cánh chiều về YYYY-MM-DD; None = một chiều
    cabin: str = "ECONOMY"
    airline: str | None = None
    nonstop: bool = False
    refundable: bool = False
    changeable: bool = False

    @property
    def counts(self) -> str:
        return f"{self.adults} người lớn, {self.children} trẻ em, {self.infants} em bé"

    def to_prompt(self) -> str:
        before = self.depart_before or "không giới hạn"
        after = f", cất cánh từ {self.depart_after}" if self.depart_after else ""
        price = f"{_vnd(self.max_price)} đ" if self.max_price is not None else "không giới hạn"
        back = f", về ngày {self.return_date}" if self.return_date else ", một chiều"
        extras = []
        if self.cabin != "ECONOMY":
            extras.append(f"hạng {CABINS.get(self.cabin, self.cabin)}")
        if self.airline:
            extras.append(f"hãng {self.airline}")
        if self.nonstop:
            extras.append("bay thẳng")
        if self.refundable:
            extras.append("gói hoàn được")
        if self.changeable:
            extras.append("gói đổi được")
        more = (", " + ", ".join(extras)) if extras else ""
        return (f"Ràng buộc hiện tại: {self.origin} → {self.destination} ngày {self.date}{back} cho {self.counts}, "
                f"chiều đi cất cánh trước {before}{after}, giá tối đa (tổng khách trả: mọi chiều, gồm hành lý, sau giảm giá) "
                f"{price}{more}.")

    def broken(self, origin: str, destination: str, departure: str, price: int,
               back: tuple[str, str, str] | None = None, *, airline: str | None = None,
               stops: int = 0, refundable: bool = True, changeable: bool = True) -> list[str]:
        """Tên các ràng buộc bị vi phạm. `departure` là giờ địa phương ISO có offset, vd 2026-10-30T08:10:00+07:00.
        `back`: (sân bay đi, sân bay đến, giờ cất cánh) của chiều về; None nếu một chiều."""
        checks = [("origin", origin == self.origin),
                  ("destination", destination == self.destination),
                  ("date", departure[:10] == self.date),
                  ("depart_before", self.depart_before is None or departure[11:16] < self.depart_before),
                  ("depart_after", self.depart_after is None or departure[11:16] >= self.depart_after),
                  ("max_price", self.max_price is None or price <= self.max_price),
                  ("return_date", back is None if self.return_date is None else back is not None
                   and (back[0], back[1], back[2][:10]) == (self.destination, self.origin, self.return_date)),
                  ("airline", self.airline is None or airline == self.airline),
                  ("nonstop", not self.nonstop or stops == 0),
                  ("refundable", not self.refundable or refundable),
                  ("changeable", not self.changeable or changeable)]
        return [name for name, ok in checks if not ok]

    def is_ok(self, origin: str, destination: str, departure: str, price: int,
              back: tuple[str, str, str] | None = None, *, airline: str | None = None,
              stops: int = 0, refundable: bool = True, changeable: bool = True) -> bool:
        """Quy tắc duy nhất, dùng chung cho kiểm quyền và tiêu chí hoàn thành."""
        return not self.broken(origin, destination, departure, price, back,
                               airline=airline, stops=stops, refundable=refundable, changeable=changeable)


def normalise(key: str, value):
    """Trả (giá trị đã chuẩn hoá, None), hoặc (None, hint) nếu không đọc được."""
    if key not in KEYS:
        return None, f"Không có ràng buộc {key!r}. Chỉ dùng {', '.join(KEYS)}."
    raw = str(value).strip()
    if key in ("depart_before", "depart_after"):
        m = re.fullmatch(r"(\d{1,2}):(\d{2})", raw)
        if not m or int(m[1]) > 23 or int(m[2]) > 59:
            return None, f"{key} phải là giờ dạng HH:MM, ví dụ 09:00."
        return f"{int(m[1]):02d}:{m[2]}", None      # có số 0 ở đầu: Constraints.broken so sánh chuỗi
    if isinstance(value, float) and value.is_integer():
        raw = str(int(value))
    # Chữ số, có thể ngăn hàng nghìn ("2,000,000", "2.000.000"). Phần thập phân bị từ chối:
    # bỏ dấu "." của "2000000.0" sẽ thành 20.000.000.
    if not re.fullmatch(r"\d{1,3}([.,_]\d{3})+|\d+", raw) or (price := int(re.sub(r"\D", "", raw))) <= 0:
        return None, "max_price phải là số tiền VND dương, ví dụ 2000000."
    return price, None


def split_name(full_name: str) -> tuple[str, str] | None:
    """BR-12: bỏ dấu, in hoa, gộp khoảng trắng; từ đầu là họ, phần còn lại là tên đệm và tên."""
    text = full_name.replace("đ", "d").replace("Đ", "D")
    text = "".join(c for c in unicodedata.normalize("NFD", text) if unicodedata.category(c) != "Mn")
    words = re.sub(r"[^A-Z ]", "", text.upper()).split()
    return (words[0], " ".join(words[1:])) if len(words) >= 2 else None


def passenger_type(dob: Date, day: Date) -> str:
    """BR-10: loại khách theo tuổi tròn năm tại ngày bay, như PassengerRules.typeAt; backend vẫn kiểm lại."""
    age = day.year - dob.year - ((day.month, day.day) < (dob.month, dob.day))
    return "ADULT" if age >= 12 else "CHILD" if age >= 2 else "INFANT"


def _people(passengers: list[dict]) -> list[tuple]:
    """Tập hành khách không theo thứ tự: backend có thể sắp lại."""
    return sorted(tuple(p.get(k) for k in PAX_KEYS) for p in passengers)


def _bags(lines: list[tuple], passengers: list[dict]) -> list[tuple]:
    """Các cặp (passengerIndex, kg) của một chiều thành các cặp (hành khách, kg) không theo thứ tự.
    Chỉ số không trỏ tới hành khách nào thì hành khách là ()."""
    pax = lambda i: (tuple(passengers[i].get(k) for k in PAX_KEYS)
                     if isinstance(i, int) and 0 <= i < len(passengers) else ())
    return sorted((pax(i), kg) for i, kg in lines)


def _booking_code(code: str) -> str | None:
    """Mã đã chuẩn hoá, hoặc None nếu không đúng dạng: chặn mọi chuỗi lạ trước khi ghép vào đường dẫn API."""
    code = str(code).strip().upper()
    return code if BOOKING_CODE.fullmatch(code) else None


def _day(text) -> Date | None:
    """Ngày dạng YYYY-MM-DD, hoặc None nếu sai dạng hay không có thật."""
    try:
        return Date.fromisoformat(text) if re.fullmatch(r"\d{4}-\d{2}-\d{2}", str(text)) else None
    except ValueError:
        return None


def _journeys(item: dict) -> list[dict]:
    """Các chiều của một mục tìm chuyến, theo thứ tự đi rồi về."""
    return [item["outbound"], item["return"]] if "outbound" in item else [item]


def flights_url(c: Constraints | None) -> str:
    """Đường dẫn /flights kèm sẵn tham số tìm chuyến hiện tại để khách không phải nhập lại."""
    if c is None:
        return "/flights"
    q = (f"from={c.origin}&to={c.destination}&date={c.date}&adults={c.adults}"
         f"&children={c.children}&infants={c.infants}&cabin={c.cabin}")
    return f"/flights?{q}&returnDate={c.return_date}" if c.return_date else f"/flights?{q}"


def canonicalize_args(tool: str, args: dict) -> dict:
    """Chuẩn hoá tham số lời gọi tool để phát hiện lặp kể cả khi đổi hoa/thường, khoảng trắng hay giá sát nhau."""
    if not isinstance(args, dict):
        return {}

    def _norm_value(key: str | None, value):
        if isinstance(value, dict):
            return {k: _norm_value(k, v) for k, v in value.items() if v is not None}
        if isinstance(value, list):
            items = [_norm_value(None, item) for item in value]
            if tool == "read_policy" and key == "sections":
                return sorted(items, key=lambda x: json.dumps(x, sort_keys=True, ensure_ascii=False, default=str))
            return items
        if isinstance(value, str):
            text = " ".join(value.split())
            if key in _CLEARABLE_KEYS and text.upper() == "NONE":
                return "NONE"
            if key in _UPPER_KEYS:
                return text.upper()
            value = text
        if key in ("depart_before", "depart_after"):
            norm, hint = normalise(key, value)
            if hint is None:
                return norm
        elif key == "max_price":
            norm, hint = normalise("max_price", value)
            if hint is None:
                return ((norm + LOOP_PRICE_STEP // 2) // LOOP_PRICE_STEP) * LOOP_PRICE_STEP
        return value

    return {k: _norm_value(k, v) for k, v in args.items() if v is not None}


# =====================================================================
# HARNESS
# =====================================================================
class StopRun(Exception):
    """Ném ra để dừng lượt chat; lý do nằm ở Harness.stop_reason."""


# Một hành khách của propose_hold. Kiểu có trường để schema tool là object có properties (Gemini cần); không viết
# docstring vì nó lọt vào schema gửi cho model.
class PassengerArg(TypedDict):
    full_name: str
    gender: str         # MALE hoặc FEMALE
    date_of_birth: str  # YYYY-MM-DD


@dataclass
class Proposal:
    id: str
    body: dict      # BookingRequest dạng JSON, gửi nguyên khi khách duyệt (hoặc {"code": code} khi huỷ)
    total: int      # totalAmount của báo giá / đặt chỗ
    card: dict
    action: str = "hold"    # "hold" hoặc "cancel"
    created_at: float = field(default_factory=time.time)

    def is_expired(self, now: float | None = None) -> bool:
        return (now if now is not None else time.time()) - self.created_at > PROPOSAL_TTL_SECONDS


@dataclass
class Harness:
    # Giữ qua các lượt chat
    backend: Backend | None = None
    today: str = ""
    constraints: Constraints | None = None
    found: list[dict] = field(default_factory=list)     # hành trình rút gọn của lần tìm gần nhất
    proposal: Proposal | None = None                     # đề xuất duy nhất còn hiệu lực
    airports: dict[str, dict] | None = None              # cache GET /api/airports theo code
    airlines: dict[str, dict] | None = None              # cache GET /api/airlines theo code
    # cache GET /api/airlines/{code}/baggage-options theo hãng: các mức {id, weightKg, price}, kg tăng dần
    baggage_prices: dict[str, list[dict]] = field(default_factory=dict)
    # full_name -> (họ, tên) của hành khách cũ: họ nhiều chữ ("TON NU") thì split_name tách sai.
    known_names: dict[str, tuple[str, str]] = field(default_factory=dict)
    # Đặt lại mỗi lượt
    trace: list[dict] = field(default_factory=list)
    cards: list[dict] = field(default_factory=list)
    stop_reason: str | None = None
    model_calls: int = 0
    failed_steps: int = 0
    started_at: float = 0.0
    tokens_used: int = 0
    bad_citations: list[str] = field(default_factory=list)
    recent: deque = field(default_factory=lambda: deque(maxlen=LOOP_WINDOW))
    tool_call_counts: dict[str, int] = field(default_factory=dict)
    held_code: str | None = None                         # booking đọc lại không khớp (hold_mismatch)
    cancel_code: str | None = None                       # booking huỷ không thành công (cancel_failed)
    price_change: tuple[int, int | None] | None = None   # (giá đã duyệt, giá re-quote) khi lệch giá
    requote_error: str | None = None                     # chi tiết lỗi khi gọi lại /quote thất bại
    on_step: Callable[[dict], None] | None = None        # báo từng dòng trace cho trang (stream SSE)
    cancel_event: threading.Event | None = None          # cờ huỷ sớm lượt chat từ luồng ngoài
    # LangGraph chạy các tool call của cùng một AIMessage song song: mỗi lúc chỉ một tool được chạy.
    tool_lock: threading.Lock = field(default_factory=threading.Lock)

    def begin_turn(self, backend: Backend, today: str, on_step: Callable[[dict], None] | None = None,
                   cancel_event: threading.Event | None = None) -> None:
        self.backend, self.today = backend, today
        self.trace, self.cards, self.stop_reason, self.model_calls = [], [], None, 0
        self.failed_steps, self.started_at, self.tokens_used, self.bad_citations = 0, time.monotonic(), 0, []
        self.recent, self.held_code, self.cancel_code, self.on_step = deque(maxlen=LOOP_WINDOW), None, None, on_step
        self.tool_call_counts = {}
        self.price_change, self.requote_error, self.cancel_event = None, None, cancel_event

    @property
    def tools(self) -> list:
        return [self.set_constraints, self.search_flights, self.list_recent_passengers, self.propose_hold,
                self.list_my_bookings, self.get_booking, self.refund_quote, self.reschedule_options,
                self.propose_cancel, self.read_policy, self.airline_rules]

    # ---- các tool của model
    def set_constraints(self, origin: str | None = None, destination: str | None = None, date: str | None = None,
                        depart_before: str | None = None, depart_after: str | None = None,
                        max_price: int | str | None = None, adults: int | None = None, children: int | None = None,
                        infants: int | None = None, return_date: str | None = None, cabin: str | None = None,
                        airline: str | None = None, nonstop: bool | None = None, refundable: bool | None = None,
                        changeable: bool | None = None) -> dict:
        """Đặt hoặc cập nhật ràng buộc của chuyến cần tìm. Nếu đã có ràng buộc, có thể chỉ truyền các trường cần sửa;
        truyền "NONE" để xoá giới hạn depart_before, depart_after, max_price, return_date hoặc airline.
        origin, destination: mã IATA sân bay. date: ngày cất cánh YYYY-MM-DD. depart_before, depart_after: giờ cất cánh
        chiều đi chậm nhất / sớm nhất HH:MM. max_price: số tiền tối đa khách trả cho cả booking (VND). adults, children,
        infants: số khách theo tuổi tại ngày bay. return_date: ngày về YYYY-MM-DD nếu khứ hồi. cabin: ECONOMY,
        PREMIUM_ECONOMY, BUSINESS, FIRST. airline: mã IATA 2 ký tự hãng bay (VN, VJ, QH). nonstop: True nếu chỉ bay
        thẳng. refundable, changeable: True nếu cần gói hoàn/đổi được."""
        partial = origin is None or destination is None or date is None
        prev = self.constraints
        if prev is None and partial:
            return {"status": "invalid_param",
                    "hint": "Cần đủ sân bay đi (origin), sân bay đến (destination) và ngày đi (date)."}
        origin = origin if origin is not None else prev.origin
        destination = destination if destination is not None else prev.destination
        date = date if date is not None else prev.date

        def _clear(v) -> bool:
            return isinstance(v, str) and v.strip().upper() in ("", "NONE")

        try:
            counts = {
                "adults": int(adults if adults is not None else (prev.adults if prev else 1)),
                "children": int(children if children is not None else (prev.children if prev else 0)),
                "infants": int(infants if infants is not None else (prev.infants if prev else 0)),
            }
        except (TypeError, ValueError):
            counts = None
        if counts is None or counts["adults"] < 1 or min(counts.values()) < 0:
            return {"status": "invalid_param", "hint": "adults là số nguyên từ 1, children và infants từ 0."}
        limits = {}
        for key, value in (("depart_before", depart_before), ("depart_after", depart_after), ("max_price", max_price)):
            if _clear(value) or (key == "max_price" and value == 0):
                limits[key] = None
            elif value is not None:
                limits[key], hint = normalise(key, value)
                if hint:
                    return {"status": "invalid_param", "hint": hint}
            else:
                limits[key] = getattr(prev, key) if prev else None
        if self.airports is None:
            self.airports = {a["code"]: a for a in self.backend.get("/api/airports")}
        origin, destination = str(origin).strip().upper(), str(destination).strip().upper()
        if unknown := [c for c in (origin, destination) if c not in self.airports]:
            return {"status": "invalid_param",
                    "hint": f"Không có sân bay {', '.join(unknown)}. Các mã có: {', '.join(sorted(self.airports))}."}
        if self.airports[origin]["countryCode"] != self.airports[destination]["countryCode"]:
            self.stop("international")
            return {"status": "denied", "hint": "Trợ lý chưa hỗ trợ hành trình quốc tế."}
        if (day := _day(date)) is None or day.isoformat() < self.today:
            return {"status": "invalid_param", "hint": f"date phải là ngày YYYY-MM-DD từ hôm nay ({self.today})."}
        ret = None if _clear(return_date) else (
            return_date if return_date is not None else (prev.return_date if prev and partial else None)
        )
        if ret is not None and ((back := _day(ret)) is None or back < day):
            return {"status": "invalid_param",
                    "hint": f"return_date phải là ngày YYYY-MM-DD, không trước ngày đi {date}."}
        cab = str(cabin if cabin is not None else (prev.cabin if prev else "ECONOMY")).strip().upper()
        if cab not in CABINS:
            return {"status": "invalid_param", "hint": f"cabin phải thuộc {', '.join(CABINS)}."}
        air = None if _clear(airline) else (airline if airline is not None else (prev.airline if prev else None))
        if air is not None:
            if self.airlines is None:
                self.airlines = {a["code"]: a for a in self.backend.get("/api/airlines")}
            air = str(air).strip().upper()
            if air not in self.airlines:
                names = ", ".join(f"{c} ({a['name']})" for c, a in self.airlines.items())
                return {"status": "invalid_param", "hint": f"Không có hãng {air}. Các hãng có: {names}."}
        ns = bool(nonstop if nonstop is not None else (prev.nonstop if prev else False))
        ref = bool(refundable if refundable is not None else (prev.refundable if prev else False))
        chg = bool(changeable if changeable is not None else (prev.changeable if prev else False))
        self.constraints = c = Constraints(origin, destination, date, **limits, **counts, return_date=ret,
                                           cabin=cab, airline=air, nonstop=ns, refundable=ref, changeable=chg)
        self.found, self.proposal = [], None
        self.cards.append({"type": "constraints", "origin": c.origin, "destination": c.destination, "date": c.date,
                           "returnDate": c.return_date, "departBefore": c.depart_before, "departAfter": c.depart_after,
                           "maxPrice": c.max_price, "cabin": c.cabin, "airline": c.airline, "nonstop": c.nonstop,
                           "refundable": c.refundable, "changeable": c.changeable, **counts})
        return {"status": "ok", "constraints": c.to_prompt()}

    def _broken_for(self, o: dict, r: dict | None = None) -> list[str]:
        c = self.constraints
        if r is None:
            return c.broken(o["segments"][0]["from"], o["segments"][-1]["to"], o["depart"], o["price"],
                            airline=o["airline"], stops=o["stops"], refundable=o["refundable"],
                            changeable=o["changeable"])
        airline = o["airline"] if r["airline"] == o["airline"] else f"{o['airline']}+{r['airline']}"
        return c.broken(o["segments"][0]["from"], o["segments"][-1]["to"], o["depart"], o["price"] + r["price"],
                        back=(r["segments"][0]["from"], r["segments"][-1]["to"], r["depart"]),
                        airline=airline if c.airline is None or (o["airline"] == c.airline and r["airline"] == c.airline) else "MIX",
                        stops=max(o["stops"], r["stops"]),
                        refundable=o["refundable"] and r["refundable"],
                        changeable=o["changeable"] and r["changeable"])

    def search_flights(self) -> dict:
        """Tìm chuyến cho số khách và hạng ghế trong ràng buộc hiện tại; price là tổng cả booking.
        matching: tối đa 5 hành trình thoả mọi ràng buộc, rẻ nhất trước. nearest: tối đa 2 hành trình rẻ nhất chỉ vi
        phạm một ràng buộc. Khứ hồi: mỗi mục có outbound và return (mỗi chiều dạng như một hành trình một chiều), price
        là tổng hai chiều; chỉ ghép cặp chiều về cất cánh sau khi chiều đi hạ cánh."""
        c = self.constraints
        legs = self._legs(c.origin, c.destination, c.date)
        if c.return_date is None:
            self.found = [{**o, "broken": self._broken_for(o)} for o in legs]
        else:
            backs = self._legs(c.destination, c.origin, c.return_date)
            # BR-04: chiều về cất cánh sau khi chiều đi hạ cánh; chuỗi giờ có offset nên so bằng datetime
            self.found = [{"outbound": o, "return": r, "price": o["price"] + r["price"],
                           "broken": self._broken_for(o, r)}
                          for o in legs for r in backs
                          if datetime.fromisoformat(r["depart"]) > datetime.fromisoformat(o["segments"][-1]["arrive"])]
        matching = sorted((i for i in self.found if not i["broken"]), key=lambda i: i["price"])[:MATCHING]
        if not matching:
            self.stop("no_match")
        return {"status": "ok", "matching": matching, "nearest": self._nearest()}

    def _legs(self, origin: str, destination: str, day: str) -> list[dict]:
        """Một lần tìm chuyến cho một chiều: chọn gói rẻ nhất thoả yêu cầu hoàn/đổi, giữ danh sách fares để chọn gói khác."""
        c = self.constraints
        data = self.backend.get("/api/flights/search", {"from": origin, "to": destination, "date": day,
                                                        "adults": c.adults, "children": c.children,
                                                        "infants": c.infants, "cabin": c.cabin})
        legs = []
        for it in data["itineraries"]:
            if not it["fareOptions"]:
                continue
            segs = it["segments"]
            fares = [{"fare_family_id": f["fareFamilyId"], "fare": f["name"], "conditions": _conditions(f),
                      "price": f["totalPrice"], "seats_left": f["seatsLeft"],
                      "refundable": bool(f.get("refundable")), "changeable": bool(f.get("changeable"))}
                     for f in it["fareOptions"]]
            fare = next((f for f in fares
                         if (not c.refundable or f["refundable"]) and (not c.changeable or f["changeable"])),
                        fares[0])
            legs.append({
                "flight_ids": [s["flightId"] for s in segs],
                "airline": segs[0]["airline"]["code"],     # hãng của itinerary là hãng chặng đầu, như FlightApi
                "flights": "+".join(s["flightNumber"] for s in segs),
                "segments": [{"flightNumber": s["flightNumber"], "from": s["departure"]["airport"],
                              "to": s["arrival"]["airport"], "depart": s["departure"]["time"],
                              "arrive": s["arrival"]["time"]} for s in segs],
                "depart": segs[0]["departure"]["time"], "stops": it["stops"],
                "fare_family_id": fare["fare_family_id"], "fare": fare["fare"], "conditions": fare["conditions"],
                "price": fare["price"], "seats_left": fare["seats_left"],
                "refundable": fare["refundable"], "changeable": fare["changeable"], "fares": fares,
            })
        return legs

    def list_recent_passengers(self) -> dict:
        """Hành khách trong vài booking gần nhất của khách, không trùng nhau, mới nhất trước. Dùng khi
        khách muốn đặt cho mình hoặc cho người đã đặt trước đây; đọc tên ra và hỏi khách xác nhận trước khi
        propose_hold. Danh sách rỗng thì hỏi khách thông tin hành khách."""
        page = self.backend.get("/api/bookings", {"size": RECENT_BOOKINGS})
        passengers, sourced = [], []
        for summary in page["content"]:
            code = summary["code"]
            for p in self.backend.get(f"/api/bookings/{code}")["passengers"]:
                # Không trả số giấy tờ: model chỉ cần đủ tham số cho propose_hold.
                full_name = f"{p['lastName']} {p['firstName']}"
                item = {"full_name": full_name, "gender": p["gender"], "date_of_birth": p["dateOfBirth"]}
                if item not in passengers:
                    passengers.append(item)
                    self.known_names[full_name] = (p["lastName"], p["firstName"])
                    sourced.append({"fullName": full_name, "gender": p["gender"],
                                    "dateOfBirth": p["dateOfBirth"], "bookingCode": code})
        if sourced:
            self.cards.append({"type": "memory_used", "source": "recent_bookings", "passengers": sourced})
        return {"status": "ok", "passengers": passengers}

    def propose_hold(self, flight_ids: list[int], fare_family_id: int, passengers: list[PassengerArg],
                     return_flight_ids: list[int] | None = None, return_fare_family_id: int | None = None,
                     baggage_kg: int | None = None, return_baggage_kg: int | None = None,
                     voucher_code: str | None = None) -> dict:
        """Báo giá và đưa thẻ duyệt giữ chỗ cho khách. flight_ids, fare_family_id: lấy đúng từ một hành trình trong
        matching. Khứ hồi: return_flight_ids, return_fare_family_id lấy từ return của cùng mục trong matching.
        passengers: mỗi hành khách một mục, đủ số người lớn, trẻ em, em bé trong ràng buộc; full_name: họ tên đầy đủ,
        gender: MALE hoặc FEMALE, date_of_birth: YYYY-MM-DD. Loại khách do hệ thống tính từ ngày sinh.
        baggage_kg: số kg hành lý ký gửi mua thêm cho mỗi người lớn và trẻ em (mặc định áp cho cả hai chiều nếu khứ hồi);
        return_baggage_kg: số kg riêng cho chiều về nếu khách mua khác chiều đi (0 nếu chiều về không mua).
        voucher_code: mã giảm giá khách đưa; bỏ trống nếu khách không có mã, không tự bịa mã.
        Chỉ trả pending_approval: khách tự bấm Giữ chỗ trên thẻ."""
        c = self.constraints
        # Model có thể gửi sai dạng (chuỗi JSON, object đơn): trả invalid_param để model tự sửa, không làm hỏng lượt chat.
        if not isinstance(passengers, list) or not passengers:
            return {"status": "invalid_param", "hint": "passengers là danh sách, ít nhất một hành khách."}
        built = []
        for i, p in enumerate(passengers, 1):
            bad = lambda hint: {"status": "invalid_param", "hint": f"Hành khách {i}: {hint}"}
            if not isinstance(p, dict):
                return bad("phải là object có full_name, gender, date_of_birth.")
            if p.get("gender") not in ("MALE", "FEMALE"):
                return bad("gender phải là MALE hoặc FEMALE.")
            full_name = str(p.get("full_name", ""))
            if (name := self.known_names.get(full_name) or split_name(full_name)) is None:
                return bad("cần đủ họ và tên, ví dụ Nguyễn Văn An.")
            try:
                dob = Date.fromisoformat(str(p.get("date_of_birth")))
            except ValueError:
                dob = None
            if dob is None or dob > Date.fromisoformat(c.date):
                return bad(f"date_of_birth phải là ngày YYYY-MM-DD, không sau ngày bay {c.date}.")
            built.append({"type": passenger_type(dob, Date.fromisoformat(c.date)), "lastName": name[0],
                          "firstName": name[1], "gender": p["gender"], "dateOfBirth": dob.isoformat()})
        counts = [sum(p["type"] == t for p in built) for t in ("ADULT", "CHILD", "INFANT")]
        if counts != [c.adults, c.children, c.infants]:
            return {"status": "invalid_param",
                    "hint": f"Theo ngày sinh có {counts[0]} người lớn, {counts[1]} trẻ em, {counts[2]} em bé, khác "
                            f"ràng buộc ({c.counts}). Gọi set_constraints với đúng số khách rồi search_flights lại, "
                            "hoặc hỏi lại ngày sinh."}
        me = self.backend.get("/api/me")
        it = self._found(flight_ids, fare_family_id, return_flight_ids, return_fare_family_id)
        if c.return_date is None and return_baggage_kg is not None:
            return {"status": "invalid_param", "hint": "Một chiều: không truyền return_baggage_kg."}
        # Bảng giá hành lý của hãng chặng đầu mỗi chiều: backend so mức hành lý với hãng của itinerary.
        prices = {d: self._baggage(j["airline"]) for d, j in zip(DIRECTIONS, _journeys(it))}
        on_sale = sorted(set.intersection(*({o["weightKg"] for o in p} for p in prices.values())))
        try:
            kg = int(baggage_kg or 0)       # None và 0 là không mua
            kg_ret = kg if return_baggage_kg is None else int(return_baggage_kg or 0)
        except (TypeError, ValueError):
            kg = kg_ret = -1
        if return_baggage_kg is None:
            if kg < 0 or (kg and kg not in on_sale):
                return {"status": "invalid_param",
                        "hint": f"baggage_kg phải là một trong các mức {', '.join(map(str, on_sale))} kg, hoặc bỏ trống."
                        if on_sale else "Hành trình này không có mức hành lý ký gửi nào bán cho mọi chiều: bỏ trống "
                                        "baggage_kg."}
            kg_by_dir = {d: kg for d in prices}
        else:
            kg_by_dir = {"OUTBOUND": kg, "RETURN": kg_ret}
            for d, k_val in kg_by_dir.items():
                sold_d = sorted({o["weightKg"] for o in prices[d]})
                if k_val < 0 or (k_val and k_val not in sold_d):
                    return {"status": "invalid_param",
                            "hint": f"Hành lý chiều {d} phải thuộc {', '.join(map(str, sold_d))} kg, hoặc 0."}
        any_bag = any(kg_by_dir.values())
        body = {"journeys": [{"direction": d, "flightIds": j["flight_ids"], "fareFamilyId": j["fare_family_id"]}
                             for d, j in zip(DIRECTIONS, _journeys(it))],
                "passengers": built,
                # BR-22: em bé không mua hành lý
                "baggage": [{"passengerIndex": i, "direction": d, "baggageOptionId": o["id"]}
                            for d, p in prices.items() for o in p if kg_by_dir[d] and o["weightKg"] == kg_by_dir[d]
                            for i, x in enumerate(built) if x["type"] != "INFANT"],
                "contact": {"name": me["fullName"], "email": me["email"], "phone": me["phone"]},
                # như VoucherApi.check: booking đọc lại trả mã đã chuẩn hoá, is_done so khớp chính xác
                "voucherCode": str(voucher_code or "").strip().upper() or None}
        quote = self.backend.post("/api/bookings/quote", body)
        total = quote["totalAmount"]
        if self.constraints.max_price is not None and total > self.constraints.max_price:
            drop = " Hỏi khách bỏ hành lý hay nới giá tối đa." if any_bag else ""
            return {"status": "denied",
                    "hint": f"Báo giá {_vnd(total)} đ vượt giá tối đa.{drop} {self.constraints.to_prompt()}"}
        pid = uuid4().hex
        count = sum(x["type"] != "INFANT" for x in built)
        code = body["voucherCode"]
        card = {"type": "proposal", "proposalId": pid,
                "journeys": [{"direction": d, "segments": j["segments"], "fare": j["fare"], "fares": q["passengerFares"],
                              "baggage": {"weightKg": kg_by_dir[d], "count": count, "total": q["baggageTotal"]}
                              if kg_by_dir[d] else None}
                             for d, j, q in zip(DIRECTIONS, _journeys(it), quote["journeys"])],
                "passengers": built, "contact": body["contact"],
                "discount": {"code": code, "amount": quote["discountTotal"]} if code else None, "totalAmount": total}
        self.proposal = Proposal(pid, body, total, card)
        self.cards.append(card)
        result = {"status": "pending_approval", "total": total}
        if not any_bag and on_sale:      # chỉ mời mức mua được: mọi chiều đều bán
            result["baggage_options"] = {d: [f"{o['weightKg']} kg: {_money(o['price'])}" for o in p
                                             if o["weightKg"] in on_sale] for d, p in prices.items()}
        return result

    # ---- tra cứu: chỉ GET, mỗi tool một request; giờ và tiền định dạng sẵn để model chép nguyên văn
    def list_my_bookings(self) -> dict:
        """Các booking gần nhất của khách, mới nhất trước: mã, trạng thái, tổng tiền, chặng, hạn giữ chỗ (chỉ khi
        đang chờ thanh toán). Dùng khi khách hỏi về booking mà không nói mã."""
        page = self.backend.get("/api/bookings", {"size": MY_BOOKINGS})
        out = []
        for b in page["content"]:
            item = {"code": b["code"], "state": STATES.get(b["status"], b["status"]), "total": _money(b["totalAmount"]),
                    "routes": [f"{r['departureAirport']} → {r['arrivalAirport']} {_when(r['departureTime'])}"
                               for r in b["routes"]]}
            if b["status"] == "PENDING_PAYMENT":
                item["hold_expires_at"] = _when(b["holdExpiresAt"])
            out.append(item)
        return {"status": "ok", "bookings": out}

    def get_booking(self, code: str) -> dict:
        """Chi tiết một booking của khách theo mã 6 ký tự: trạng thái, tổng tiền, hạn giữ chỗ (chỉ khi đang chờ thanh
        toán), hành khách, từng chiều bay với điều kiện hoàn đổi của gói giá và trang để khách tự thao tác.
        refund_fee chỉ là phí theo gói; số tiền hoàn thật phải hỏi refund_quote."""
        if (code := _booking_code(code)) is None:
            return BAD_CODE
        b = self.backend.get(f"/api/bookings/{code}")
        info = {"code": code, "state": STATES.get(b["status"], b["status"]), "total": _money(b["totalAmount"])}
        if b["status"] == "PENDING_PAYMENT":
            info["hold_expires_at"] = _when(b["holdExpiresAt"])
        info["page"] = f"/bookings/{code}"
        info["passengers"] = [f"{p['lastName']} {p['firstName']}" for p in b["passengers"]]
        info["journeys"] = [{
            "direction": j["direction"], "state": j["status"], "fare": j["fareFamilyName"],
            "refundable": j["refundable"], "refund_fee": _money(j["refundFee"]),
            "changeable": j["changeable"], "change_fee": _money(j["changeFee"]),
            "flights": [f"{s['flightNumber']} {s['departureAirport']} {_when(s['departureTime'])} → "
                        f"{s['arrivalAirport']} {_when(s['arrivalTime'])}" for s in j["segments"]],
            "refund_page": f"/bookings/{code}/refund/{j['direction'].lower()}",
            "reschedule_page": f"/bookings/{code}/reschedule/{j['direction'].lower()}",
        } for j in b["journeys"]]
        return {"status": "ok", "booking": info}

    def refund_quote(self, code: str, direction: str) -> dict:
        """Số tiền khách được hoàn nếu hoàn một chiều của booking, đã trừ phí và xét hạn hoàn. direction: OUTBOUND
        (chiều đi) hoặc RETURN (chiều về). Không hoàn được thì backend_error có lý do trong detail. Trợ lý không gửi
        yêu cầu hoàn: khách tự làm ở page."""
        if (code := _booking_code(code)) is None:
            return BAD_CODE
        direction = str(direction).strip().upper()
        if direction not in ("OUTBOUND", "RETURN"):
            return {"status": "invalid_param", "hint": "direction phải là OUTBOUND (chiều đi) hoặc RETURN (chiều về)."}
        q = self.backend.get(f"/api/bookings/{code}/journeys/{direction}/refund-quote")
        return {"status": "ok", "journey_value": _money(q["journeyValue"]), "fee": _money(q["fee"]),
                "refund_amount": _money(q["refundAmount"]), "page": f"/bookings/{code}/refund/{direction.lower()}"}

    def reschedule_options(self, code: str, direction: str, date: str) -> dict:
        """Các chuyến thay thế và số tiền phải trả thêm (amount_due, đã gồm phí đổi và chênh lệch giá vé) khi đổi một
        chiều của booking sang ngày mới YYYY-MM-DD. direction: OUTBOUND hoặc RETURN. Trợ lý không tự đổi chuyến: khách
        tự làm ở page."""
        if (code := _booking_code(code)) is None:
            return BAD_CODE
        direction = str(direction).strip().upper()
        if direction not in ("OUTBOUND", "RETURN"):
            return {"status": "invalid_param", "hint": "direction phải là OUTBOUND (chiều đi) hoặc RETURN (chiều về)."}
        if (day := _day(date)) is None or day.isoformat() < self.today:
            return {"status": "invalid_param", "hint": f"date phải là ngày YYYY-MM-DD từ hôm nay ({self.today})."}
        data = self.backend.get(f"/api/bookings/{code}/journeys/{direction}/reschedule-options", {"date": date})
        options = []
        for o in (data.get("options") or [])[:MATCHING]:
            segs = o["itinerary"]["segments"]
            q = o["quote"]
            options.append({
                "flights": "+".join(s["flightNumber"] for s in segs),
                "depart": _when(segs[0]["departure"]["time"]),
                "arrive": _when(segs[-1]["arrival"]["time"]),
                "change_fee": _money(q["changeFeeTotal"]),
                "amount_due": _money(q["amountDue"]),
            })
        return {"status": "ok", "options": options, "page": f"/bookings/{code}/reschedule/{direction.lower()}"}

    def propose_cancel(self, code: str) -> dict:
        """Tạo thẻ duyệt để khách xác nhận huỷ một đặt chỗ đang chờ thanh toán (PENDING_PAYMENT). Chỉ trả
        pending_approval: khách tự bấm Huỷ giữ chỗ trên thẻ."""
        if (code := _booking_code(code)) is None:
            return BAD_CODE
        b = self.backend.get(f"/api/bookings/{code}")
        if b["status"] != "PENDING_PAYMENT":
            state = STATES.get(b["status"], b["status"])
            return {"status": "denied",
                    "hint": f"Chỉ huỷ được đặt chỗ đang chờ thanh toán (trạng thái hiện tại: {state})."}
        pid = uuid4().hex
        routes = [f"{j['segments'][0]['departureAirport']} → {j['segments'][-1]['arrivalAirport']} "
                  f"{_when(j['segments'][0]['departureTime'])}"
                  for j in (b.get("journeys") or []) if j.get("segments")]
        card = {"type": "cancel_proposal", "proposalId": pid, "code": code, "routes": routes,
                "totalAmount": b["totalAmount"]}
        self.proposal = Proposal(pid, {"code": code}, b["totalAmount"], card, action="cancel")
        self.cards.append(card)
        return {"status": "pending_approval", "code": code}

    # ---- chính sách: chỉ GET, không cần ràng buộc chuyến bay
    def read_policy(self, sections: list[str]) -> dict:
        """Đọc tối đa 4 mục chính sách SkyLine theo mã mục trong mục lục chính sách của system prompt, ví dụ
        ["hoan-doi-hanh-ly#dieu-kien-chung"]. Mỗi mục trả về text và source: đường dẫn để trích dẫn trong câu trả
        lời."""
        all_sections = load_sections()
        unknown = [k for k in sections if k not in all_sections] if isinstance(sections, list) else []
        if not isinstance(sections, list) or not 1 <= len(sections) <= MAX_SECTIONS or unknown:
            hint = (f"sections là danh sách 1–{MAX_SECTIONS} mã mục trong mục lục chính sách, ví dụ "
                    '["hoan-doi-hanh-ly#dieu-kien-chung"].')
            return {"status": "invalid_param", "hint": hint + (f" Không có mục: {', '.join(map(str, unknown))}."
                                                               if unknown else "")}
        settings = self.backend.get("/api/settings/public")
        try:
            return {"status": "ok", "sections": [
                {"source": s.source, "document": s.document, "title": s.title, "text": fill(s.body, settings)}
                for s in (all_sections[k] for k in sections)]}
        except ValueError as e:     # backend thiếu tham số: không để model thấy {{...}}
            return {"status": "backend_error", "code": "INTERNAL_ERROR", "detail": str(e), "errors": []}

    def airline_rules(self, airline: str) -> dict:
        """Gói giá đang bán của một hãng (hạng ghế, hành lý kèm gói, phí hoàn và đổi) và giá mua thêm hành lý ký
        gửi mỗi khách mỗi chiều. airline: mã IATA 2 ký tự của hãng, ví dụ VN, VJ, QH."""
        if self.airlines is None:
            self.airlines = {a["code"]: a for a in self.backend.get("/api/airlines")}
        code = str(airline).strip().upper()
        if code not in self.airlines:
            names = ", ".join(f"{c} ({a['name']})" for c, a in self.airlines.items())
            return {"status": "invalid_param", "hint": f"airline là mã IATA 2 ký tự của hãng. Các hãng có: {names}."}
        fares = self.backend.get(f"/api/airlines/{code}/fare-families")
        return {"status": "ok", "airline": f"{code} ({self.airlines[code]['name']})",
                "fares": [{"name": f["name"], "cabin": CABINS.get(f["cabinClass"], f["cabinClass"]),
                           "conditions": _conditions(f)} for f in fares],
                "baggage": [f"{o['weightKg']} kg: {_money(o['price'])}" for o in self._baggage(code)]}

    def _baggage(self, airline: str) -> list[dict]:
        if airline not in self.baggage_prices:
            options = self.backend.get(f"/api/airlines/{airline}/baggage-options")
            self.baggage_prices[airline] = sorted(
                ({k: o[k] for k in ("id", "weightKg", "price")} for o in options), key=lambda o: o["weightKg"])
        return self.baggage_prices[airline]

    def _with_fare(self, leg: dict, fare_family_id: int) -> dict | None:
        fares = leg.get("fares") or []
        chosen = next((f for f in fares if f["fare_family_id"] == fare_family_id), None)
        if chosen is None:
            return leg if leg.get("fare_family_id") == fare_family_id else None
        return {**leg, "fare_family_id": chosen["fare_family_id"], "fare": chosen["fare"],
                "conditions": chosen["conditions"], "price": chosen["price"], "seats_left": chosen["seats_left"],
                "refundable": chosen["refundable"], "changeable": chosen["changeable"]}

    def _found(self, flight_ids, fare_family_id, return_flight_ids=None, return_fare_family_id=None) -> dict | None:
        """Mục của lần tìm gần nhất có đúng các chiều khách chọn: một chiều không được có tham số chiều về."""
        want_rt = return_flight_ids is not None or return_fare_family_id is not None
        for i in self.found:
            js = _journeys(i)
            if (len(js) == 2) != want_rt:
                continue
            if js[0]["flight_ids"] != flight_ids or (want_rt and js[1]["flight_ids"] != return_flight_ids):
                continue
            out = self._with_fare(js[0], fare_family_id)
            if out is None:
                continue
            if not want_rt:
                return {**out, "broken": self._broken_for(out)}
            ret = self._with_fare(js[1], return_fare_family_id)
            if ret is None:
                continue
            return {"outbound": out, "return": ret, "price": out["price"] + ret["price"],
                    "broken": self._broken_for(out, ret)}
        return None

    def _nearest(self) -> list[dict]:
        return sorted((i for i in self.found if len(i["broken"]) == 1), key=lambda i: i["price"])[:2]

    def found_summary(self) -> str:
        """Tóm tắt an toàn tối đa 5 hành trình phù hợp gần nhất cho system prompt (không chèn tên gói tự do)."""
        matching = sorted((i for i in self.found if not i["broken"]), key=lambda i: i["price"])[:MATCHING]
        if not matching:
            return ""
        lines = ["Kết quả tìm chuyến gần nhất (rẻ nhất trước):"]
        for m in matching:
            if "outbound" in m:
                o, r = m["outbound"], m["return"]
                lines.append(
                    f"- Đi {o['flights']} (flight_ids={o['flight_ids']}, fare_family_id={o['fare_family_id']}, "
                    f"{o['depart'][11:16]}) + Về {r['flights']} (flight_ids={r['flight_ids']}, "
                    f"fare_family_id={r['fare_family_id']}, {r['depart'][11:16]}), {_vnd(m['price'])} đ"
                )
            else:
                lines.append(
                    f"- {m['flights']} (flight_ids={m['flight_ids']}, fare_family_id={m['fare_family_id']}), "
                    f"cất cánh {m['depart'][11:16]}, {_vnd(m['price'])} đ"
                )
        return "\n".join(lines)

    def stop(self, reason: str) -> None:
        self.stop_reason = self.stop_reason or reason

    def cancelled(self) -> bool:
        """Khách đã yêu cầu dừng lượt xử lý hiện tại hay chưa."""
        return self.cancel_event is not None and self.cancel_event.is_set()

    def check_cancelled(self) -> None:
        """Nếu lượt đã bị huỷ thì ghi lý do (không ghi đè lý do cũ) và ném StopRun."""
        if self.cancelled():
            self.stop("cancelled")
            raise StopRun

    # ---- ngân sách: mọi lần gọi model đi qua đây
    def before_model(self) -> None:
        if self.stop_reason:
            raise StopRun
        self.check_cancelled()
        if self.started_at and (time.monotonic() - self.started_at) > TURN_TIMEOUT_SECONDS:
            self.stop("timeout")
            raise StopRun
        if self.model_calls >= BUDGET or self.tokens_used >= TOKEN_BUDGET:
            self.stop("budget")
            raise StopRun
        self.model_calls += 1

    # ---- 2. KIỂM QUYỀN: chạy TRƯỚC tool, dựa trên DỮ LIỆU ràng buộc
    def check_permission(self, tool: str, args: dict) -> str | None:
        """Trả None nếu được chạy, hoặc lý do bị chặn."""
        if tool not in {t.__name__ for t in self.tools}:
            return f"Không có tool {tool}."
        if tool in ("search_flights", "propose_hold") and self.constraints is None:
            return "Chưa có ràng buộc. Gọi set_constraints trước."
        if tool == "propose_hold":
            it = self._found(*(args.get(k) for k in ("flight_ids", "fare_family_id", "return_flight_ids",
                                                     "return_fare_family_id")))
            if it is None or it["broken"]:
                chosen = f"Hành trình {args.get('flight_ids')} với gói {args.get('fare_family_id')}"
                back = args.get("return_flight_ids") is not None or args.get("return_fare_family_id") is not None
                if back:
                    chosen += f", chiều về {args.get('return_flight_ids')} với gói {args.get('return_fare_family_id')}"
                if self.constraints.return_date:
                    trip = " Khứ hồi: return_flight_ids và return_fare_family_id lấy từ return của cùng mục trong matching."
                else:
                    trip = " Một chiều: không truyền return_flight_ids, return_fare_family_id." if back else ""
                return (f"{chosen} không có trong matching của lần tìm gần nhất.{trip} "
                        f"{self.constraints.to_prompt()}")
        return None

    # ---- phát hiện lặp: chuẩn hoá args + giới hạn theo loại tool
    def is_looping(self, tool: str, args: dict) -> bool:
        self.tool_call_counts[tool] = self.tool_call_counts.get(tool, 0) + 1
        limit = TOOL_CALL_LIMITS.get(tool, DEFAULT_TOOL_CALL_LIMIT)
        fp = (tool, json.dumps(canonicalize_args(tool, args), sort_keys=True, ensure_ascii=False, default=str))
        repeated = self.recent.count(fp) + 1 >= LOOP_REPEAT
        self.recent.append(fp)
        return self.tool_call_counts[tool] > limit or repeated

    # ---- mọi lời gọi tool đều đi qua đây
    def execute(self, tool: str, args: dict) -> dict:
        with self.tool_lock:
            return self._execute(tool, args)

    def _execute(self, tool: str, args: dict) -> dict:
        if self.cancelled():
            self.stop("cancelled")
            result = {"status": "denied", "hint": "Khách đã dừng lượt xử lý."}
        elif self.is_looping(tool, args):
            self.stop("loop")
            limit = TOOL_CALL_LIMITS.get(tool, DEFAULT_TOOL_CALL_LIMIT)
            if self.tool_call_counts.get(tool, 0) > limit:
                result = {"status": "denied",
                          "hint": f"Lặp: {tool} đã gọi vượt giới hạn {limit} lần trong một lượt."}
            else:
                result = {"status": "denied",
                          "hint": f"Lặp: {tool} với cùng tham số đã gọi {LOOP_REPEAT} lần."}
        elif reason := self.check_permission(tool, args):
            result = {"status": "denied", "hint": reason}
        else:
            try:
                result = {t.__name__: t for t in self.tools}[tool](**args)
            except TypeError as e:
                result = {"status": "invalid_param", "hint": f"{e}. Kiểm tra tên tham số của tool."}
            except BackendError as e:
                result = self.backend_error(e)
        self.trace.append({"tool": tool, "args": args, "status": result["status"]})
        if result["status"] in ("ok", "pending_approval"):
            self.failed_steps = 0
        else:
            self.failed_steps += 1
            if self.failed_steps >= STALL_LIMIT:
                self.stop("stall")
        if self.on_step:
            self.on_step(self.trace[-1])
        return result

    def backend_error(self, e: BackendError) -> dict:
        """401/403 và lỗi hộ chiếu dừng lượt chat; lỗi khác trả cho model tự sửa."""
        if e.status == 401:
            self.stop("unauthenticated")
        elif e.status == 403:
            self.stop("forbidden")
        elif e.code == "PASSENGER_RULES_VIOLATED" and any(
                err.get("field", "").endswith(("passportNumber", "passportExpiry")) for err in e.errors):
            self.stop("international")
        return {"status": "backend_error", "code": e.code, "detail": e.detail, "errors": e.errors}

    # ---- 3. "XONG" DO CODE QUYẾT ĐỊNH: đọc lại booking, không tin lời model
    def is_done(self, detail: dict, proposal: Proposal) -> bool:
        journeys = detail.get("journeys") or []
        # Từng chiều theo thứ tự: hướng, chuyến, gói giá và hành lý của từng hành khách phải đúng như thẻ đã duyệt
        got = [(j.get("direction"), [s["flightId"] for s in j.get("segments") or []], j.get("fareFamilyName"),
                _bags([(x.get("passengerIndex"), x.get("weightKg")) for x in j.get("baggage") or []],
                      detail.get("passengers") or []))
               for j in journeys]
        want = [(b["direction"], b["flightIds"], c["fare"],
                 _bags([(x["passengerIndex"], c["baggage"]["weightKg"]) for x in proposal.body["baggage"]
                        if x["direction"] == b["direction"]], proposal.body["passengers"]))
                for b, c in zip(proposal.body["journeys"], proposal.card["journeys"])]
        if got != want:
            return False
        out = journeys[0]["segments"]
        back = journeys[1]["segments"] if len(journeys) == 2 else None
        j0, j1 = journeys[0], (journeys[1] if len(journeys) == 2 else None)
        air0 = j0.get("airlineCode") or (self.constraints.airline if self.constraints else None)
        air1 = (j1.get("airlineCode") or air0) if j1 else air0
        airline = air0 if air1 == air0 else f"{air0}+{air1}"
        stops = max(len(out) - 1, (len(back) - 1) if back else 0)
        refundable = bool(j0.get("refundable", True)) and (bool(j1.get("refundable", True)) if j1 else True)
        changeable = bool(j0.get("changeable", True)) and (bool(j1.get("changeable", True)) if j1 else True)
        return (detail.get("status") == "PENDING_PAYMENT"
                and _people(detail.get("passengers") or []) == _people(proposal.body["passengers"])
                and detail.get("totalAmount") == proposal.total
                and detail.get("voucherCode") == proposal.body["voucherCode"]
                and self.constraints is not None
                and self.constraints.is_ok(out[0]["departureAirport"], out[-1]["arrivalAirport"],
                                           out[0]["departureTime"], detail["totalAmount"],
                                           back and (back[0]["departureAirport"], back[-1]["arrivalAirport"],
                                                     back[0]["departureTime"]),
                                           airline=airline, stops=stops,
                                           refundable=refundable, changeable=changeable))

    # ---- 4. BÀN GIAO: đủ để khách nắm tình hình trong 30 giây
    def handoff(self) -> dict:
        done = [self.constraints.to_prompt()] if self.constraints else []
        if self.cancel_code:
            done.append(f"Chưa huỷ được đặt chỗ {self.cancel_code}.")
        elif self.held_code:
            done.append(f"Đã tạo booking {self.held_code} nhưng đọc lại không khớp.")
        else:
            done.append("Chưa giữ chỗ, chưa trừ tiền.")
        last = self.trace[-1]["tool"] if self.trace else "-"
        c = self.constraints
        url = flights_url(c)
        retry = f"Bạn muốn thử lại hay tự đặt trên {url}?"
        if near := self._nearest():
            n = near[0]
            legs = ", về ".join(f"{j['flights']} lúc {_when(j['depart'])}" for j in _journeys(n))
            no_match = (f"Không có chuyến nào thoả mọi ràng buộc. Gần nhất là {legs}, {_vnd(n['price'])} đ. "
                        "Bạn muốn nới giờ bay hay giá tối đa?")
        elif c and c.return_date:
            no_match = (f"Không có cặp chuyến khứ hồi nào đi ngày {c.date}, về ngày {c.return_date}. "
                        "Bạn muốn đổi ngày không?")
        else:
            no_match = f"Không có chuyến nào ngày {c.date if c else '-'}. Bạn muốn đổi sang ngày khác không?"
        if self.price_change and self.price_change[1] is not None:
            old, new = self.price_change
            price_changed = (f"Giá vé đã thay đổi từ {_vnd(old)} đ sang {_vnd(new)} đ so với thẻ đã duyệt, "
                             f"nên hệ thống chưa giữ chỗ. Bạn nhắn mình báo giá lại hay tự đặt trên {url}?")
        else:
            price_changed = ("Giá vé đã thay đổi so với thẻ đã duyệt, nên hệ thống chưa giữ chỗ. "
                             f"Bạn nhắn mình báo giá lại hay tự đặt trên {url}?")
        requote_failed = (f"Không thể giữ chỗ theo thẻ đã duyệt vì kiểm tra lại giá thất bại "
                          f"({self.requote_error}). Bạn nhắn mình tìm lại hay tự đặt trên {url}?"
                          if self.requote_error
                          else "Không thể giữ chỗ theo thẻ đã duyệt vì kiểm tra lại giá thất bại. "
                               f"Bạn nhắn mình tìm lại hay tự đặt trên {url}?")
        questions = {
            "no_match": no_match,
            "budget": f"Trợ lý đã dùng hết {BUDGET} lần gọi mô hình cho lượt này. {retry}",
            "timeout": f"Lượt xử lý đã quá thời gian chờ ({int(TURN_TIMEOUT_SECONDS)} giây). {retry}",
            "loop": f"Trợ lý lặp lại {last} mà không tiến triển. {retry}",
            "stall": f"Trợ lý gặp lỗi liên tiếp qua {STALL_LIMIT} bước mà chưa xử lý được yêu cầu. {retry}",
            "infra": "Mô hình AI đang quá tải hoặc không phản hồi. Bạn thử lại sau ít phút nhé?",
            "unauthenticated": "Phiên đăng nhập đã hết hạn. Bạn đăng nhập lại rồi thử tiếp nhé?",
            "forbidden": "Trợ lý chỉ dùng cho tài khoản khách hàng. Bạn đăng nhập bằng tài khoản khách hàng nhé?",
            "international": "Hành trình quốc tế cần khai hộ chiếu, trợ lý chưa hỗ trợ. "
                             f"Bạn đặt chuyến này trên {url} nhé?",
            "price_changed": price_changed,
            "requote_failed": requote_failed,
            "hold_mismatch": f"Booking {self.held_code} đọc lại không khớp với thẻ đã duyệt. "
                             f"Bạn kiểm tra ở /bookings/{self.held_code} nhé?",
            "hold_uncertain": "Chưa xác định được kết quả giữ chỗ do lỗi kết nối hoặc hệ thống. "
                              "Bạn vui lòng kiểm tra danh sách đơn ở /bookings trước khi đặt lại nhé?",
            "cancel_failed": f"Không huỷ được đặt chỗ {self.cancel_code}. "
                             f"Bạn kiểm tra và tự huỷ ở /bookings/{self.cancel_code} nhé?",
            "cancelled": f"Bạn đã dừng lượt xử lý này. Bạn nhắn lại yêu cầu mới hay tự đặt trên {url}?",
        }
        return {"type": "handoff", "doneSoFar": done,
                "tried": [f"{t['tool']}({json.dumps(t['args'], ensure_ascii=False)}) → {t['status']}"
                          for t in self.trace],
                "question": questions.get(self.stop_reason, retry)}
