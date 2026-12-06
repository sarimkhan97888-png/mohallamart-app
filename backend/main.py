"""
MohallaMart backend v2 - FastAPI + asyncpg (Neon PostgreSQL)

ENV (sirf Render/Koyeb dashboard me, code/GitHub me kabhi nahi):
  DATABASE_URL                  Neon connection string
  JWT_SECRET                    lamba random string
  GOOGLE_CLIENT_ID              Google "Web client ID" (Google login verify karne ke liye)
  ADMIN_EMAILS                  admin ke Google email (comma se alag), jaise: me@gmail.com,partner@gmail.com
  FIREBASE_SERVICE_ACCOUNT_JSON (optional) push notification ke liye service-account JSON (poora text)

Start: uvicorn main:app --host 0.0.0.0 --port $PORT --proxy-headers --forwarded-allow-ips='*'
"""
import asyncio
import contextvars
import json
import math
import os
import re
import secrets
import smtplib
import ssl
import time
from collections import deque
from email.message import EmailMessage
from contextlib import asynccontextmanager
from pathlib import Path
from typing import List, Optional

import asyncpg
import httpx
import jwt
from fastapi import BackgroundTasks, Depends, FastAPI, Header, HTTPException, Query, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from google.auth.transport import requests as g_requests
from google.oauth2 import id_token as g_id_token
from google.oauth2 import service_account
from pydantic import BaseModel, ConfigDict, Field, field_validator
from starlette.concurrency import run_in_threadpool

DATABASE_URL = os.environ["DATABASE_URL"]
JWT_SECRET = os.environ["JWT_SECRET"]
GOOGLE_CLIENT_ID = os.environ.get("GOOGLE_CLIENT_ID", "").strip()
# Admin = ye Google emails. Owner ka email seedha code me (secret nahi hai), Render env ADMIN_EMAILS se aur emails jod sakte ho.
_BUILTIN_ADMINS = {"sarimkhan97888@gmail.com"}
ADMIN_EMAILS = _BUILTIN_ADMINS | {e.strip().lower() for e in os.environ.get("ADMIN_EMAILS", "").split(",") if e.strip()}
FIREBASE_SA = None
_raw_sa = os.environ.get("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip()
if _raw_sa:
    try:
        FIREBASE_SA = json.loads(_raw_sa)
    except Exception:
        print("WARNING: FIREBASE_SERVICE_ACCOUNT_JSON valid JSON nahi hai - push band rahega")

JWT_TTL = 60 * 60 * 24 * 60  # 60 din
MAX_IMG_BYTES = 150_000
MAX_IMGS_PER_USER = 40

# ---- email (optional). Render FREE par SMTP port band hota hai, isliye HTTPS wali Brevo API use hoti hai.
#   BREVO_API_KEY  Brevo (brevo.com, free 300 mail/din) -> SMTP & API -> API keys
#   MAIL_FROM      Brevo me verify kiya hua sender email (jaise tumhara gmail)
#   SUPPORT_EMAIL  support / admin mail yahan aati hai (default: owner ka gmail)
BREVO_API_KEY = os.environ.get("BREVO_API_KEY", "").strip()
MAIL_FROM = os.environ.get("MAIL_FROM", "").strip() or "sarimkhan97888@gmail.com"
SUPPORT_EMAIL = os.environ.get("SUPPORT_EMAIL", "").strip() or "sarimkhan97888@gmail.com"
# (sirf paid/VPS hosting ke liye) SMTP fallback
SMTP_USER = os.environ.get("SMTP_USER", "").strip()
SMTP_PASS = os.environ.get("SMTP_PASS", "").replace(" ", "").strip()
SMTP_HOST = os.environ.get("SMTP_HOST", "").strip() or "smtp.gmail.com"
try:
    SMTP_PORT = int(os.environ.get("SMTP_PORT", "") or 587)
except ValueError:
    SMTP_PORT = 587

PHONE_RE = re.compile(r"^[6-9]\d{9}$")
UPI_RE = re.compile(r"^[a-zA-Z0-9.\-_]{2,256}@[a-zA-Z]{2,64}$")
UTR_RE = re.compile(r"^\d{12}$")
BARCODE_RE = re.compile(r"^[0-9A-Za-z\-]{4,32}$")

# Render apne aap RENDER=true set karta hai. Wahan sirf HTTPS allow hai.
ENFORCE_HTTPS = bool(os.environ.get("RENDER"))
MAX_JSON_REQ = 100_000
MAX_UPLOAD_REQ = MAX_IMG_BYTES + 10_000

# ------------------------------------------------------------------ bhasha (English / Hindi)
_lang_ctx: contextvars.ContextVar = contextvars.ContextVar("lang", default="en")

M = {
 "login_required": ("Login required", "लॉगिन करना ज़रूरी है"),
 "session_expired": ("Your session has expired. Please log in again.", "आपका सेशन समाप्त हो गया है। कृपया फिर से लॉगिन करें।"),
 "no_store_request": ("You haven't sent a shop request yet.", "आपने अभी दुकान का अनुरोध नहीं भेजा है।"),
 "store_not_approved": ("Your shop is not approved yet.", "आपकी दुकान अभी मंज़ूर नहीं हुई है।"),
 "not_admin": ("Admin access only", "केवल एडमिन के लिए"),
 "bad_phone": ("Enter a valid 10-digit mobile number", "सही 10 अंकों का मोबाइल नंबर डालें"),
 "bad_upi": ("Invalid UPI ID (example: name@upi)", "UPI आईडी गलत है (उदाहरण: name@upi)"),
 "bad_utr": ("UTR must be exactly 12 digits", "UTR ठीक 12 अंकों का होना चाहिए"),
 "google_not_configured": ("GOOGLE_CLIENT_ID is not set on the server", "सर्वर पर GOOGLE_CLIENT_ID सेट नहीं है"),
 "google_failed": ("Google login could not be verified. Please try again.", "Google लॉगिन सत्यापित नहीं हो सका। कृपया फिर कोशिश करें।"),
 "google_unverified": ("Google email is not verified", "Google ईमेल सत्यापित नहीं है"),
 "user_not_found": ("User not found", "उपयोगकर्ता नहीं मिला"),
 "photo_empty": ("The photo is empty", "फ़ोटो खाली है"),
 "photo_big": ("The photo is too large (max 150 KB)", "फ़ोटो बहुत बड़ी है (अधिकतम 150 KB)"),
 "photo_type": ("Only JPEG/PNG photos are allowed", "केवल JPEG/PNG फ़ोटो मान्य हैं"),
 "photo_limit": ("Photo upload limit reached", "फ़ोटो अपलोड की सीमा पूरी हो गई"),
 "photo_missing": ("Photo not found", "फ़ोटो नहीं मिली"),
 "request_exists": ("You already have a request ({status})", "आपका अनुरोध पहले से मौजूद है ({status})"),
 "nothing_changed": ("Nothing to update", "कुछ बदला नहीं गया"),
 "need_payment": ("Keep at least one payment option on (Cash or UPI QR)", "कम से कम एक भुगतान विकल्प चालू रखें (कैश या UPI QR)"),
 "need_upi": ("Enter your UPI ID before turning on UPI QR", "UPI QR चालू करने से पहले UPI आईडी डालें"),
 "need_payment_open": ("Complete the payment options before going online", "ऑनलाइन होने से पहले भुगतान विकल्प पूरे करें"),
 "profile_incomplete": ("Please complete your profile and location first", "पहले अपनी प्रोफ़ाइल और लोकेशन पूरी करें"),
 "store_not_found": ("Shop not found", "दुकान नहीं मिली"),
 "own_store_order": ("You can't order from your own shop", "आप अपनी ही दुकान से ऑर्डर नहीं कर सकते"),
 "shop_closed": ("This shop is closed right now.", "यह दुकान अभी बंद है।"),
 "no_cod": ("Cash on Delivery isn't available at this shop", "इस दुकान पर कैश ऑन डिलीवरी उपलब्ध नहीं है"),
 "no_upi_pay": ("UPI QR payment isn't available at this shop", "इस दुकान पर UPI QR भुगतान उपलब्ध नहीं है"),
 "too_far": ("This shop delivers only up to {max} km. You are {dist} km away.", "यह दुकान केवल {max} किमी तक डिलीवरी करती है। आप {dist} किमी दूर हैं।"),
 "out_of_stock_items": ("These items are out of stock now: {items}", "ये सामान अभी खत्म हैं: {items}"),
 "min_order": ("Minimum order is ₹{min}. Add items worth ₹{more} more.", "न्यूनतम ऑर्डर ₹{min} का है। ₹{more} का और सामान जोड़ें।"),
 "order_not_found": ("Order not found", "ऑर्डर नहीं मिला"),
 "order_status_changed": ("The order is now '{status}'. Please refresh.", "ऑर्डर अब '{status}' है। कृपया रिफ्रेश करें।"),
 "bad_barcode": ("Invalid barcode", "बारकोड गलत है"),
 "product_not_found": ("Product not found", "प्रोडक्ट नहीं मिला"),
 "item_not_found": ("Item not found", "सामान नहीं मिला"),
 "approve_failed": ("This request can't be approved now (already approved or not found)", "यह अनुरोध अभी मंज़ूर नहीं हो सकता (पहले से मंज़ूर है या नहीं मिला)"),
 "too_many_requests": ("Too many requests. Please slow down.", "बहुत ज़्यादा अनुरोध। कृपया थोड़ा रुकें।"),
 "too_large": ("Request is too large", "अनुरोध बहुत बड़ा है"),
 "https_required": ("HTTPS is required", "HTTPS ज़रूरी है"),
 "invalid_field": ("Invalid value for '{field}'", "'{field}' का मान गलत है"),
 "support_cat": ("Choose a valid support topic", "सही विषय चुनें"),
 "support_limit": ("You have sent many messages today. Please wait for our reply.", "आपने आज बहुत संदेश भेज दिए हैं। कृपया हमारे जवाब का इंतज़ार करें।"),
 "support_not_found": ("Message not found", "संदेश नहीं मिला"),
 # ---- email (subject _s, body _b) ----
 "mail_approved_s": ("🎉 Your shop is approved - MohallaMart", "🎉 आपकी दुकान मंज़ूर हो गई - MohallaMart"),
 "mail_approved_b": ("Hello {owner},\n\nGood news! Your shop \"{shop}\" has been approved.\n\nOpen the MohallaMart app -> Profile -> \"Open My Shop Panel\" to add products, go online and receive orders.\n\nNeed help? Reply to this email or use Profile -> Support in the app.\n\n- Team MohallaMart",
                     "नमस्ते {owner},\n\nखुशखबरी! आपकी दुकान \"{shop}\" मंज़ूर हो गई है।\n\nMohallaMart ऐप खोलें -> प्रोफ़ाइल -> \"मेरी दुकान का पैनल खोलें\" पर जाकर प्रोडक्ट जोड़ें, ऑनलाइन हों और ऑर्डर पाएँ।\n\nमदद चाहिए? इस ईमेल का जवाब दें या ऐप में प्रोफ़ाइल -> सपोर्ट इस्तेमाल करें।\n\n- टीम MohallaMart"),
 "mail_rejected_s": ("Update on your shop request - MohallaMart", "आपके दुकान अनुरोध की जानकारी - MohallaMart"),
 "mail_rejected_b": ("Hello {owner},\n\nYour shop request \"{shop}\" could not be approved.\nReason: {reason}\n\nYou can fix this and send the request again from the app (Profile -> Request again).\n\n- Team MohallaMart",
                     "नमस्ते {owner},\n\nआपकी दुकान \"{shop}\" का अनुरोध मंज़ूर नहीं हो सका।\nकारण: {reason}\n\nआप इसे ठीक करके ऐप (प्रोफ़ाइल -> दोबारा अनुरोध करें) से फिर भेज सकते हैं।\n\n- टीम MohallaMart"),
 "admin_support_t": ("💬 New support message", "💬 नया सपोर्ट संदेश"),
 "admin_support_b": ("{who}: {text}", "{who}: {text}"),
 # ---- push notifications (title _t, body _b) ----
 "new_order_t": ("🛎️ New order received!", "🛎️ नया ऑर्डर आया है!"),
 "new_order_b": ("{code} • ₹{total} • {name}", "{code} • ₹{total} • {name}"),
 "order_cancelled_t": ("❌ Order cancelled", "❌ ऑर्डर रद्द हुआ"),
 "order_cancelled_b": ("The customer cancelled {code}.", "ग्राहक ने {code} रद्द कर दिया।"),
 "order_accepted_t": ("✅ Order accepted", "✅ ऑर्डर स्वीकार हुआ"),
 "order_accepted_b": ("{shop} accepted {code}.", "{shop} ने {code} स्वीकार कर लिया।"),
 "order_rejected_t": ("❌ Order cancelled", "❌ ऑर्डर रद्द हुआ"),
 "order_rejected_b": ("{shop}: {reason}. {code}", "{shop}: {reason}। {code}"),
 "order_out_t": ("🛵 Your order is on the way", "🛵 आपका ऑर्डर निकल गया है"),
 "order_out_b": ("{code} is coming to you.", "{code} आपके पास आ रहा है।"),
 "order_delivered_t": ("📦 Order delivered", "📦 ऑर्डर डिलीवर हो गया"),
 "order_delivered_b": ("{code} • ₹{total} • Thank you!", "{code} • ₹{total} • धन्यवाद!"),
 "store_approved_t": ("🎉 Your shop is approved!", "🎉 आपकी दुकान मंज़ूर हो गई!"),
 "store_approved_b": ("{shop} is ready to go live. Open the app → Profile → My Shop.", "{shop} अब लाइव होने के लिए तैयार है। ऐप खोलें → प्रोफ़ाइल → मेरी दुकान।"),
 "admin_new_store_t": ("🆕 New shop request", "🆕 नई दुकान का अनुरोध"),
 "admin_new_store_b": ("{shop} — {owner}", "{shop} — {owner}"),
 "store_rejected_t": ("❌ Shop request rejected", "❌ दुकान का अनुरोध अस्वीकार हुआ"),
 "store_rejected_b": ("{reason}", "{reason}"),
 # cancel / reject reason codes
 "r_OUT_OF_STOCK": ("Items out of stock", "सामान खत्म है"),
 "r_SHOP_CLOSING": ("Shop is closing", "दुकान बंद हो रही है"),
 "r_TOO_FAR": ("Too far away", "बहुत दूर है"),
 "r_CUSTOMER_CANCELLED": ("Cancelled by customer", "ग्राहक ने रद्द किया"),
}


def msg(key: str, lang: str = "en", **kw) -> str:
    en, hi = M[key]
    text = hi if lang == "hi" else en
    return text.format(**kw) if kw else text


def T(key: str, **kw) -> str:
    """Abhi chal rahe request ki bhasha (Accept-Language) me message."""
    return msg(key, _lang_ctx.get(), **kw)


def reason_text(code: str, lang: str) -> str:
    return msg("r_" + code, lang) if ("r_" + code) in M else code


# distance in km. {lat}/{lng} = point 1, {lat2}/{lng2} = point 2 (SQL expressions)
HAVERSINE = (
    "(6371 * acos(least(1, greatest(-1, "
    "cos(radians({lat})) * cos(radians({lat2})) * cos(radians({lng2}) - radians({lng})) "
    "+ sin(radians({lat})) * sin(radians({lat2}))))))"
)

USER_COLS = "id, name, email, phone, photo_url, area_name, landmark, full_address, latitude, longitude"
STORE_PUBLIC = (
    "id, shop_name, shop_photo_url, phone, address, famous_place, area_name, latitude, longitude, "
    "delivery_base_charge, delivery_step_km, delivery_step_charge, max_delivery_km, min_order_amount, "
    "cod_enabled, online_qr_enabled, is_open, status"
)


# ------------------------------------------------------------------ app / db
async def _init_conn(conn):
    await conn.set_type_codec("jsonb", encoder=json.dumps, decoder=json.loads, schema="pg_catalog")


HAS_TRGM = False   # pg_trgm mile to galat spelling wali search (pasat -> pasta) bhi chalti hai

SUPPORT_DDL = """
CREATE TABLE IF NOT EXISTS support_messages (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category    VARCHAR(10) NOT NULL CHECK (category IN ('ORDER','PAYMENT','OTHER')),
    order_code  VARCHAR(20),
    message     VARCHAR(1000) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','DONE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_support_user ON support_messages (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_status ON support_messages (status, created_at DESC);
"""


async def ensure_schema(p: asyncpg.Pool):
    """Naye tables apne aap bana deta hai, taaki Neon me schema.sql dobara na chalana pade."""
    global HAS_TRGM
    try:
        async with p.acquire() as c:
            await c.execute(SUPPORT_DDL)
    except Exception as e:  # noqa
        print("WARNING: support table nahi ban saki:", repr(e))
    try:
        async with p.acquire() as c:
            await c.execute("CREATE EXTENSION IF NOT EXISTS pg_trgm")
            HAS_TRGM = bool(await c.fetchval("SELECT 1 FROM pg_extension WHERE extname='pg_trgm'"))
    except Exception as e:  # noqa
        print("INFO: pg_trgm nahi mila, fuzzy search band:", repr(e))
        HAS_TRGM = False


@asynccontextmanager
async def lifespan(app: FastAPI):
    # statement_cache_size=0 => Neon pooled (pgbouncer) endpoint ke saath chalta hai
    app.state.pool = await asyncpg.create_pool(
        DATABASE_URL, min_size=1, max_size=5, statement_cache_size=0, init=_init_conn
    )
    await ensure_schema(app.state.pool)
    yield
    await app.state.pool.close()


app = FastAPI(title="MohallaMart API", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)
bearer = HTTPBearer(auto_error=False)


def pool() -> asyncpg.Pool:
    return app.state.pool


# ------------------------------------------------------------------ security middleware (pure ASGI)
SEC_HEADERS = [
    (b"strict-transport-security", b"max-age=31536000; includeSubDomains"),
    (b"x-content-type-options", b"nosniff"),
    (b"x-frame-options", b"DENY"),
    (b"referrer-policy", b"no-referrer"),
    (b"permissions-policy", b"camera=(), microphone=(), geolocation=()"),
]
RATE_RULES = [("/api/auth/", 20, 60), ("/api/upload", 20, 60), ("/api/support", 20, 60), ("/api/admin/", 120, 60)]
RATE_DEFAULT = (300, 60)
_hits: dict = {}


class _TooLarge(Exception):
    pass


def _rate_ok(ip: str, path: str) -> bool:
    limit, window = RATE_DEFAULT
    bucket = "all"
    for prefix, lim, win in RATE_RULES:
        if path.startswith(prefix):
            limit, window, bucket = lim, win, prefix
            break
    if len(_hits) > 20000:
        _hits.clear()
    q = _hits.setdefault(f"{ip}|{bucket}", deque())
    now = time.time()
    while q and now - q[0] > window:
        q.popleft()
    if len(q) >= limit:
        return False
    q.append(now)
    return True


class SecurityMiddleware:
    """HTTPS-only (Render par), rate limit, body size limit, security headers, request ki bhasha."""

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        hdrs = {k.decode("latin-1").lower(): v.decode("latin-1") for k, v in scope["headers"]}
        lang = "hi" if hdrs.get("accept-language", "").lower().startswith("hi") else "en"
        tok = _lang_ctx.set(lang)
        path = scope.get("path", "")
        started = False

        async def reply(status: int, key: str):
            body = json.dumps({"detail": msg(key, lang)}).encode()
            await send({"type": "http.response.start", "status": status,
                        "headers": [(b"content-type", b"application/json"), (b"content-length", str(len(body)).encode())] + SEC_HEADERS})
            await send({"type": "http.response.body", "body": body})

        try:
            if ENFORCE_HTTPS and hdrs.get("x-forwarded-proto", "https").split(",")[0].strip() != "https":
                return await reply(400, "https_required")
            if not _rate_ok(client_ip(hdrs, scope.get("client")), path):
                return await reply(429, "too_many_requests")
            limit = MAX_UPLOAD_REQ if path == "/api/upload" else MAX_JSON_REQ
            cl = hdrs.get("content-length", "")
            if cl.isdigit() and int(cl) > limit:
                return await reply(413, "too_large")
            total = 0

            async def limited_receive():
                nonlocal total
                m = await receive()
                if m["type"] == "http.request":
                    total += len(m.get("body", b""))
                    if total > limit:
                        raise _TooLarge()
                return m

            async def send_wrapper(message):
                nonlocal started
                if message["type"] == "http.response.start":
                    started = True
                    h = list(message.get("headers", [])) + SEC_HEADERS
                    if path.startswith("/api/"):
                        h.append((b"cache-control", b"no-store"))
                    message["headers"] = h
                await send(message)

            try:
                await self.app(scope, limited_receive, send_wrapper)
            except _TooLarge:
                if not started:
                    await reply(413, "too_large")
        finally:
            _lang_ctx.reset(tok)


app.add_middleware(SecurityMiddleware)


@app.exception_handler(RequestValidationError)
async def on_validation_error(request: Request, exc: RequestValidationError):
    errs = exc.errors()
    first = errs[0] if errs else {}
    m = str(first.get("msg", ""))
    if first.get("type") == "value_error" and m.startswith("Value error, "):
        detail = m[len("Value error, "):]     # humare apne (bhasha-wale) validator ka message
    else:
        loc = [str(x) for x in first.get("loc", []) if x not in ("body", "query", "path")]
        detail = T("invalid_field", field=".".join(loc) or "input")
    return JSONResponse({"detail": detail}, status_code=422)


@app.get("/")
async def root():
    return {"app": "MohallaMart", "ok": True}


@app.get("/health")
async def health():
    async with pool().acquire() as c:
        await c.fetchval("SELECT 1")
    return {"ok": True}


# ------------------------------------------------------------------ auth
def make_token(uid: int) -> str:
    return jwt.encode({"uid": uid, "iss": "mohallamart", "iat": int(time.time()), "exp": int(time.time()) + JWT_TTL}, JWT_SECRET, algorithm="HS256")


async def uid_dep(cred: HTTPAuthorizationCredentials = Depends(bearer)) -> int:
    if not cred:
        raise HTTPException(401, T("login_required"))
    try:
        return int(jwt.decode(cred.credentials, JWT_SECRET, algorithms=["HS256"], issuer="mohallamart", options={"require": ["exp", "iss"]})["uid"])
    except Exception:
        raise HTTPException(401, T("session_expired"))


async def store_any_dep(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        s = await c.fetchrow("SELECT * FROM stores WHERE user_id=$1", uid)
    if not s:
        raise HTTPException(404, T("no_store_request"))
    return s


async def owner_dep(s=Depends(store_any_dep)):
    if s["status"] != "APPROVED":
        raise HTTPException(403, T("store_not_approved"))
    return s


def client_ip(headers: dict, scope_client) -> str:
    xff = headers.get("x-forwarded-for", "")
    if xff:
        return xff.split(",")[0].strip()
    return scope_client[0] if scope_client else "?"


def is_admin_email(email: Optional[str]) -> bool:
    return bool(email) and email.lower() in ADMIN_EMAILS


async def admin_dep(uid: int = Depends(uid_dep)) -> int:
    """Admin = login kiya hua user jiska (Google-verified) email ADMIN_EMAILS me ho. Har admin call par server check karta hai."""
    async with pool().acquire() as c:
        email = await c.fetchval("SELECT email FROM users WHERE id=$1", uid)
    if not is_admin_email(email):
        raise HTTPException(403, T("not_admin"))
    return uid


# ------------------------------------------------------------------ helpers
def haversine_km(lat1, lng1, lat2, lng2) -> float:
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dl = math.radians(lng2 - lng1)
    a = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 6371 * 2 * math.asin(min(1, math.sqrt(a)))


def calc_charge(s, dist_km: float) -> int:
    """delivery = base + ceil(distance / step_km) * step_charge"""
    step = s["delivery_step_km"] or 1.0
    steps = math.ceil(round(dist_km / step, 6)) if dist_km > 0 else 0
    return int(s["delivery_base_charge"] + steps * s["delivery_step_charge"])


def store_dict(s) -> dict:
    d = dict(s)
    d.pop("user_id", None)
    return d


def profile_complete(u) -> bool:
    return bool(u["phone"]) and u["latitude"] is not None and u["longitude"] is not None


def payments_ok(cod: bool, online: bool, upi: Optional[str]) -> bool:
    return bool(cod or (online and upi))


# ------------------------------------------------------------------ push (FCM v1, data-only)
_fcm_creds = None


def _fcm_access_token() -> str:
    global _fcm_creds
    if _fcm_creds is None:
        _fcm_creds = service_account.Credentials.from_service_account_info(
            FIREBASE_SA, scopes=["https://www.googleapis.com/auth/firebase.messaging"]
        )
    if not _fcm_creds.valid:
        _fcm_creds.refresh(g_requests.Request())
    return _fcm_creds.token


async def push(user_id: int, mtype: str, key: str, order_id: Optional[int] = None, **kw):
    """Fire-and-forget. Message us user ki bhasha (users.lang) me banta hai. Kabhi exception nahi uthata."""
    if not FIREBASE_SA:
        return
    try:
        async with pool().acquire() as c:
            row = await c.fetchrow("SELECT fcm_token, lang FROM users WHERE id=$1", user_id)
        if not row or not row["fcm_token"]:
            return
        token, lang = row["fcm_token"], (row["lang"] or "en")
        if "reason_code" in kw:
            kw["reason"] = reason_text(kw.pop("reason_code"), lang)
        data = {"type": mtype, "title": msg(key + "_t", lang, **kw), "body": msg(key + "_b", lang, **kw)}
        if order_id is not None:
            data["order_id"] = order_id
        access = await run_in_threadpool(_fcm_access_token)
        url = f"https://fcm.googleapis.com/v1/projects/{FIREBASE_SA['project_id']}/messages:send"
        body = {"message": {"token": token, "data": {k: str(v) for k, v in data.items()},
                            "android": {"priority": "HIGH"}}}
        async with httpx.AsyncClient(timeout=10) as cl:
            r = await cl.post(url, headers={"Authorization": f"Bearer {access}"}, json=body)
        if r.status_code == 404 or "UNREGISTERED" in r.text:
            async with pool().acquire() as c:
                await c.execute("UPDATE users SET fcm_token=NULL WHERE id=$1 AND fcm_token=$2", user_id, token)
    except Exception as e:  # noqa
        print("push error:", repr(e))


async def notify_admins(shop: str, owner: str):
    """Naya dukaan-request aate hi saare admin ko push."""
    if not ADMIN_EMAILS or not FIREBASE_SA:
        return
    async with pool().acquire() as c:
        ids = await c.fetch("SELECT id FROM users WHERE lower(email) = ANY($1::text[])", list(ADMIN_EMAILS))
    for r in ids:
        await push(r["id"], "ADMIN_NEW_STORE", "admin_new_store", shop=shop, owner=owner)


# ------------------------------------------------------------------ email (fire-and-forget)
def _smtp_send(to: str, subject: str, body: str):
    m = EmailMessage()
    m["From"] = f"MohallaMart <{SMTP_USER}>"
    m["To"] = to
    m["Subject"] = subject
    m.set_content(body)
    ctx = ssl.create_default_context()
    if SMTP_PORT == 465:
        with smtplib.SMTP_SSL(SMTP_HOST, SMTP_PORT, context=ctx, timeout=15) as s:
            s.login(SMTP_USER, SMTP_PASS)
            s.send_message(m)
    else:
        with smtplib.SMTP(SMTP_HOST, SMTP_PORT, timeout=15) as s:
            s.starttls(context=ctx)
            s.login(SMTP_USER, SMTP_PASS)
            s.send_message(m)


async def send_email(to: Optional[str], subject: str, body: str, reply_to: Optional[str] = None):
    """Kabhi exception nahi uthata. Brevo key ho to HTTPS API, warna SMTP (agar SMTP_USER/PASS diye ho), warna chup."""
    if not to:
        return
    try:
        if BREVO_API_KEY:
            payload = {"sender": {"name": "MohallaMart", "email": MAIL_FROM}, "to": [{"email": to}],
                       "subject": subject, "textContent": body}
            if reply_to:
                payload["replyTo"] = {"email": reply_to}
            async with httpx.AsyncClient(timeout=15) as cl:
                r = await cl.post("https://api.brevo.com/v3/smtp/email", json=payload,
                                  headers={"api-key": BREVO_API_KEY, "accept": "application/json"})
            if r.status_code >= 300:
                print("email error (brevo):", r.status_code, r.text[:200])
        elif SMTP_USER and SMTP_PASS:
            await run_in_threadpool(_smtp_send, to, subject, body)
        else:
            print("INFO: email nahi bheja (BREVO_API_KEY ya SMTP_USER/SMTP_PASS set nahi)")
    except Exception as e:  # noqa
        print("email error:", repr(e))


async def notify_store_decision(user_id: int, shop: str, approved: bool, reason: Optional[str] = None):
    """Dukaan approve/reject hone par owner ke Gmail par mail (uski bhasha me). Push alag se jata hai."""
    try:
        async with pool().acquire() as c:
            u = await c.fetchrow("SELECT email, name, lang FROM users WHERE id=$1", user_id)
        if not u or not u["email"]:
            return
        lang = u["lang"] or "en"
        k = "mail_approved" if approved else "mail_rejected"
        owner = u["name"] or u["email"].split("@")[0]
        await send_email(u["email"], msg(k + "_s", lang), msg(k + "_b", lang, owner=owner, shop=shop, reason=reason or "-"))
    except Exception as e:  # noqa
        print("notify_store_decision error:", repr(e))


async def notify_support(row, who: str, email: Optional[str]):
    """Naya support message: DB me ho chuka hai; admin ko push + SUPPORT_EMAIL par mail."""
    try:
        cat = {"ORDER": "Order", "PAYMENT": "Payment", "OTHER": "Other"}.get(row["category"], row["category"])
        text = row["message"]
        body = (f"New support message #{row['id']}\n\nFrom: {who} <{email or '-'}>\nTopic: {cat}\n"
                f"Order: {row['order_code'] or '-'}\n\n{text}\n")
        await send_email(SUPPORT_EMAIL, f"[MohallaMart Support] {cat} - {who}", body, reply_to=email)
        if FIREBASE_SA and ADMIN_EMAILS:
            async with pool().acquire() as c:
                ids = await c.fetch("SELECT id FROM users WHERE lower(email) = ANY($1::text[])", list(ADMIN_EMAILS))
            for r in ids:
                await push(r["id"], "ADMIN_SUPPORT", "admin_support", who=who, text=text[:80])
    except Exception as e:  # noqa
        print("notify_support error:", repr(e))


# ------------------------------------------------------------------ smart search (related + galat spelling)
# Ek group = aapas me milte-julte saman. "pasta" likho to noodles/macaroni/maggi bhi dikhe (par pasta sabse upar).
RELATED_GROUPS = [
    {"pasta", "macaroni", "noodle", "noodles", "spaghetti", "vermicelli", "sevai", "semiya", "maggi", "yippee",
     "penne", "chowmein", "hakka", "पास्ता", "नूडल्स", "मैगी", "सेवई"},
    {"atta", "flour", "maida", "besan", "sooji", "suji", "rava", "wheat", "आटा", "मैदा", "बेसन", "सूजी"},
    {"rice", "chawal", "basmati", "poha", "चावल", "पोहा"},
    {"dal", "daal", "pulse", "pulses", "lentil", "toor", "moong", "masoor", "chana", "urad", "arhar", "rajma", "दाल", "चना", "राजमा"},
    {"oil", "tel", "ghee", "refined", "mustard", "sunflower", "soyabean", "soybean", "groundnut", "desi", "तेल", "घी", "सरसों"},
    {"biscuit", "biscuits", "cookie", "cookies", "cracker", "marie", "rusk", "बिस्कुट"},
    {"chips", "namkeen", "kurkure", "bhujia", "snack", "snacks", "wafer", "lays", "mixture", "sev", "नमकीन", "चिप्स"},
    {"tea", "chai", "patti", "coffee", "चाय", "कॉफ़ी", "कॉफी"},
    {"milk", "doodh", "curd", "dahi", "paneer", "cheese", "dairy", "lassi", "cream", "yogurt", "दूध", "दही", "पनीर"},
    {"soap", "sabun", "detergent", "surf", "washing", "dishwash", "cleaner", "vim", "साबुन", "सर्फ"},
    {"shampoo", "conditioner", "hair", "शैम्पू"},
    {"toothpaste", "colgate", "pepsodent", "toothbrush", "dental", "mouthwash", "टूथपेस्ट"},
    {"cold", "drink", "cola", "pepsi", "coke", "sprite", "fanta", "soda", "juice", "maaza", "frooti", "slice", "थम्स"},
    {"chocolate", "candy", "toffee", "kitkat", "munch", "eclairs", "sweet", "sweets", "चॉकलेट", "टॉफी"},
    {"sauce", "ketchup", "mayonnaise", "vinegar", "pickle", "achar", "jam", "सॉस", "अचार"},
    {"masala", "spice", "spices", "mirch", "haldi", "turmeric", "jeera", "dhania", "chilli", "garam", "मसाला", "मिर्च", "हल्दी", "जीरा"},
    {"sugar", "cheeni", "sakkar", "jaggery", "gud", "salt", "namak", "चीनी", "गुड़", "नमक"},
    {"bread", "pav", "bun", "toast", "cake", "ब्रेड", "पाव"},
    {"egg", "eggs", "anda", "अंडा"},
]


def _like_escape(s: str) -> str:
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")


def search_terms(q: str):
    """(seedhe shabd, related shabd). Dono lowercase."""
    q = re.sub(r"\s+", " ", q.strip().lower())[:60]
    tokens = [t for t in q.split(" ") if t]
    direct = {q, *tokens}
    related: set = set()
    for g in RELATED_GROUPS:
        for t in tokens:
            if len(t) < 3:
                continue
            if any(w == t or w.startswith(t) or (len(w) >= 4 and t.startswith(w)) for w in g):
                related |= g
                break
    related -= direct
    return sorted(direct), sorted(related)


def smart_search(q: Optional[str], name_sql: str, brand_sql: str, args: list):
    """-> (WHERE ka tukda, ORDER BY ke liye rank). args list me values jodta hai.
    rank: 0 = naam usi se shuru, 1 = naam/brand me wo shabd, 2 = related ya galat-spelling wala match."""
    if not q or not q.strip():
        return "TRUE", "0"
    direct, related = search_terms(q)
    starts = [_like_escape(d) + "%" for d in direct]
    contains = ["%" + _like_escape(d) + "%" for d in direct]
    allc = contains + ["%" + _like_escape(r) + "%" for r in related]
    args.extend([starts, contains, allc])
    n = len(args)
    s_i, c_i, a_i = n - 2, n - 1, n
    cond = (f"({name_sql} ILIKE ANY(${a_i}::text[]) OR COALESCE({brand_sql}, '') ILIKE ANY(${a_i}::text[])")
    rank = (f"(CASE WHEN {name_sql} ILIKE ANY(${s_i}::text[]) THEN 0 "
            f"WHEN {name_sql} ILIKE ANY(${c_i}::text[]) OR COALESCE({brand_sql}, '') ILIKE ANY(${c_i}::text[]) THEN 1 ELSE 2 END)")
    qq = re.sub(r"\s+", " ", q.strip().lower())[:60]
    if HAS_TRGM and len(qq) >= 4:
        args.append(qq)
        cond += f" OR word_similarity(${len(args)}::text, lower({name_sql})) >= 0.5"
    cond += ")"
    return cond, rank


# ------------------------------------------------------------------ models
def _phone(v: str) -> str:
    v = v.strip()
    if not PHONE_RE.match(v):
        raise ValueError(T("bad_phone"))
    return v


class Strict(BaseModel):
    """Request models: andar se extra/anjaan field aaye to reject (tamper protection)."""
    model_config = ConfigDict(extra="forbid")


class GoogleAuthIn(Strict):
    id_token: str
    fcm_token: Optional[str] = None


class ProfileIn(Strict):
    name: str = Field(min_length=2, max_length=80)
    phone: str
    area_name: Optional[str] = Field(default=None, max_length=80)
    landmark: Optional[str] = Field(default=None, max_length=150)
    full_address: Optional[str] = Field(default=None, max_length=400)
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    _p = field_validator("phone")(_phone)


class LangIn(Strict):
    lang: str = Field(pattern=r"^(en|hi)$")


class FcmIn(Strict):
    token: str = Field(min_length=10, max_length=4096)


class StoreApplyIn(Strict):
    shop_name: str = Field(min_length=2, max_length=100)
    phone: str
    shop_photo_url: str = Field(min_length=3, max_length=300)
    owner_photo_url: str = Field(min_length=3, max_length=300)
    address: str = Field(min_length=3, max_length=400)
    famous_place: Optional[str] = Field(default=None, max_length=120)
    area_name: Optional[str] = Field(default=None, max_length=80)
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    _p = field_validator("phone")(_phone)


class StoreUpdateIn(Strict):
    phone: Optional[str] = None
    upi_id: Optional[str] = None
    address: Optional[str] = Field(default=None, min_length=3, max_length=400)
    famous_place: Optional[str] = Field(default=None, max_length=120)
    area_name: Optional[str] = Field(default=None, max_length=80)
    latitude: Optional[float] = Field(default=None, ge=-90, le=90)
    longitude: Optional[float] = Field(default=None, ge=-180, le=180)
    delivery_base_charge: Optional[int] = Field(default=None, ge=0, le=500)
    delivery_step_km: Optional[float] = Field(default=None, ge=0.05, le=10)
    delivery_step_charge: Optional[int] = Field(default=None, ge=0, le=500)
    max_delivery_km: Optional[float] = Field(default=None, ge=0.5, le=15)
    min_order_amount: Optional[int] = Field(default=None, ge=0, le=5000)
    cod_enabled: Optional[bool] = None
    online_qr_enabled: Optional[bool] = None
    is_open: Optional[bool] = None

    @field_validator("phone")
    @classmethod
    def _ph(cls, v):
        return _phone(v) if v is not None else v

    @field_validator("upi_id")
    @classmethod
    def _upi(cls, v):
        if v is None:
            return v
        v = v.strip()
        if not UPI_RE.match(v):
            raise ValueError(T("bad_upi"))
        return v


def _img_ref(v: Optional[str]) -> Optional[str]:
    """Product photo sirf humare upload (/img/N) ya https link ho sakti hai."""
    if v is None or v == "":
        return None
    v = v.strip()
    if re.match(r"^/img/\d{1,12}$", v) or (v.startswith("https://") and len(v) <= 300):
        return v
    raise ValueError(T("invalid_field", field="image_url"))


class AddFromMasterIn(Strict):
    master_product_id: int
    custom_price: int = Field(ge=0, le=100000)
    mrp: Optional[int] = Field(default=None, ge=0, le=100000)
    image_url: Optional[str] = Field(default=None, max_length=300)    # catalog me photo nahi thi to dukaandaar ki lagayi photo
    _i = field_validator("image_url")(_img_ref)


class SupportIn(Strict):
    category: str = Field(pattern=r"^(ORDER|PAYMENT|OTHER)$")
    order_code: Optional[str] = Field(default=None, max_length=20)
    message: str = Field(min_length=5, max_length=1000)

    @field_validator("order_code")
    @classmethod
    def _oc(cls, v):
        v = (v or "").strip().upper()
        if not v:
            return None
        if not re.match(r"^#?ORD-\d{3,10}$", v):
            raise ValueError(T("invalid_field", field="order_code"))
        return v if v.startswith("#") else "#" + v

    @field_validator("message")
    @classmethod
    def _m(cls, v):
        return v.strip()


class NewProductIn(Strict):
    barcode: str = Field(min_length=4, max_length=32, pattern=r"^[0-9A-Za-z\-]+$")
    name: str = Field(min_length=2, max_length=150)
    brand: Optional[str] = Field(default=None, max_length=80)
    unit: str = Field(min_length=1, max_length=40)
    category: str = Field(default="Anya", max_length=40)
    mrp: int = Field(ge=0, le=100000)
    selling_price: int = Field(ge=0, le=100000)
    image_url: Optional[str] = Field(default=None, max_length=300)
    _i = field_validator("image_url")(_img_ref)


class InventoryPatchIn(Strict):
    custom_price: Optional[int] = Field(default=None, ge=0, le=100000)
    in_stock: Optional[bool] = None
    custom_name: Optional[str] = Field(default=None, max_length=150)


class CartItemIn(Strict):
    inventory_id: int
    qty: int = Field(ge=1, le=50)


class OrderIn(Strict):
    store_id: int
    items: List[CartItemIn] = Field(min_length=1, max_length=60)
    payment_pref: Optional[str] = Field(default=None, pattern=r"^(COD|UPI)$")


class CancelIn(Strict):
    reason: str = Field(default="CUSTOMER_CANCELLED", max_length=100)


class RejectIn(Strict):
    reason: str = Field(pattern=r"^(OUT_OF_STOCK|SHOP_CLOSING|TOO_FAR)$")


class DeliverIn(Strict):
    collected_via: str = Field(pattern=r"^(CASH|UPI)$")
    utr_number: Optional[str] = None

    @field_validator("utr_number")
    @classmethod
    def _utr(cls, v):
        if v in (None, ""):
            return None
        if not UTR_RE.match(v):
            raise ValueError(T("bad_utr"))
        return v


class AdminRejectIn(Strict):
    reason: str = Field(min_length=3, max_length=200)


# ------------------------------------------------------------------ Google login / me
def _verify_google(token: str) -> dict:
    return g_id_token.verify_oauth2_token(token, g_requests.Request(), GOOGLE_CLIENT_ID)


async def me_payload(c, uid: int) -> dict:
    u = await c.fetchrow(f"SELECT {USER_COLS} FROM users WHERE id=$1", uid)
    s = await c.fetchrow("SELECT * FROM stores WHERE user_id=$1", uid)
    return {"user": dict(u), "store": store_dict(s) if s else None, "is_admin": is_admin_email(u["email"])}


@app.post("/api/auth/google")
async def google_login(b: GoogleAuthIn):
    if not GOOGLE_CLIENT_ID:
        raise HTTPException(500, T("google_not_configured"))
    try:
        info = await run_in_threadpool(_verify_google, b.id_token)
    except Exception:
        raise HTTPException(401, T("google_failed"))
    if not info.get("email_verified", True):
        raise HTTPException(401, T("google_unverified"))
    async with pool().acquire() as c:
        row = await c.fetchrow(
            """INSERT INTO users (google_sub, email, name, photo_url, lang)
               VALUES ($1,$2,$3,$4,$5)
               ON CONFLICT (google_sub) DO UPDATE SET email=EXCLUDED.email, photo_url=EXCLUDED.photo_url, lang=EXCLUDED.lang
               RETURNING id""",
            info["sub"], info.get("email"), (info.get("name") or "")[:80] or None, info.get("picture"), _lang_ctx.get())
        uid = row["id"]
        if b.fcm_token:
            await c.execute("UPDATE users SET fcm_token=$2 WHERE id=$1", uid, b.fcm_token)
        payload = await me_payload(c, uid)
    return {"token": make_token(uid), **payload}


@app.get("/api/me")
async def get_me(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        return await me_payload(c, uid)


@app.put("/api/me/profile")
async def save_profile(b: ProfileIn, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        row = await c.fetchrow(
            f"""UPDATE users SET name=$2, phone=$3, area_name=$4, landmark=$5, full_address=$6,
                   latitude=$7, longitude=$8 WHERE id=$1 RETURNING {USER_COLS}""",
            uid, b.name.strip(), b.phone, (b.area_name or "").strip() or None,
            (b.landmark or "").strip() or None, (b.full_address or "").strip() or None, b.latitude, b.longitude)
    if not row:
        raise HTTPException(404, T("user_not_found"))
    return dict(row)


@app.put("/api/me/fcm")
async def save_fcm(b: FcmIn, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        # ek phone token ek hi account par (logout/login ke baad purane account ko push na jaye)
        await c.execute("UPDATE users SET fcm_token=NULL WHERE fcm_token=$1 AND id<>$2", b.token, uid)
        await c.execute("UPDATE users SET fcm_token=$2 WHERE id=$1", uid, b.token)
    return {"ok": True}


@app.put("/api/me/lang")
async def save_lang(b: LangIn, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        await c.execute("UPDATE users SET lang=$2 WHERE id=$1", uid, b.lang)
    return {"ok": True}


# ------------------------------------------------------------------ images
@app.post("/api/upload")
async def upload_image(request: Request, uid: int = Depends(uid_dep)):
    chunks, size = [], 0
    async for ch in request.stream():
        size += len(ch)
        if size > MAX_IMG_BYTES:
            raise HTTPException(413, T("photo_big"))
        chunks.append(ch)
    data = b"".join(chunks)
    if len(data) < 100:
        raise HTTPException(400, T("photo_empty"))
    if len(data) > MAX_IMG_BYTES:
        raise HTTPException(413, T("photo_big"))
    if data[:2] == b"\xff\xd8":
        mime = "image/jpeg"
    elif data[:8] == b"\x89PNG\r\n\x1a\n":
        mime = "image/png"
    else:
        raise HTTPException(400, T("photo_type"))
    async with pool().acquire() as c:
        n = await c.fetchval("SELECT COUNT(*) FROM images WHERE user_id=$1", uid)
        if n >= MAX_IMGS_PER_USER:
            raise HTTPException(429, T("photo_limit"))
        iid = await c.fetchval("INSERT INTO images (user_id, mime, data) VALUES ($1,$2,$3) RETURNING id", uid, mime, data)
    return {"url": f"/img/{iid}"}


@app.get("/img/{image_id}")
async def get_image(image_id: int):
    async with pool().acquire() as c:
        r = await c.fetchrow("SELECT mime, data FROM images WHERE id=$1", image_id)
    if not r:
        raise HTTPException(404, T("photo_missing"))
    return Response(content=bytes(r["data"]), media_type=r["mime"],
                    headers={"Cache-Control": "public, max-age=31536000, immutable"})


# ------------------------------------------------------------------ store application + profile
@app.post("/api/store/apply")
async def store_apply(b: StoreApplyIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        u = await c.fetchrow("SELECT id FROM users WHERE id=$1", uid)
        if not u:
            raise HTTPException(404, T("user_not_found"))
        cur = await c.fetchrow("SELECT status FROM stores WHERE user_id=$1", uid)
        if cur and cur["status"] in ("PENDING", "APPROVED"):
            raise HTTPException(409, T("request_exists", status=cur["status"]))
        vals = (b.shop_name.strip(), b.phone, b.shop_photo_url, b.owner_photo_url, b.address.strip(),
                (b.famous_place or "").strip() or None, (b.area_name or "").strip() or None, b.latitude, b.longitude)
        if cur:  # REJECTED -> dobara bhej rahe hain
            row = await c.fetchrow(
                """UPDATE stores SET shop_name=$2, phone=$3, shop_photo_url=$4, owner_photo_url=$5, address=$6,
                       famous_place=$7, area_name=$8, latitude=$9, longitude=$10,
                       status='PENDING', reject_reason=NULL, is_open=FALSE
                   WHERE user_id=$1 RETURNING *""", uid, *vals)
        else:
            row = await c.fetchrow(
                """INSERT INTO stores (user_id, shop_name, phone, shop_photo_url, owner_photo_url, address,
                       famous_place, area_name, latitude, longitude)
                   VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10) RETURNING *""", uid, *vals)
        owner = await c.fetchval("SELECT COALESCE(name, email) FROM users WHERE id=$1", uid)
    bg.add_task(notify_admins, row["shop_name"], owner or "")
    return store_dict(row)


@app.get("/api/store/me")
async def store_me(s=Depends(store_any_dep)):
    return store_dict(s)


@app.patch("/api/store/me")
async def store_update(b: StoreUpdateIn, s=Depends(owner_dep)):
    data = b.model_dump(exclude_none=True)
    if not data:
        raise HTTPException(400, T("nothing_changed"))
    cod = data.get("cod_enabled", s["cod_enabled"])
    online = data.get("online_qr_enabled", s["online_qr_enabled"])
    upi = data.get("upi_id", s["upi_id"])
    if not (cod or online):
        raise HTTPException(400, T("need_payment"))
    if online and not upi:
        raise HTTPException(400, T("need_upi"))
    if data.get("is_open") is True and not payments_ok(cod, online, upi):
        raise HTTPException(400, T("need_payment_open"))
    sets = ", ".join(f"{k}=${i + 2}" for i, k in enumerate(data))  # keys model se aati hain, user input se nahi
    async with pool().acquire() as c:
        row = await c.fetchrow(f"UPDATE stores SET {sets} WHERE id=$1 RETURNING *", s["id"], *data.values())
    return store_dict(row)


# ------------------------------------------------------------------ customer browsing
@app.get("/api/stores/nearby")
async def nearby_stores(lat: float = Query(ge=-90, le=90), lng: float = Query(ge=-180, le=180),
                        radius_km: float = Query(default=5.0, gt=0, le=15), uid: int = Depends(uid_dep)):
    dist = HAVERSINE.format(lat="$1::float8", lng="$2::float8", lat2="latitude", lng2="longitude")
    dlat = radius_km / 111.0
    dlng = radius_km / (111.0 * max(0.01, abs(math.cos(math.radians(lat)))))
    q = f"""
      SELECT * FROM (
        SELECT {STORE_PUBLIC}, {dist} AS distance_km
        FROM stores
        WHERE status='APPROVED'
          AND latitude  BETWEEN $1::float8 - $3::float8 AND $1::float8 + $3::float8
          AND longitude BETWEEN $2::float8 - $4::float8 AND $2::float8 + $4::float8
      ) s
      WHERE distance_km <= $5::float8
      ORDER BY is_open DESC, distance_km ASC
      LIMIT 50"""
    async with pool().acquire() as c:
        rows = await c.fetch(q, lat, lng, dlat, dlng, radius_km)
    out = []
    for r in rows:
        d = dict(r)
        d["distance_km"] = round(d["distance_km"], 2)
        d["delivery_charge"] = calc_charge(d, d["distance_km"])
        d["deliverable"] = d["distance_km"] <= d["max_delivery_km"]
        out.append(d)
    return out


@app.get("/api/products/nearby")
async def nearby_products(lat: float = Query(ge=-90, le=90), lng: float = Query(ge=-180, le=180),
                          q: Optional[str] = None, category: Optional[str] = None,
                          radius_km: float = Query(default=5.0, gt=0, le=15), uid: int = Depends(uid_dep)):
    """Home feed: har product ek baar, sabse paas ki OPEN dukaan se (jo deliver kar sake)."""
    dist = HAVERSINE.format(lat="$1::float8", lng="$2::float8", lat2="s.latitude", lng2="s.longitude")
    dlat = radius_km / 111.0
    dlng = radius_km / (111.0 * max(0.01, abs(math.cos(math.radians(lat)))))
    args: list = [lat, lng, dlat, dlng, radius_km]
    extra = ""
    cond, rank = smart_search(q, "COALESCE(i.custom_name, m.name)", "m.brand", args)
    extra += f" AND {cond}"
    if category:
        args.append(category)
        extra += f" AND m.category = ${len(args)}"
    sql = f"""
      SELECT * FROM (
        SELECT DISTINCT ON (m.id)
               i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
               m.mrp, i.custom_price AS price, m.image_url, s.id AS store_id, s.shop_name,
               ROUND(({dist})::numeric, 2)::float8 AS distance_km, {rank} AS rank
        FROM store_inventory i
        JOIN master_products m ON m.id = i.master_product_id
        JOIN stores s ON s.id = i.store_id
        WHERE s.status='APPROVED' AND s.is_open AND i.in_stock
          AND s.latitude  BETWEEN $1::float8 - $3::float8 AND $1::float8 + $3::float8
          AND s.longitude BETWEEN $2::float8 - $4::float8 AND $2::float8 + $4::float8
          AND {dist} <= $5::float8
          AND {dist} <= s.max_delivery_km
          {extra}
        ORDER BY m.id, {dist} ASC
      ) t
      ORDER BY rank ASC, distance_km ASC, name ASC
      LIMIT 150"""
    async with pool().acquire() as c:
        rows = await c.fetch(sql, *args)
    out = []
    for r in rows:
        d = dict(r)
        d.pop("rank", None)
        out.append(d)
    return out


async def _user_loc(c, uid: int):
    u = await c.fetchrow("SELECT latitude, longitude FROM users WHERE id=$1", uid)
    if not u or u["latitude"] is None:
        raise HTTPException(400, T("profile_incomplete"))
    return u["latitude"], u["longitude"]


@app.get("/api/stores/{store_id}/catalog")
async def store_catalog(store_id: int, q: Optional[str] = None, category: Optional[str] = None,
                        uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        s = await c.fetchrow(f"SELECT {STORE_PUBLIC} FROM stores WHERE id=$1 AND status='APPROVED'", store_id)
        if not s:
            raise HTTPException(404, T("store_not_found"))
        ulat, ulng = await _user_loc(c, uid)
        conds, args = ["i.store_id=$1", "i.in_stock = TRUE"], [store_id]
        cond, rank = smart_search(q, "COALESCE(i.custom_name, m.name)", "m.brand", args)
        conds.append(cond)
        if category:
            args.append(category)
            conds.append(f"m.category = ${len(args)}")
        order = f"{rank}, name" if (q and q.strip()) else "m.category, name"
        rows = await c.fetch(
            f"""SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
                       m.mrp, i.custom_price AS price, m.image_url, i.store_id
                FROM store_inventory i JOIN master_products m ON m.id = i.master_product_id
                WHERE {' AND '.join(conds)} ORDER BY {order} LIMIT 300""", *args)
        cats = await c.fetch(
            """SELECT DISTINCT m.category FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
               WHERE i.store_id=$1 AND i.in_stock ORDER BY 1""", store_id)
    sd = dict(s)
    dist = round(haversine_km(ulat, ulng, s["latitude"], s["longitude"]), 2)
    sd.update(distance_km=dist, delivery_charge=calc_charge(sd, dist), deliverable=dist <= sd["max_delivery_km"])
    products = []
    for r in rows:
        d = dict(r)
        d["shop_name"] = s["shop_name"]
        d["distance_km"] = dist
        products.append(d)
    return {"store": sd, "categories": [r["category"] for r in cats], "products": products}


@app.get("/api/stores/{store_id}/quote")
async def store_quote(store_id: int, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        s = await c.fetchrow("SELECT * FROM stores WHERE id=$1 AND status='APPROVED'", store_id)
        if not s:
            raise HTTPException(404, T("store_not_found"))
        ulat, ulng = await _user_loc(c, uid)
    dist = round(haversine_km(ulat, ulng, s["latitude"], s["longitude"]), 2)
    return {"shop_name": s["shop_name"], "is_open": s["is_open"], "distance_km": dist,
            "delivery_charge": calc_charge(s, dist), "deliverable": dist <= s["max_delivery_km"],
            "max_delivery_km": s["max_delivery_km"], "min_order_amount": s["min_order_amount"],
            "cod_enabled": s["cod_enabled"], "online_qr_enabled": s["online_qr_enabled"]}


# ------------------------------------------------------------------ orders (customer)
@app.post("/api/orders")
async def place_order(o: OrderIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            u = await c.fetchrow("SELECT * FROM users WHERE id=$1", uid)
            if not u or not profile_complete(u):
                raise HTTPException(400, T("profile_incomplete"))
            s = await c.fetchrow("SELECT * FROM stores WHERE id=$1 AND status='APPROVED'", o.store_id)
            if not s:
                raise HTTPException(404, T("store_not_found"))
            if s["user_id"] == uid:
                raise HTTPException(400, T("own_store_order"))
            if not s["is_open"]:
                raise HTTPException(409, T("shop_closed"))
            if o.payment_pref == "COD" and not s["cod_enabled"]:
                raise HTTPException(400, T("no_cod"))
            if o.payment_pref == "UPI" and not s["online_qr_enabled"]:
                raise HTTPException(400, T("no_upi_pay"))
            dist = round(haversine_km(u["latitude"], u["longitude"], s["latitude"], s["longitude"]), 2)
            if dist > s["max_delivery_km"]:
                raise HTTPException(400, T("too_far", max=f"{s['max_delivery_km']:g}", dist=f"{dist:g}"))
            merged: dict = {}
            for it in o.items:
                merged[it.inventory_id] = merged.get(it.inventory_id, 0) + it.qty
            rows = await c.fetch(
                """SELECT i.id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.image_url,
                          i.custom_price AS price, i.in_stock
                   FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
                   WHERE i.store_id=$1 AND i.id = ANY($2::bigint[])""", o.store_id, list(merged.keys()))
            by_id = {r["id"]: r for r in rows}
            items, subtotal, bad = [], 0, []
            for inv_id, qty in merged.items():
                r = by_id.get(inv_id)
                if not r or not r["in_stock"]:
                    bad.append(r["name"] if r else f"item {inv_id}")
                    continue
                qty = min(qty, 50)
                line = r["price"] * qty
                subtotal += line
                items.append({"inventory_id": inv_id, "name": r["name"], "brand": r["brand"], "unit": r["unit"],
                              "price": r["price"], "qty": qty, "line_total": line, "image_url": r["image_url"]})
            if bad:
                raise HTTPException(409, T("out_of_stock_items", items=", ".join(bad)))
            if subtotal < s["min_order_amount"]:
                raise HTTPException(400, T("min_order", min=s['min_order_amount'], more=s['min_order_amount'] - subtotal))
            charge = calc_charge(s, dist)
            addr = (u["full_address"] or "").strip()
            extra = ", ".join(x for x in [u["landmark"], u["area_name"]] if x)
            address = (addr + (" | " + extra if extra else "")) if addr else (extra or "Location pin se")
            row = await c.fetchrow(
                """INSERT INTO orders (user_id, store_id, items_json, subtotal, delivery_charge, total_amount,
                       delivery_distance_km, payment_pref, customer_name, customer_phone, customer_address)
                   VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11) RETURNING *""",
                uid, o.store_id, items, subtotal, charge, subtotal + charge, dist, o.payment_pref,
                u["name"], u["phone"], address)
    bg.add_task(push, s["user_id"], "NEW_ORDER", "new_order", order_id=row["id"], code=row["order_code"], total=row["total_amount"], name=u["name"])
    return dict(row)


_ORDER_WITH_STORE = """SELECT o.*, s.shop_name, s.phone AS store_phone
                       FROM orders o JOIN stores s ON s.id=o.store_id"""


async def enrich_orders(c, rows: list) -> list:
    """Order ke saman me photo/brand na ho (purane order) to catalog se bhar do, taaki "kaun sa pasta" dikhe."""
    need = set()
    for r in rows:
        for it in (r.get("items_json") or []):
            if isinstance(it, dict) and it.get("inventory_id") and (not it.get("image_url") or not it.get("brand")):
                need.add(int(it["inventory_id"]))
    if not need:
        return rows
    info = await c.fetch(
        """SELECT i.id, m.image_url, m.brand FROM store_inventory i
           JOIN master_products m ON m.id=i.master_product_id WHERE i.id = ANY($1::bigint[])""", list(need))
    by = {r["id"]: r for r in info}
    for r in rows:
        for it in (r.get("items_json") or []):
            x = by.get(it.get("inventory_id")) if isinstance(it, dict) else None
            if x:
                if not it.get("image_url"):
                    it["image_url"] = x["image_url"]
                if not it.get("brand"):
                    it["brand"] = x["brand"]
    return rows


@app.get("/api/orders")
async def my_orders(uid: int = Depends(uid_dep), limit: int = Query(default=40, le=100)):
    async with pool().acquire() as c:
        rows = await c.fetch(f"{_ORDER_WITH_STORE} WHERE o.user_id=$1 ORDER BY o.created_at DESC LIMIT $2", uid, limit)
        return await enrich_orders(c, [dict(r) for r in rows])


@app.get("/api/orders/{order_id}")
async def my_order(order_id: int, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        row = await c.fetchrow(f"{_ORDER_WITH_STORE} WHERE o.id=$1 AND o.user_id=$2", order_id, uid)
        if not row:
            raise HTTPException(404, T("order_not_found"))
        return (await enrich_orders(c, [dict(row)]))[0]


async def transition(order_id: int, allowed: list, set_sql: str, args: list,
                     store_id: Optional[int] = None, user_id: Optional[int] = None) -> dict:
    """Atomic status change. Double-tap / race me 409 deta hai."""
    where = "id=$1 AND order_status = ANY($2::text[])"
    params: list = [order_id, allowed]
    if store_id is not None:
        params.append(store_id)
        where += f" AND store_id=${len(params)}"
    if user_id is not None:
        params.append(user_id)
        where += f" AND user_id=${len(params)}"
    base = len(params)
    for i in range(len(args), 0, -1):
        set_sql = set_sql.replace(f"$A{i}", f"${base + i}")
    async with pool().acquire() as c:
        row = await c.fetchrow(f"UPDATE orders SET {set_sql}, updated_at=now() WHERE {where} RETURNING *",
                               *params, *args)
        if not row:
            cur = await c.fetchval("SELECT order_status FROM orders WHERE id=$1", order_id)
            if cur is None:
                raise HTTPException(404, T("order_not_found"))
            raise HTTPException(409, T("order_status_changed", status=cur))
        return dict(row)


@app.post("/api/orders/{order_id}/cancel")
async def customer_cancel(order_id: int, b: CancelIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    row = await transition(order_id, ["PLACED", "ACCEPTED"], "order_status='CANCELLED', cancel_reason=$A1",
                           [b.reason], user_id=uid)
    async with pool().acquire() as c:
        owner = await c.fetchval("SELECT user_id FROM stores WHERE id=$1", row["store_id"])
    bg.add_task(push, owner, "ORDER_CANCELLED", "order_cancelled", order_id=row["id"], code=row["order_code"])
    return row


@app.get("/api/orders/{order_id}/reorder")
async def reorder(order_id: int, uid: int = Depends(uid_dep)):
    """Purane order ka saman, AAJ ke daam par. Jo khatam hai wo alag."""
    async with pool().acquire() as c:
        o = await c.fetchrow("SELECT store_id, items_json FROM orders WHERE id=$1 AND user_id=$2", order_id, uid)
        if not o:
            raise HTTPException(404, T("order_not_found"))
        s = await c.fetchrow("SELECT shop_name, is_open, status FROM stores WHERE id=$1", o["store_id"])
        ids = [it["inventory_id"] for it in o["items_json"]]
        rows = await c.fetch(
            """SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
                      m.mrp, i.custom_price AS price, m.image_url, i.store_id, i.in_stock
               FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
               WHERE i.store_id=$1 AND i.id = ANY($2::bigint[])""", o["store_id"], ids)
    cur = {r["inventory_id"]: dict(r) for r in rows}
    available, missing = [], []
    for it in o["items_json"]:
        r = cur.get(it["inventory_id"])
        if r and r["in_stock"]:
            r = dict(r)
            r.pop("in_stock", None)
            r["shop_name"] = s["shop_name"]
            r["qty"] = it["qty"]
            available.append(r)
        else:
            missing.append(it["name"])
    return {"store_open": bool(s["is_open"] and s["status"] == "APPROVED"), "available": available, "unavailable": missing}


# ------------------------------------------------------------------ barcode + inventory (store owner)
CATEGORY_HINTS = [
    ("Tel-Ghee", ("ghee", "cooking-oil", "edible-oil", "vegetable-oil", "mustard-oil", "oils-and-fats", "oil")),
    ("Chai-Coffee", ("tea", "coffee", "chai")),
    ("Doodh-Dairy", ("milk", "dairy", "cheese", "butter", "curd", "yogurt", "yoghurt", "paneer", "cream")),
    ("Cold Drink", ("beverage", "drink", "soda", "juice", "cola", "water", "squash")),
    ("Biscuit-Snacks", ("biscuit", "cookie", "snack", "chips", "crisps", "namkeen", "wafer", "cracker", "chocolate", "candy", "sweet", "confectionery", "noodle", "pasta")),
    ("Masale", ("spice", "masala", "condiment", "seasoning", "salt", "sauce", "pickle", "herb")),
    ("Atta-Dal-Chawal", ("flour", "atta", "rice", "pulse", "lentil", "dal", "cereal", "grain", "wheat", "legume", "sugar")),
    ("Sabun-Safai", ("soap", "detergent", "cleaning", "cleaner", "dishwash", "laundry", "household")),
    ("Personal Care", ("shampoo", "cosmetic", "hygiene", "toothpaste", "body", "hair", "skin", "beauty", "personal", "deodorant")),
]
OFF_SOURCES = ["https://world.openfoodfacts.org", "https://world.openbeautyfacts.org", "https://world.openproductsfacts.org"]
OFF_FIELDS = ("product_name,product_name_en,product_name_hi,generic_name,brands,quantity,image_front_small_url,"
              "image_front_url,image_small_url,image_thumb_url,image_url,selected_images,categories_tags,categories")
UNIT_RE = re.compile(r"(\d+(?:[.,]\d+)?)\s*(kg|kgs|g|gm|gms|gram|grams|ml|l|ltr|litre|liter|pcs|pc|pack)\b", re.I)


def _https_url(u) -> Optional[str]:
    return u if isinstance(u, str) and u.startswith("https://") and len(u) < 300 else None


def guess_category(text: str) -> str:
    t = text.lower()
    for cat, words in CATEGORY_HINTS:
        if any(w in t for w in words):
            return cat
    return "Anya"


def _off_image(p: dict) -> Optional[str]:
    for k in ("image_front_small_url", "image_front_url", "image_small_url", "image_thumb_url", "image_url"):
        u = _https_url(p.get(k))
        if u:
            return u
    sel = p.get("selected_images")
    if isinstance(sel, dict):
        front = sel.get("front")
        if isinstance(front, dict):
            for kind in ("small", "display", "thumb"):
                d = front.get(kind)
                if isinstance(d, dict):
                    for u in d.values():
                        if _https_url(u):
                            return u
    return None


def parse_off(j) -> Optional[dict]:
    """Open Food/Beauty/Products Facts ka jawab -> hamare master product ki fields (ya None)."""
    if not isinstance(j, dict) or j.get("status") != 1:
        return None
    p = j.get("product") or {}
    name = (p.get("product_name") or p.get("product_name_en") or p.get("generic_name") or p.get("product_name_hi") or "").strip()
    if not name:
        return None
    brand = (p.get("brands") or "").split(",")[0].strip() or None
    if brand and brand.lower() not in name.lower():
        name = f"{brand} {name}"
    cats = " ".join(p.get("categories_tags") or []) + " " + (p.get("categories") or "")
    return {"name": name[:150], "brand": brand[:80] if brand else None,
            "unit": ((p.get("quantity") or "").strip() or "1 pc")[:40], "image_url": _off_image(p),
            "category": guess_category(cats + " " + name)}


def parse_upcitemdb(j) -> Optional[dict]:
    """upcitemdb.com (free trial, key nahi) ka jawab -> master product fields (ya None)."""
    if not isinstance(j, dict):
        return None
    items = j.get("items") or []
    if not items or not isinstance(items[0], dict):
        return None
    it = items[0]
    name = (it.get("title") or "").strip()
    if not name:
        return None
    brand = (it.get("brand") or "").strip() or None
    if brand and brand.lower() not in name.lower():
        name = f"{brand} {name}"
    img = next((u for u in (_https_url(x) for x in (it.get("images") or [])) if u), None)
    unit = (it.get("size") or "").strip()
    if not unit:
        m = UNIT_RE.search(name)
        unit = m.group(0) if m else "1 pc"
    return {"name": name[:150], "brand": brand[:80] if brand else None, "unit": unit[:40], "image_url": img,
            "category": guess_category(f"{it.get('category') or ''} {name}")}


def code_variants(code: str) -> list:
    """Scanner kabhi 12 digit (UPC-A) deta hai, catalog me 13 digit (EAN-13, aage 0) hota hai - dono try karo."""
    out = [code]
    if code.isdigit():
        if len(code) < 13:
            out.append(code.zfill(13))
        elif len(code) == 13 and code.startswith("0"):
            out.append(code[1:])
    return out[:2]


async def _fetch_one(cl: httpx.AsyncClient, base: str, code: str) -> Optional[dict]:
    try:
        r = await cl.get(f"{base}/api/v2/product/{code}.json", params={"fields": OFF_FIELDS})
        return parse_off(r.json()) if r.status_code == 200 else None
    except Exception:
        return None


async def _fetch_upc(cl: httpx.AsyncClient, code: str) -> Optional[dict]:
    if not code.isdigit():
        return None
    try:
        r = await cl.get("https://api.upcitemdb.com/prod/trial/lookup", params={"upc": code})
        return parse_upcitemdb(r.json()) if r.status_code == 200 else None
    except Exception:
        return None


def merge_lookup(results: list) -> Optional[dict]:
    """Pehle jisme naam mila wahi base; photo/unit kam ho to doosre sources se bhar do."""
    found = [r for r in results if r]
    if not found:
        return None
    best = dict(found[0])
    if not best.get("image_url"):
        best["image_url"] = next((r["image_url"] for r in found if r.get("image_url")), None)
    if best.get("unit") == "1 pc":
        best["unit"] = next((r["unit"] for r in found if r.get("unit") and r["unit"] != "1 pc"), "1 pc")
    if best.get("category") == "Anya":
        best["category"] = next((r["category"] for r in found if r.get("category") and r["category"] != "Anya"), "Anya")
    return best


async def off_lookup(code: str) -> Optional[dict]:
    """Teen free catalogs (food / beauty / products) + upcitemdb ek saath. Key nahi chahiye. Photo na mile to doosre se."""
    try:
        variants = code_variants(code)
        async with httpx.AsyncClient(timeout=8, headers={"User-Agent": "MohallaMart/2.1 (kirana app)"}) as cl:
            jobs = [_fetch_one(cl, base, v) for v in variants for base in OFF_SOURCES]
            jobs += [_fetch_upc(cl, v) for v in variants]
            results = await asyncio.gather(*jobs)
        return merge_lookup(list(results))
    except Exception:
        return None


@app.get("/api/products/barcode/{code}")
async def by_barcode(code: str, s=Depends(owner_dep)):
    code = code.strip()
    if not BARCODE_RE.match(code):
        raise HTTPException(400, T("bad_barcode"))
    from_web = False
    async with pool().acquire() as c:
        m = await c.fetchrow("SELECT * FROM master_products WHERE barcode=$1", code)
    if not m:
        info = await off_lookup(code)
        if info:
            async with pool().acquire() as c:
                m = await c.fetchrow(
                    """INSERT INTO master_products (barcode, name, brand, unit, category, mrp, image_url)
                       VALUES ($1,$2,$3,$4,$5,0,$6)
                       ON CONFLICT (barcode) DO UPDATE SET image_url=COALESCE(master_products.image_url, EXCLUDED.image_url)
                       RETURNING *""",
                    code, info["name"], info["brand"], info["unit"], info["category"], info["image_url"])
            from_web = True
    elif not m["image_url"]:
        # catalog me hai par photo nahi: dobara online dhundo (pehle photo na mili ho, ab mil jaye)
        info = await off_lookup(code)
        if info and info.get("image_url"):
            async with pool().acquire() as c:
                m = await c.fetchrow("UPDATE master_products SET image_url=$2 WHERE id=$1 AND image_url IS NULL RETURNING *",
                                     m["id"], info["image_url"]) or m
    if not m:
        return {"found": False, "barcode": code}
    async with pool().acquire() as c:
        inv = await c.fetchrow("SELECT id, custom_price, in_stock FROM store_inventory WHERE store_id=$1 AND master_product_id=$2",
                               s["id"], m["id"])
        # doosri dukaanon ka average price = suggestion (price auto-fill)
        suggested = await c.fetchval(
            "SELECT ROUND(AVG(custom_price))::int FROM store_inventory WHERE master_product_id=$1 AND store_id<>$2",
            m["id"], s["id"])
    if not suggested and m["mrp"]:
        suggested = m["mrp"]
    return {"found": True, "barcode": code, "from_web": from_web, "product": dict(m),
            "already_in_shop": dict(inv) if inv else None, "suggested_price": suggested}


@app.get("/api/products/suggest")
async def suggest_products(q: str = Query(min_length=2, max_length=60), s=Depends(owner_dep)):
    """Naam likhne par catalog (doosri dukaanon ke add kiye) se milte-julte products, photo wale pehle."""
    args: list = []
    cond, rank = smart_search(q, "m.name", "m.brand", args)
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT m.id, m.barcode, m.name, m.brand, m.unit, m.category, m.mrp, m.image_url
                FROM master_products m WHERE {cond}
                ORDER BY {rank}, (m.image_url IS NULL), m.name LIMIT 12""", *args)
    return [dict(r) for r in rows]


@app.post("/api/inventory/add")
async def add_from_master(b: AddFromMasterIn, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            m = await c.fetchrow("SELECT id, mrp, image_url FROM master_products WHERE id=$1", b.master_product_id)
            if not m:
                raise HTTPException(404, T("product_not_found"))
            if b.mrp and m["mrp"] == 0:  # MRP pehli baar bhara gaya to catalog me bhi save
                await c.execute("UPDATE master_products SET mrp=$2 WHERE id=$1", m["id"], b.mrp)
            if b.image_url and not m["image_url"]:  # photo nahi thi to ab sabke liye lag jaye
                await c.execute("UPDATE master_products SET image_url=$2 WHERE id=$1 AND image_url IS NULL", m["id"], b.image_url)
            row = await c.fetchrow(
                """INSERT INTO store_inventory (store_id, master_product_id, custom_price) VALUES ($1,$2,$3)
                   ON CONFLICT (store_id, master_product_id) DO UPDATE SET custom_price=EXCLUDED.custom_price, in_stock=TRUE
                   RETURNING id, custom_price, in_stock""", s["id"], m["id"], b.custom_price)
    return dict(row)


@app.post("/api/inventory/new-product")
async def new_product(b: NewProductIn, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            m = await c.fetchrow(
                """INSERT INTO master_products (barcode, name, brand, unit, category, mrp, image_url)
                   VALUES ($1,$2,$3,$4,$5,$6,$7)
                   ON CONFLICT (barcode) DO UPDATE SET image_url=COALESCE(master_products.image_url, EXCLUDED.image_url)
                   RETURNING *""",
                b.barcode, b.name.strip(), b.brand, b.unit.strip(), b.category, b.mrp, b.image_url)
            inv = await c.fetchrow(
                """INSERT INTO store_inventory (store_id, master_product_id, custom_price) VALUES ($1,$2,$3)
                   ON CONFLICT (store_id, master_product_id) DO UPDATE SET custom_price=EXCLUDED.custom_price, in_stock=TRUE
                   RETURNING id, custom_price, in_stock""", s["id"], m["id"], b.selling_price)
    return {"product": dict(m), "inventory": dict(inv)}


@app.get("/api/inventory/me")
async def my_inventory(s=Depends(owner_dep), q: Optional[str] = None):
    args: list = [s["id"]]
    cond, rank = smart_search(q, "COALESCE(i.custom_name, m.name)", "m.brand", args)
    order = f"{rank}, i.in_stock DESC, name" if (q and q.strip()) else "i.in_stock DESC, name"
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
                       m.mrp, i.custom_price AS price, i.in_stock, m.image_url, m.barcode
                FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
                WHERE i.store_id=$1 AND {cond} ORDER BY {order} LIMIT 500""", *args)
    return [dict(r) for r in rows]


@app.patch("/api/inventory/{inv_id}")
async def patch_inventory(inv_id: int, b: InventoryPatchIn, s=Depends(owner_dep)):
    data = b.model_dump(exclude_none=True)
    if not data:
        raise HTTPException(400, T("nothing_changed"))
    sets = ", ".join(f"{k}=${i + 3}" for i, k in enumerate(data))
    async with pool().acquire() as c:
        row = await c.fetchrow(
            f"UPDATE store_inventory SET {sets} WHERE id=$1 AND store_id=$2 RETURNING id, custom_price, in_stock",
            inv_id, s["id"], *data.values())
    if not row:
        raise HTTPException(404, T("item_not_found"))
    return dict(row)


@app.delete("/api/inventory/{inv_id}")
async def delete_inventory(inv_id: int, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        res = await c.execute("DELETE FROM store_inventory WHERE id=$1 AND store_id=$2", inv_id, s["id"])
    if res.endswith("0"):
        raise HTTPException(404, T("item_not_found"))
    return {"ok": True}


# ------------------------------------------------------------------ store orders
TABS = {"new": ["PLACED"], "active": ["ACCEPTED", "OUT_FOR_DELIVERY"], "completed": ["DELIVERED", "CANCELLED"]}


@app.get("/api/store/orders")
async def store_orders(tab: str = Query(pattern="^(new|active|completed)$"), s=Depends(owner_dep),
                       limit: int = Query(default=50, le=100)):
    order = "ASC" if tab != "completed" else "DESC"
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"SELECT * FROM orders WHERE store_id=$1 AND order_status = ANY($2::text[]) ORDER BY created_at {order} LIMIT $3",
            s["id"], TABS[tab], limit)
        return await enrich_orders(c, [dict(r) for r in rows])


@app.get("/api/store/orders/{order_id}")
async def store_order(order_id: int, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        row = await c.fetchrow("SELECT * FROM orders WHERE id=$1 AND store_id=$2", order_id, s["id"])
        if not row:
            raise HTTPException(404, T("order_not_found"))
        return (await enrich_orders(c, [dict(row)]))[0]


def _notify_customer(bg: BackgroundTasks, row: dict, key: str, **kw):
    bg.add_task(push, row["user_id"], "ORDER_UPDATE", key, order_id=row["id"], code=row["order_code"], **kw)


@app.post("/api/store/orders/{order_id}/accept")
async def accept_order(order_id: int, bg: BackgroundTasks, s=Depends(owner_dep)):
    row = await transition(order_id, ["PLACED"], "order_status='ACCEPTED'", [], store_id=s["id"])
    _notify_customer(bg, row, "order_accepted", shop=s["shop_name"])
    return row


@app.post("/api/store/orders/{order_id}/reject")
async def reject_order(order_id: int, b: RejectIn, bg: BackgroundTasks, s=Depends(owner_dep)):
    row = await transition(order_id, ["PLACED", "ACCEPTED"], "order_status='CANCELLED', cancel_reason=$A1",
                           [b.reason], store_id=s["id"])
    _notify_customer(bg, row, "order_rejected", shop=s["shop_name"], reason_code=b.reason)
    return row


@app.post("/api/store/orders/{order_id}/out-for-delivery")
async def out_for_delivery(order_id: int, bg: BackgroundTasks, s=Depends(owner_dep)):
    row = await transition(order_id, ["ACCEPTED"], "order_status='OUT_FOR_DELIVERY'", [], store_id=s["id"])
    _notify_customer(bg, row, "order_out")
    return row


@app.post("/api/store/orders/{order_id}/deliver")
async def deliver_order(order_id: int, b: DeliverIn, bg: BackgroundTasks, s=Depends(owner_dep)):
    utr = b.utr_number if b.collected_via == "UPI" else None
    row = await transition(order_id, ["OUT_FOR_DELIVERY"],
                           "order_status='DELIVERED', payment_status='PAID', payment_method=$A1, utr_number=$A2",
                           [b.collected_via, utr], store_id=s["id"])
    _notify_customer(bg, row, "order_delivered", total=row["total_amount"])
    return row


# ------------------------------------------------------------------ support (customer / dukaandaar -> admin)
@app.post("/api/support")
async def support_send(b: SupportIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        u = await c.fetchrow("SELECT name, email FROM users WHERE id=$1", uid)
        if not u:
            raise HTTPException(404, T("user_not_found"))
        n = await c.fetchval(
            "SELECT COUNT(*) FROM support_messages WHERE user_id=$1 AND created_at > now() - interval '1 day'", uid)
        if n >= 10:
            raise HTTPException(429, T("support_limit"))
        row = await c.fetchrow(
            """INSERT INTO support_messages (user_id, category, order_code, message) VALUES ($1,$2,$3,$4)
               RETURNING id, category, order_code, message, status, created_at""",
            uid, b.category, b.order_code, b.message)
    bg.add_task(notify_support, dict(row), u["name"] or (u["email"] or "User"), u["email"])
    return dict(row)


@app.get("/api/support/mine")
async def support_mine(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            """SELECT id, category, order_code, message, status, created_at FROM support_messages
               WHERE user_id=$1 ORDER BY created_at DESC LIMIT 20""", uid)
    return [dict(r) for r in rows]


# ------------------------------------------------------------------ admin (app ke andar; JWT + ADMIN_EMAILS)
TODAY = "(created_at AT TIME ZONE 'Asia/Kolkata')::date = (now() AT TIME ZONE 'Asia/Kolkata')::date"


@app.get("/api/admin/stats")
async def admin_stats(_=Depends(admin_dep)):
    async with pool().acquire() as c:
        r = await c.fetchrow(f"""
            SELECT
              (SELECT COUNT(*) FROM users) AS users,
              (SELECT COUNT(*) FROM users WHERE {TODAY}) AS users_today,
              (SELECT COUNT(*) FROM stores WHERE status='PENDING') AS stores_pending,
              (SELECT COUNT(*) FROM stores WHERE status='APPROVED') AS stores_approved,
              (SELECT COUNT(*) FROM stores WHERE status='REJECTED') AS stores_rejected,
              (SELECT COUNT(*) FROM stores WHERE status='APPROVED' AND is_open) AS stores_online,
              (SELECT COUNT(*) FROM store_inventory) AS products,
              (SELECT COUNT(*) FROM store_inventory WHERE NOT in_stock) AS out_of_stock,
              (SELECT COUNT(*) FROM orders) AS orders,
              (SELECT COUNT(*) FROM orders WHERE {TODAY}) AS orders_today,
              (SELECT COUNT(*) FROM orders WHERE order_status IN ('PLACED','ACCEPTED','OUT_FOR_DELIVERY')) AS orders_active,
              (SELECT COUNT(*) FROM orders WHERE order_status='DELIVERED') AS orders_delivered,
              (SELECT COUNT(*) FROM orders WHERE order_status='CANCELLED') AS orders_cancelled,
              (SELECT COALESCE(SUM(total_amount),0) FROM orders WHERE order_status='DELIVERED') AS revenue,
              (SELECT COALESCE(SUM(total_amount),0) FROM orders WHERE order_status='DELIVERED' AND {TODAY}) AS revenue_today
        """)
    return dict(r)


@app.get("/api/admin/stores")
async def admin_stores(status: str = Query(pattern="^(PENDING|APPROVED|REJECTED)$"), _=Depends(admin_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            """SELECT s.id, s.shop_name, s.shop_photo_url, s.owner_photo_url, s.phone, s.address, s.famous_place,
                      s.area_name, s.latitude, s.longitude, s.status, s.reject_reason, s.is_open, s.created_at,
                      u.name AS owner_name, u.email AS owner_email,
                      (SELECT COUNT(*) FROM store_inventory i WHERE i.store_id=s.id) AS product_count,
                      (SELECT COUNT(*) FROM store_inventory i WHERE i.store_id=s.id AND NOT i.in_stock) AS out_of_stock,
                      (SELECT COUNT(*) FROM orders o WHERE o.store_id=s.id) AS order_count
               FROM stores s JOIN users u ON u.id=s.user_id
               WHERE s.status=$1 ORDER BY s.created_at DESC LIMIT 200""", status)
    return [dict(r) for r in rows]


@app.get("/api/admin/stores/{store_id}")
async def admin_store_detail(store_id: int, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        s = await c.fetchrow(
            """SELECT s.*, u.name AS owner_name, u.email AS owner_email, u.phone AS owner_phone
               FROM stores s JOIN users u ON u.id=s.user_id WHERE s.id=$1""", store_id)
        if not s:
            raise HTTPException(404, T("store_not_found"))
        inv = await c.fetch(
            """SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category, m.mrp,
                      i.custom_price AS price, i.in_stock, m.image_url, m.barcode
               FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
               WHERE i.store_id=$1 ORDER BY i.in_stock DESC, name LIMIT 500""", store_id)
        stats = await c.fetch(
            """SELECT order_status, COUNT(*) AS n, COALESCE(SUM(total_amount),0) AS amount
               FROM orders WHERE store_id=$1 GROUP BY order_status""", store_id)
    d = dict(s)
    d.pop("user_id", None)
    return {"store": d, "products": [dict(r) for r in inv], "order_stats": [dict(r) for r in stats]}


@app.post("/api/admin/stores/{store_id}/approve")
async def admin_approve(store_id: int, bg: BackgroundTasks, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        row = await c.fetchrow(
            """UPDATE stores SET status='APPROVED', approved_at=now(), reject_reason=NULL
               WHERE id=$1 AND status IN ('PENDING','REJECTED') RETURNING user_id, shop_name""", store_id)
    if not row:
        raise HTTPException(409, T("approve_failed"))
    bg.add_task(push, row["user_id"], "STORE_APPROVED", "store_approved", shop=row["shop_name"])
    bg.add_task(notify_store_decision, row["user_id"], row["shop_name"], True)
    return {"ok": True}


@app.post("/api/admin/stores/{store_id}/reject")
async def admin_reject(store_id: int, b: AdminRejectIn, bg: BackgroundTasks, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        row = await c.fetchrow(
            """UPDATE stores SET status='REJECTED', reject_reason=$2, is_open=FALSE
               WHERE id=$1 RETURNING user_id, shop_name""", store_id, b.reason)
    if not row:
        raise HTTPException(404, T("store_not_found"))
    bg.add_task(push, row["user_id"], "STORE_REJECTED", "store_rejected", reason=b.reason)
    bg.add_task(notify_store_decision, row["user_id"], row["shop_name"], False, b.reason)
    return {"ok": True}


@app.get("/api/admin/users")
async def admin_users(limit: int = Query(default=200, ge=1, le=500), offset: int = Query(default=0, ge=0),
                      _=Depends(admin_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            """SELECT u.id, u.name, u.email, u.phone, u.area_name, u.created_at,
                      (SELECT COUNT(*) FROM orders o WHERE o.user_id=u.id) AS order_count,
                      s.status AS store_status, s.shop_name
               FROM users u LEFT JOIN stores s ON s.user_id=u.id
               ORDER BY u.created_at DESC LIMIT $1 OFFSET $2""", limit, offset)
    return [dict(r) for r in rows]


@app.get("/api/admin/orders")
async def admin_orders(limit: int = Query(default=200, ge=1, le=500), offset: int = Query(default=0, ge=0),
                       _=Depends(admin_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            """SELECT o.id, o.order_code, o.total_amount, o.order_status, o.payment_method, o.created_at,
                      o.customer_name, o.customer_phone, s.shop_name
               FROM orders o JOIN stores s ON s.id=o.store_id
               ORDER BY o.created_at DESC LIMIT $1 OFFSET $2""", limit, offset)
    return [dict(r) for r in rows]


@app.get("/api/admin/support")
async def admin_support(status: str = Query(default="OPEN", pattern="^(OPEN|DONE)$"),
                        limit: int = Query(default=100, ge=1, le=300), _=Depends(admin_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            """SELECT m.id, m.category, m.order_code, m.message, m.status, m.created_at,
                      u.name AS user_name, u.email AS user_email, u.phone AS user_phone
               FROM support_messages m JOIN users u ON u.id=m.user_id
               WHERE m.status=$1 ORDER BY m.created_at DESC LIMIT $2""", status, limit)
    return [dict(r) for r in rows]


@app.post("/api/admin/support/{msg_id}/done")
async def admin_support_done(msg_id: int, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        res = await c.execute("UPDATE support_messages SET status='DONE' WHERE id=$1", msg_id)
    if res.endswith("0"):
        raise HTTPException(404, T("support_not_found"))
    return {"ok": True}
