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
import datetime
import json
import math
import os
import re
import secrets
import smtplib
import ssl
import time
import uuid
from collections import deque
from email.message import EmailMessage
from contextlib import asynccontextmanager
from pathlib import Path
from typing import List, Optional

import asyncpg
import httpx
import providers
import storage
import jwt
from fastapi import BackgroundTasks, Depends, FastAPI, Header, HTTPException, Query, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, RedirectResponse
from starlette.concurrency import run_in_threadpool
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
 "user_blocked": ("Your account has been blocked. Please contact support.", "आपका अकाउंट ब्लॉक कर दिया गया है। कृपया सपोर्ट से संपर्क करें।"),
 "store_suspended": ("This shop is suspended by admin.", "यह दुकान एडमिन द्वारा निलंबित है।"),
 "cant_block_admin": ("An admin account can't be blocked.", "एडमिन अकाउंट ब्लॉक नहीं किया जा सकता।"),
 "user_not_found": ("User not found", "उपयोगकर्ता नहीं मिला"),
 "review_not_delivered": ("You can review only after the order is delivered.", "रिव्यू ऑर्डर डिलीवर होने के बाद ही दे सकते हैं।"),
 "review_exists": ("You have already reviewed this order.", "आप इस ऑर्डर का रिव्यू पहले ही दे चुके हैं।"),
 "stock_short": ("Not enough stock: {items}", "स्टॉक कम है: {items}"),
 "no_khata": ("You don't have a khata with this shop.", "इस दुकान में आपका खाता (खाता-बुक) नहीं है।"),
 "store_no_khata": ("This customer isn't in your khata book. Add them from Khata Book first.", "यह ग्राहक आपकी खाता-बुक में नहीं है। पहले खाता-बुक में जोड़ें।"),
 "khata_user_none": ("No MohallaMart user with this number. Ask them to install the app and sign up first.", "इस नंबर का कोई यूज़र नहीं मिला। उनसे पहले ऐप में साइन-अप करने को कहें।"),
 "khata_self": ("You can't add yourself.", "आप खुद को नहीं जोड़ सकते।"),
 "khata_over": ("Payment is more than the balance (₹{bal}).", "भुगतान बकाया (₹{bal}) से ज़्यादा है।"),
 "khata_not_zero": ("Settle the balance (₹{bal}) before removing this khata.", "खाता हटाने से पहले बकाया (₹{bal}) चुकाएँ।"),
 "khata_not_found": ("Khata not found", "खाता नहीं मिला"),
 "khata_added_t": ("📒 New khata", "📒 नया खाता"),
 "khata_added_b": ("{shop} added you to their khata book.", "{shop} ने आपको अपनी खाता-बुक में जोड़ा।"),
 "khata_entry_t": ("📒 Khata updated", "📒 खाता अपडेट"),
 "khata_entry_b": ("{shop}: {what} ₹{amount}. Balance ₹{bal}.", "{shop}: {what} ₹{amount}। बकाया ₹{bal}।"),
 "bad_hours": ("Opening time must be before closing time (HH:MM).", "खुलने का समय बंद होने के समय से पहले होना चाहिए (HH:MM)।"),
 "auto_close_t": ("🕘 Shop closed", "🕘 दुकान बंद हुई"),
 "auto_close_b": ("Your shop was closed automatically at closing time.", "बंद होने के समय पर आपकी दुकान अपने-आप बंद हो गई।"),
 "auto_open_t": ("🟢 Shop opened", "🟢 दुकान खुली"),
 "auto_open_b": ("Your shop was opened automatically at opening time.", "खुलने के समय पर आपकी दुकान अपने-आप खुल गई।"),
 "bad_bulk": ("Bulk price must be less than quantity × price.", "बल्क कीमत, मात्रा × कीमत से कम होनी चाहिए।"),
 "new_review_t": ("⭐ New review", "⭐ नया रिव्यू"),
 "new_review_b": ("{code}: {stars}/5", "{code}: {stars}/5"),
 "low_stock_t": ("📉 Low stock", "📉 स्टॉक कम है"),
 "low_stock_b": ("{items}", "{items}"),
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
 "storage_unavailable": ("Photo storage is not available right now. Please try again later.", "फ़ोटो स्टोरेज अभी उपलब्ध नहीं है। कृपया बाद में कोशिश करें।"),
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
 "support_reply_t": ("💬 Reply from MohallaMart support", "💬 मोहल्लामार्ट सपोर्ट का जवाब"),
 "support_reply_b": ("{text}", "{text}"),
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
    "cod_enabled, online_qr_enabled, is_open, status, "
    "to_char(opens_at, 'HH24:MI') AS opens_at, to_char(closes_at, 'HH24:MI') AS closes_at, prep_minutes, "
    "(SELECT ROUND(AVG(rv.rating)::numeric, 1)::float8 FROM reviews rv WHERE rv.store_id = stores.id) AS rating_avg, "
    "(SELECT COUNT(*)::int FROM reviews rv WHERE rv.store_id = stores.id) AS rating_count"
)
LOW_STOCK_AT = 5
BLOCKED: set = set()   # blocked user ids (memory me, taaki har request par DB query na lage)

FEATURES_DDL = """
CREATE TABLE IF NOT EXISTS reviews (
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
    store_id   BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rating     SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_reviews_store ON reviews (store_id, created_at DESC);
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS stock_qty INTEGER CHECK (stock_qty IS NULL OR stock_qty >= 0);
ALTER TABLE master_products ADD COLUMN IF NOT EXISTS photo_tries SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE users  ADD COLUMN IF NOT EXISTS blocked BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users  ADD COLUMN IF NOT EXISTS blocked_reason VARCHAR(200);
ALTER TABLE stores ADD COLUMN IF NOT EXISTS suspended BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS suspended_reason VARCHAR(200);

-- v2.5
ALTER TABLE orders ADD COLUMN IF NOT EXISTS note VARCHAR(200);
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_pref_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_pref_check CHECK (payment_pref IS NULL OR payment_pref IN ('COD','UPI','KHATA'));
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_method_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_method_check CHECK (payment_method IS NULL OR payment_method IN ('CASH','UPI','KHATA'));
ALTER TABLE stores ADD COLUMN IF NOT EXISTS opens_at TIME;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS closes_at TIME;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS prep_minutes INTEGER NOT NULL DEFAULT 15;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS auto_closed_on DATE;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS auto_opened_on DATE;
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS bulk_qty INTEGER CHECK (bulk_qty IS NULL OR bulk_qty >= 2);
ALTER TABLE store_inventory ADD COLUMN IF NOT EXISTS bulk_price INTEGER CHECK (bulk_price IS NULL OR bulk_price >= 0);
CREATE TABLE IF NOT EXISTS favorite_stores (
    user_id  BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    store_id BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, store_id)
);
CREATE TABLE IF NOT EXISTS khata_accounts (
    id         BIGSERIAL PRIMARY KEY,
    store_id   BIGINT NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (store_id, user_id)
);
CREATE TABLE IF NOT EXISTS khata_entries (
    id         BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES khata_accounts(id) ON DELETE CASCADE,
    kind       VARCHAR(8) NOT NULL CHECK (kind IN ('CREDIT','PAYMENT')),
    amount     INTEGER NOT NULL CHECK (amount > 0),
    order_id   BIGINT REFERENCES orders(id) ON DELETE SET NULL,
    note       VARCHAR(120),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_khata_order ON khata_entries (order_id) WHERE order_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_khata_entries_acc ON khata_entries (account_id, created_at DESC);
CREATE TABLE IF NOT EXISTS app_state (key VARCHAR(40) PRIMARY KEY, value VARCHAR(200));
"""


# ------------------------------------------------------------------ app / db
async def _init_conn(conn):
    await conn.set_type_codec("jsonb", encoder=json.dumps, decoder=json.loads, schema="pg_catalog")


HAS_TRGM = False   # pg_trgm mile to galat spelling wali search (pasat -> pasta) bhi chalti hai

SUPPORT_DDL = """
CREATE TABLE IF NOT EXISTS support_messages (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category    VARCHAR(10) NOT NULL,
    order_code  VARCHAR(20),
    message     VARCHAR(1000) NOT NULL,
    status      VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','DONE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE support_messages ADD COLUMN IF NOT EXISTS admin_reply TEXT;
ALTER TABLE support_messages ADD COLUMN IF NOT EXISTS replied_at TIMESTAMPTZ;
CREATE INDEX IF NOT EXISTS idx_support_user ON support_messages (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_status ON support_messages (status, created_at DESC);
ALTER TABLE support_messages DROP CONSTRAINT IF EXISTS support_messages_category_check;
ALTER TABLE support_messages ADD CONSTRAINT support_messages_category_check
    CHECK (category IN ('ORDER','PAYMENT','DELIVERY','PRODUCT','ACCOUNT','SHOP','OTHER'));
CREATE TABLE IF NOT EXISTS admins (
    email      TEXT PRIMARY KEY,
    added_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
"""


IMAGES_DDL = """
CREATE TABLE IF NOT EXISTS images (
    id        BIGSERIAL PRIMARY KEY,
    user_id   BIGINT NOT NULL,
    file_key  VARCHAR(255) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_images_user ON images (user_id);
"""
IMG_LEGACY = False     # True = images table me abhi purane data/mime columns hain (migration chal rahi)
_BG_TASKS: set = set()


async def migrate_images(p: asyncpg.Pool):
    """images: (id, user_id, file_key). Purani BYTEA wali table ho to photos B2 par shift karke columns hata deta hai."""
    global IMG_LEGACY
    async with p.acquire() as c:
        await c.execute(IMAGES_DDL)
        cols = {r["column_name"] for r in await c.fetch(
            "SELECT column_name FROM information_schema.columns WHERE table_name='images' AND table_schema=current_schema()")}
        if "data" not in cols:
            return
        await c.execute("ALTER TABLE images ADD COLUMN IF NOT EXISTS file_key VARCHAR(255)")
        await c.execute("ALTER TABLE images ALTER COLUMN data DROP NOT NULL")
        if "mime" in cols:
            await c.execute("ALTER TABLE images ALTER COLUMN mime DROP NOT NULL")
        IMG_LEGACY = True
    t = asyncio.create_task(_move_images_to_b2(p))
    _BG_TASKS.add(t)                       # reference rakho warna task beech me garbage-collect ho sakta hai
    t.add_done_callback(_BG_TASKS.discard)


async def _move_images_to_b2(p: asyncpg.Pool):
    global IMG_LEGACY
    if not storage.is_ready():
        print("WARNING: B2_* keys nahi mili - purani photos database me hi rahengi (B2 keys daal ke redeploy karo)")
        return
    try:
        while True:
            async with p.acquire() as c:
                rows = await c.fetch("SELECT id, mime, data FROM images WHERE file_key IS NULL AND data IS NOT NULL ORDER BY id LIMIT 20")
            if not rows:
                break
            for r in rows:
                mime = r["mime"] or "image/jpeg"
                fk = f"{uuid.uuid4().hex}.{'png' if mime == 'image/png' else 'jpg'}"
                await run_in_threadpool(storage.upload_bytes, fk, bytes(r["data"]), mime)
                async with p.acquire() as c:
                    await c.execute("UPDATE images SET file_key=$2 WHERE id=$1 AND file_key IS NULL", r["id"], fk)
        async with p.acquire() as c:   # drop se pehle pakka karo ki har photo B2 me sach me hai
            keys = [r["file_key"] for r in await c.fetch("SELECT file_key FROM images WHERE file_key IS NOT NULL")]
        for fk in keys:
            if not await run_in_threadpool(storage.object_exists, fk):
                print("WARNING: B2 me photo nahi mili, columns nahi hataye:", fk)
                return
        async with p.acquire() as c:
            async with c.transaction():
                await c.execute("DELETE FROM images WHERE file_key IS NULL AND data IS NULL")
                await c.execute("DELETE FROM images WHERE file_key IS NULL")
                await c.execute("ALTER TABLE images DROP CONSTRAINT IF EXISTS images_user_id_fkey")
                await c.execute("UPDATE images SET user_id=0 WHERE user_id IS NULL")
                await c.execute("ALTER TABLE images ALTER COLUMN user_id SET NOT NULL")
                await c.execute("ALTER TABLE images ALTER COLUMN file_key SET NOT NULL")
                await c.execute("ALTER TABLE images DROP COLUMN IF EXISTS data, DROP COLUMN IF EXISTS mime, DROP COLUMN IF EXISTS created_at")
        IMG_LEGACY = False
        print("INFO: saari photos B2 me shift ho gayi, images table ab (id, user_id, file_key)")
    except Exception as e:  # noqa
        print("WARNING: photo migration adhoori (agle restart par phir chalegi):", repr(e))


async def ensure_schema(p: asyncpg.Pool):
    """Naye tables apne aap bana deta hai, taaki Neon me schema.sql dobara na chalana pade."""
    global HAS_TRGM
    try:
        await migrate_images(p)
    except Exception as e:  # noqa
        print("WARNING: images migration:", repr(e))
    try:
        async with p.acquire() as c:
            await c.execute(SUPPORT_DDL)
    except Exception as e:  # noqa
        print("WARNING: support table nahi ban saki:", repr(e))
    try:
        async with p.acquire() as c:
            await c.execute(FEATURES_DDL)
            BLOCKED.clear()
            BLOCKED.update(r["id"] for r in await c.fetch("SELECT id FROM users WHERE blocked"))
    except Exception as e:  # noqa
        print("WARNING: features schema (reviews/stock/block):", repr(e))
    try:   # admins database me save: built-in + env wale seed hote hain, baaki database se aate hain
        async with p.acquire() as c:
            for em in list(ADMIN_EMAILS):
                await c.execute("INSERT INTO admins (email) VALUES ($1) ON CONFLICT DO NOTHING", em)
            ADMIN_EMAILS.update(r["email"].lower() for r in await c.fetch("SELECT email FROM admins"))
    except Exception as e:  # noqa
        print("WARNING: admins table:", repr(e))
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
    await seed_catalog_rows(app.state.pool)
    bg_task = asyncio.create_task(_background_loop())
    photo_task = asyncio.create_task(_auto_photo_loop()) if os.environ.get("AUTO_PHOTOS", "1") != "0" else None
    yield
    bg_task.cancel()
    if photo_task:
        photo_task.cancel()
    await app.state.pool.close()


async def save_catalog_photo(master_id: int, urls: list, uid: Optional[int] = None) -> bool:
    """Photo EK baar download -> chhoti JPEG (<=60KB) -> B2 par (database me nahi). image_url=/img/<key> master me save,
    isliye dobara kabhi download/upload nahi hota. B2 na ho to kuch nahi karta (bahari link nahi lagata)."""
    if not urls or not storage.is_ready():
        return False
    res = await providers.fetch_small_image(urls[0], urls[1:6], max_out=60_000, px=480)
    if not res:
        return False
    data, mime = res
    file_key = f"{uuid.uuid4().hex}.jpg"
    try:
        await run_in_threadpool(storage.upload_bytes, file_key, data, mime)
    except Exception as e:  # noqa
        print("catalog photo B2 fail:", repr(e))
        return False
    async with pool().acquire() as c:
        if uid is None:
            uid = await c.fetchval("SELECT id FROM users ORDER BY id LIMIT 1")
        async with c.transaction():
            if uid is not None:
                await c.execute("INSERT INTO images (user_id, file_key) VALUES ($1,$2)", uid, file_key)
            done = await c.execute("UPDATE master_products SET image_url=$2 WHERE id=$1 AND image_url IS NULL", master_id, f"/img/{file_key}")
    return True


_WANT_PHOTO: list = []      # browse me dikhe bina-photo items (pehle inki photo laao)


async def _photo_one(cl, r, uid) -> bool:
    """Ek product: pehle 'brand naam', na mile to sirf 'naam'. Koshish DB me gini jati hai (restart par bhi yaad rehta hai)."""
    async with pool().acquire() as c:
        await c.execute("UPDATE master_products SET photo_tries = photo_tries + 1 WHERE id=$1", r["id"])
    try:
        q1 = f"{r['brand'] or ''} {r['name']}".strip()
        urls = await providers.find_images(cl, q1, [])
        if not urls and r["brand"]:
            urls = await providers.find_images(cl, r["name"], [])
        return await save_catalog_photo(r["id"], urls, uid)
    except Exception:
        return False


async def _auto_photo_loop():
    """Server khud catalog ki photo laata rehta hai: 4 saath, har item max 3 koshish (DB me gini), kabhi ek hi jagah atakta nahi."""
    await asyncio.sleep(25)
    while True:
        try:
            want = _WANT_PHOTO[:40]
            del _WANT_PHOTO[:40]
            async with pool().acquire() as c:
                uid = await c.fetchval("SELECT id FROM users ORDER BY id LIMIT 1")
                rows = await c.fetch(
                    """SELECT id, name, brand FROM master_products
                       WHERE image_url IS NULL AND photo_tries < 3 AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%')
                       ORDER BY (id = ANY($1::bigint[])) DESC, photo_tries, id LIMIT 12""", want)
            if uid is None or not rows or not storage.is_ready():
                await asyncio.sleep(120 if not rows else 60)
                continue
            async with httpx.AsyncClient(timeout=10, follow_redirects=True) as cl:
                for i in range(0, len(rows), 4):
                    await asyncio.gather(*[_photo_one(cl, r, uid) for r in rows[i:i + 4]], return_exceptions=True)
                    await asyncio.sleep(1.0)
            await asyncio.sleep(3)
        except asyncio.CancelledError:
            raise
        except Exception as e:  # noqa
            print("auto photo loop:", repr(e))
            await asyncio.sleep(60)


async def seed_catalog_rows(p):
    """Common kirana saman ek baar master catalog me (dobara chalane par kuch nahi badalta)."""
    try:
        import seed_catalog
        async with p.acquire() as c:
            await c.executemany(
                """INSERT INTO master_products (barcode, name, brand, unit, category, mrp)
                   VALUES ($1,$2,$3,$4,$5,$6) ON CONFLICT (barcode) DO NOTHING""", seed_catalog.ROWS)
            await c.execute("UPDATE master_products SET mrp=0 WHERE (barcode LIKE 'SD%' OR barcode LIKE 'SG%') AND mrp<>0")   # purane seed ka andaza wala MRP hatao
    except Exception as e:  # noqa
        print("seed catalog fail:", repr(e))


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
RATE_RULES = [("/api/auth/", 20, 60), ("/api/upload", 20, 60), ("/api/support", 20, 60), ("/api/admin/", 120, 60), ("/img/", 900, 60)]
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


@app.get("/api/health")
async def api_health():
    return {"ok": True}


@app.get("/api/admin/keepalive")
async def admin_keepalive():
    return {"status": "alive"}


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
        uid = int(jwt.decode(cred.credentials, JWT_SECRET, algorithms=["HS256"], issuer="mohallamart", options={"require": ["exp", "iss"]})["uid"])
    except Exception:
        raise HTTPException(401, T("session_expired"))
    if uid in BLOCKED:
        raise HTTPException(403, T("user_blocked"))
    return uid


async def store_any_dep(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        s = await c.fetchrow("SELECT * FROM stores WHERE user_id=$1", uid)
    if not s:
        raise HTTPException(404, T("no_store_request"))
    return s


async def owner_dep(s=Depends(store_any_dep)):
    if s["status"] != "APPROVED":
        raise HTTPException(403, T("store_not_approved"))
    if s["suspended"]:
        raise HTTPException(403, T("store_suspended"))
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


def line_price(price: int, qty: int, bulk_qty, bulk_price) -> int:
    """Bulk offer: jaise 10 Maggi = Rs140. Jitne poore set utne bulk bhav par, baaki normal bhav par."""
    if bulk_qty and bulk_price is not None and bulk_qty >= 2 and bulk_price < bulk_qty * price:
        return (qty // bulk_qty) * bulk_price + (qty % bulk_qty) * price
    return price * qty


def eta_minutes(prep: Optional[int], dist_km: float) -> int:
    """Andaaza: taiyari ka time + ~4 min/km, 5 min ke gol."""
    t = (prep or 15) + math.ceil(max(dist_km, 0) * 4)
    return int(math.ceil(t / 5.0) * 5)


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
     "penne", "chowmein", "hakka", "पास्ता", "नूडल्स", "नूडल", "मैगी", "सेवई", "मेकरोनी", "सेवइयां"},
    {"atta", "flour", "maida", "besan", "sooji", "suji", "rava", "wheat", "आटा", "मैदा", "बेसन", "सूजी", "रवा", "चक्की"},
    {"rice", "chawal", "basmati", "poha", "sabudana", "daliya", "murmura", "kolam", "parmal", "sela", "ponni", "masoori", "चावल", "पोहा", "बासमती", "साबूदाना", "दलिया", "मुरमुरा"},
    {"dal", "daal", "pulse", "pulses", "lentil", "toor", "moong", "masoor", "chana", "urad", "arhar", "rajma", "दाल", "चना", "राजमा", "मूंग", "मसूर", "उड़द", "अरहर", "तूर"},
    {"oil", "tel", "ghee", "refined", "mustard", "sunflower", "soyabean", "soybean", "groundnut", "desi", "तेल", "घी", "सरसों", "सरसो", "रिफाइंड", "सोयाबीन", "मूंगफली"},
    {"biscuit", "biscuits", "cookie", "cookies", "cracker", "marie", "rusk", "बिस्कुट", "बिस्किट", "कुकीज़", "रस्क"},
    {"chips", "namkeen", "kurkure", "bhujia", "snack", "snacks", "wafer", "lays", "mixture", "sev", "नमकीन", "चिप्स", "कुरकुरे", "भुजिया", "सेव", "स्नैक्स"},
    {"tea", "chai", "patti", "coffee", "चाय", "चायपत्ती", "पत्ती", "कॉफ़ी", "कॉफी"},
    {"milk", "doodh", "curd", "dahi", "paneer", "cheese", "dairy", "lassi", "cream", "yogurt", "दूध", "दही", "पनीर", "लस्सी", "चीज़", "क्रीम", "मक्खन", "बटर", "butter", "makhan", "amul"},
    {"soap", "sabun", "detergent", "surf", "washing", "dishwash", "cleaner", "vim", "साबुन", "सर्फ", "डिटर्जेंट", "निरमा", "विम", "वाशिंग"},
    {"shampoo", "conditioner", "hair", "शैम्पू", "शैंपू", "कंडीशनर", "बाल"},
    {"toothpaste", "colgate", "pepsodent", "toothbrush", "dental", "mouthwash", "टूथपेस्ट", "पेस्ट", "ब्रश", "मंजन", "कोलगेट"},
    {"cold", "drink", "cola", "pepsi", "coke", "sprite", "fanta", "soda", "juice", "maaza", "frooti", "slice", "थम्स", "कोल्ड", "ड्रिंक", "कोल्डड्रिंक", "जूस", "सोडा", "पेप्सी", "कोक"},
    {"chocolate", "candy", "toffee", "kitkat", "munch", "eclairs", "sweet", "sweets", "चॉकलेट", "टॉफी", "मिठाई", "कैंडी"},
    {"sauce", "ketchup", "mayonnaise", "vinegar", "pickle", "achar", "jam", "सॉस", "केचप", "अचार", "जैम", "सिरका"},
    {"masala", "spice", "spices", "mirch", "haldi", "turmeric", "jeera", "dhania", "chilli", "garam", "मसाला", "मिर्च", "हल्दी", "जीरा", "धनिया", "गरम"},
    {"sugar", "cheeni", "sakkar", "jaggery", "gud", "salt", "namak", "चीनी", "शक्कर", "गुड़", "नमक"},
    {"bread", "pav", "bun", "toast", "cake", "ब्रेड", "पाव", "केक", "बन", "टोस्ट"},
    {"egg", "eggs", "anda", "अंडा", "अंडे"},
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
    qs = re.sub(r"\s+", " ", q.strip().lower())[:60]
    if len(qs) <= 2:   # 1-2 akshar: sirf wo saman jiske kisi shabd ki shuruaat usse ho (r -> rice, ragi, ...)
        e = _like_escape(qs)
        args.extend([e + "%", "% " + e + "%"])
        n = len(args)
        cond = (f"({name_sql} ILIKE ${n - 1} OR {name_sql} ILIKE ${n} OR COALESCE({brand_sql}, '') ILIKE ${n - 1})")
        return cond, f"(CASE WHEN {name_sql} ILIKE ${n - 1} THEN 0 ELSE 1 END)"
    direct, related =  search_terms(q)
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
    opens_at: Optional[str] = None      # "HH:MM"
    closes_at: Optional[str] = None
    clear_hours: Optional[bool] = None  # true = timing hata do
    prep_minutes: Optional[int] = Field(default=None, ge=5, le=120)

    @field_validator("opens_at", "closes_at")
    @classmethod
    def _hhmm(cls, v):
        if v is None:
            return v
        if not HHMM_RE.match(v):
            raise ValueError(T("bad_hours"))
        return v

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
    if re.fullmatch(r"/img/(\d{1,12}|[0-9a-f]{32}\.(jpg|png))", v) or (v.startswith("https://") and len(v) <= 300):
        return v
    raise ValueError(T("invalid_field", field="image_url"))


class AddFromMasterIn(Strict):
    master_product_id: int
    custom_price: int = Field(ge=0, le=100000)
    mrp: Optional[int] = Field(default=None, ge=0, le=100000)
    custom_name: Optional[str] = Field(default=None, min_length=2, max_length=150)
    stock_qty: Optional[int] = Field(default=None, ge=0, le=100000)
    image_url: Optional[str] = Field(default=None, max_length=300)    # catalog me photo nahi thi to dukaandaar ki lagayi photo
    _i = field_validator("image_url")(_img_ref)


class SupportIn(Strict):
    category: str = Field(pattern=r"^(ORDER|PAYMENT|DELIVERY|PRODUCT|ACCOUNT|SHOP|OTHER)$")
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


class ReviewIn(Strict):
    rating: int = Field(ge=1, le=5)
    comment: Optional[str] = Field(default=None, max_length=300)


class BlockIn(Strict):
    reason: Optional[str] = Field(default=None, max_length=200)


class InventoryPatchIn(Strict):
    custom_price: Optional[int] = Field(default=None, ge=0, le=100000)
    in_stock: Optional[bool] = None
    stock_qty: Optional[int] = Field(default=None, ge=0, le=100000)
    clear_stock: Optional[bool] = None   # true = quantity track karna band
    custom_name: Optional[str] = Field(default=None, max_length=150)
    bulk_qty: Optional[int] = Field(default=None, ge=2, le=1000)
    bulk_price: Optional[int] = Field(default=None, ge=0, le=1000000)
    clear_bulk: Optional[bool] = None   # true = bulk offer hata do


HHMM_RE = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")


class KhataAddIn(Strict):
    phone: str = Field(min_length=10, max_length=15)


class KhataEntryIn(Strict):
    kind: str = Field(pattern=r"^(CREDIT|PAYMENT)$")
    amount: int = Field(ge=1, le=100000)
    note: Optional[str] = Field(default=None, max_length=120)


class CartItemIn(Strict):
    inventory_id: int
    qty: int = Field(ge=1, le=50)


class OrderIn(Strict):
    store_id: int
    items: List[CartItemIn] = Field(min_length=1, max_length=60)
    payment_pref: Optional[str] = Field(default=None, pattern=r"^(COD|UPI|KHATA)$")
    note: Optional[str] = Field(default=None, max_length=200)


class CancelIn(Strict):
    reason: str = Field(default="CUSTOMER_CANCELLED", max_length=100)


class RejectIn(Strict):
    reason: str = Field(pattern=r"^(OUT_OF_STOCK|SHOP_CLOSING|TOO_FAR)$")


class DeliverIn(Strict):
    collected_via: str = Field(pattern=r"^(CASH|UPI|KHATA)$")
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
    if not storage.is_ready():
        raise HTTPException(503, T("storage_unavailable"))
    async with pool().acquire() as c:
        n = await c.fetchval("SELECT COUNT(*) FROM images WHERE user_id=$1", uid)
    if n >= MAX_IMGS_PER_USER:
        raise HTTPException(429, T("photo_limit"))
    file_key = f"{uuid.uuid4().hex}.{'png' if mime == 'image/png' else 'jpg'}"
    try:   # boto3 blocking hai -> threadpool me, event loop band nahi hoga
        await run_in_threadpool(storage.upload_bytes, file_key, data, mime)
    except Exception as e:  # noqa
        print("B2 upload fail:", repr(e))
        raise HTTPException(503, T("storage_unavailable"))
    async with pool().acquire() as c:
        await c.execute("INSERT INTO images (user_id, file_key) VALUES ($1,$2)", uid, file_key)
    return {"url": f"/img/{file_key}"}


FILE_KEY_RE = re.compile(r"^[0-9a-f]{32}\.(jpg|png)$")


@app.get("/img/{file_key}")
async def get_image(file_key: str):
    """Private bucket: 1 ghante ka pre-signed link bana ke redirect. Purane numeric links (/img/12) bhi chalte hain."""
    if file_key.isascii() and file_key.isdigit() and len(file_key) <= 12:
        async with pool().acquire() as c:
            try:
                if IMG_LEGACY:
                    r = await c.fetchrow("SELECT file_key, mime, data FROM images WHERE id=$1", int(file_key))
                else:
                    r = await c.fetchrow("SELECT file_key FROM images WHERE id=$1", int(file_key))
            except asyncpg.UndefinedColumnError:     # migration abhi poori hui
                r = await c.fetchrow("SELECT file_key FROM images WHERE id=$1", int(file_key))
        if not r:
            raise HTTPException(404, T("photo_missing"))
        if r["file_key"] is None:                       # abhi B2 me shift nahi hui purani photo
            if r["data"] is None:
                raise HTTPException(404, T("photo_missing"))
            return Response(content=bytes(r["data"]), media_type=r["mime"],
                            headers={"Cache-Control": "public, max-age=3600"})
        file_key = r["file_key"]
    elif not FILE_KEY_RE.fullmatch(file_key):
        raise HTTPException(404, T("photo_missing"))
    if not storage.is_ready():
        raise HTTPException(503, T("storage_unavailable"))
    try:
        url = await run_in_threadpool(storage.presigned_url, file_key)
    except Exception as e:  # noqa
        print("B2 presign fail:", repr(e))
        raise HTTPException(503, T("storage_unavailable"))
    return RedirectResponse(url, status_code=302, headers={"Cache-Control": "public, max-age=1200"})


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
    if data.pop("clear_hours", False):
        data.pop("opens_at", None); data.pop("closes_at", None)
        data["opens_at"] = None; data["closes_at"] = None
    elif "opens_at" in data or "closes_at" in data:
        if "opens_at" not in data or "closes_at" not in data or data["opens_at"] >= data["closes_at"]:
            raise HTTPException(400, T("bad_hours"))
        data["opens_at"] = datetime.time.fromisoformat(data["opens_at"])
        data["closes_at"] = datetime.time.fromisoformat(data["closes_at"])
        data["auto_closed_on"] = None; data["auto_opened_on"] = None
    cod = data.get("cod_enabled", s["cod_enabled"])
    online = data.get("online_qr_enabled", s["online_qr_enabled"])
    upi = data.get("upi_id", s["upi_id"])
    if not (cod or online):
        raise HTTPException(400, T("need_payment"))
    if online and not upi:
        raise HTTPException(400, T("need_upi"))
    if data.get("is_open") is True and not payments_ok(cod, online, upi):
        raise HTTPException(400, T("need_payment_open"))
    if "is_open" in data and "opens_at" not in data:
        today_ist = datetime.datetime.now(IST).date()
        if data["is_open"] is False:
            data["auto_closed_on"] = today_ist      # owner ne khud band kiya: aaj auto-open nahi
            data["auto_opened_on"] = today_ist
        else:
            data["auto_closed_on"] = today_ist      # owner ne khud khola: aaj auto-close nahi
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
        WHERE status='APPROVED' AND NOT suspended
          AND latitude  BETWEEN $1::float8 - $3::float8 AND $1::float8 + $3::float8
          AND longitude BETWEEN $2::float8 - $4::float8 AND $2::float8 + $4::float8
      ) s
      WHERE distance_km <= $5::float8
      ORDER BY is_open DESC, distance_km ASC
      LIMIT 50"""
    await maybe_sweep()
    async with pool().acquire() as c:
        rows = await c.fetch(q, lat, lng, dlat, dlng, radius_km)
        favs = {r["store_id"] for r in await c.fetch("SELECT store_id FROM favorite_stores WHERE user_id=$1", uid)}
    out = []
    for r in rows:
        d = dict(r)
        d["distance_km"] = round(d["distance_km"], 2)
        d["delivery_charge"] = calc_charge(d, d["distance_km"])
        d["deliverable"] = d["distance_km"] <= d["max_delivery_km"]
        d["eta_min"] = eta_minutes(d.get("prep_minutes"), d["distance_km"])
        d["is_fav"] = d["id"] in favs
        out.append(d)
    out.sort(key=lambda x: (not x["is_fav"], not x["is_open"], x["distance_km"]))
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
               m.mrp, i.custom_price AS price, i.bulk_qty, i.bulk_price, m.image_url, s.id AS store_id, s.shop_name,
               ROUND(({dist})::numeric, 2)::float8 AS distance_km, {rank} AS rank
        FROM store_inventory i
        JOIN master_products m ON m.id = i.master_product_id
        JOIN stores s ON s.id = i.store_id
        WHERE s.status='APPROVED' AND NOT s.suspended AND s.is_open AND i.in_stock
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
        s = await c.fetchrow(f"SELECT {STORE_PUBLIC} FROM stores WHERE id=$1 AND status='APPROVED' AND NOT suspended", store_id)
        if not s:
            raise HTTPException(404, T("store_not_found"))
        ulat, ulng = await _user_loc(c, uid)
        is_fav = bool(await c.fetchval("SELECT 1 FROM favorite_stores WHERE user_id=$1 AND store_id=$2", uid, store_id))
        conds, args = ["i.store_id=$1", "i.in_stock = TRUE"], [store_id]
        cond, rank = smart_search(q, "COALESCE(i.custom_name, m.name)", "m.brand", args)
        conds.append(cond)
        if category:
            args.append(category)
            conds.append(f"m.category = ${len(args)}")
        order = f"{rank}, name" if (q and q.strip()) else "m.category, name"
        rows = await c.fetch(
            f"""SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
                       m.mrp, i.custom_price AS price, i.bulk_qty, i.bulk_price, m.image_url, i.store_id, i.stock_qty
                FROM store_inventory i JOIN master_products m ON m.id = i.master_product_id
                WHERE {' AND '.join(conds)} ORDER BY {order} LIMIT 300""", *args)
        cats = await c.fetch(
            """SELECT DISTINCT m.category FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
               WHERE i.store_id=$1 AND i.in_stock ORDER BY 1""", store_id)
    sd = dict(s)
    dist = round(haversine_km(ulat, ulng, s["latitude"], s["longitude"]), 2)
    sd.update(distance_km=dist, delivery_charge=calc_charge(sd, dist), deliverable=dist <= sd["max_delivery_km"],
              eta_min=eta_minutes(sd.get("prep_minutes"), dist), is_fav=is_fav)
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
        s = await c.fetchrow("SELECT * FROM stores WHERE id=$1 AND status='APPROVED' AND NOT suspended", store_id)
        if not s:
            raise HTTPException(404, T("store_not_found"))
        ulat, ulng = await _user_loc(c, uid)
        kb = await c.fetchrow(
            """SELECT a.id, COALESCE(SUM(CASE e.kind WHEN 'CREDIT' THEN e.amount ELSE -e.amount END),0)::int AS balance
               FROM khata_accounts a LEFT JOIN khata_entries e ON e.account_id=a.id
               WHERE a.store_id=$1 AND a.user_id=$2 GROUP BY a.id""", store_id, uid)
        khata = {"has": bool(kb), "balance": kb["balance"] if kb else 0}
    dist = round(haversine_km(ulat, ulng, s["latitude"], s["longitude"]), 2)
    return {"shop_name": s["shop_name"], "is_open": s["is_open"], "distance_km": dist,
            "delivery_charge": calc_charge(s, dist), "deliverable": dist <= s["max_delivery_km"],
            "max_delivery_km": s["max_delivery_km"], "min_order_amount": s["min_order_amount"],
            "cod_enabled": s["cod_enabled"], "online_qr_enabled": s["online_qr_enabled"],
            "eta_min": eta_minutes(s["prep_minutes"], dist), "khata": khata}


# ------------------------------------------------------------------ orders (customer)
@app.post("/api/orders")
async def place_order(o: OrderIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            u = await c.fetchrow("SELECT * FROM users WHERE id=$1", uid)
            if not u or not profile_complete(u):
                raise HTTPException(400, T("profile_incomplete"))
            s = await c.fetchrow("SELECT * FROM stores WHERE id=$1 AND status='APPROVED' AND NOT suspended", o.store_id)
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
            if o.payment_pref == "KHATA" and not await c.fetchval(
                    "SELECT 1 FROM khata_accounts WHERE store_id=$1 AND user_id=$2", o.store_id, uid):
                raise HTTPException(400, T("no_khata"))
            dist = round(haversine_km(u["latitude"], u["longitude"], s["latitude"], s["longitude"]), 2)
            if dist > s["max_delivery_km"]:
                raise HTTPException(400, T("too_far", max=f"{s['max_delivery_km']:g}", dist=f"{dist:g}"))
            merged: dict = {}
            for it in o.items:
                merged[it.inventory_id] = merged.get(it.inventory_id, 0) + it.qty
            rows = await c.fetch(
                """SELECT i.id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.image_url,
                          i.custom_price AS price, i.in_stock, i.stock_qty, i.bulk_qty, i.bulk_price
                   FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
                   WHERE i.store_id=$1 AND i.id = ANY($2::bigint[]) ORDER BY i.id FOR UPDATE OF i""",
                o.store_id, list(merged.keys()))
            by_id = {r["id"]: r for r in rows}
            items, subtotal, bad, short, low = [], 0, [], [], []
            for inv_id, qty in merged.items():
                r = by_id.get(inv_id)
                if not r or not r["in_stock"]:
                    bad.append(r["name"] if r else f"item {inv_id}")
                    continue
                qty = min(qty, 50)
                if r["stock_qty"] is not None and qty > r["stock_qty"]:
                    short.append(f"{r['name']} ({r['stock_qty']})")
                    continue
                if r["stock_qty"] is not None:
                    left = r["stock_qty"] - qty
                    await c.execute("UPDATE store_inventory SET stock_qty=$2, in_stock=($2 > 0) WHERE id=$1", inv_id, left)
                    if left <= LOW_STOCK_AT:
                        low.append(f"{r['name']}: {left}")
                line = line_price(r["price"], qty, r["bulk_qty"], r["bulk_price"])
                subtotal += line
                items.append({"inventory_id": inv_id, "name": r["name"], "brand": r["brand"], "unit": r["unit"],
                              "price": r["price"], "qty": qty, "line_total": line, "image_url": r["image_url"]})
            if bad:
                raise HTTPException(409, T("out_of_stock_items", items=", ".join(bad)))
            if short:
                raise HTTPException(409, T("stock_short", items=", ".join(short)))
            if subtotal < s["min_order_amount"]:
                raise HTTPException(400, T("min_order", min=s['min_order_amount'], more=s['min_order_amount'] - subtotal))
            charge = calc_charge(s, dist)
            addr = (u["full_address"] or "").strip()
            extra = ", ".join(x for x in [u["landmark"], u["area_name"]] if x)
            address = (addr + (" | " + extra if extra else "")) if addr else (extra or "Location pin se")
            row = await c.fetchrow(
                """INSERT INTO orders (user_id, store_id, items_json, subtotal, delivery_charge, total_amount,
                       delivery_distance_km, payment_pref, customer_name, customer_phone, customer_address, note)
                   VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12) RETURNING *""",
                uid, o.store_id, items, subtotal, charge, subtotal + charge, dist, o.payment_pref,
                u["name"], u["phone"], address, (o.note or "").strip() or None)
    bg.add_task(push, s["user_id"], "NEW_ORDER", "new_order", order_id=row["id"], code=row["order_code"], total=row["total_amount"], name=u["name"])
    if low:
        bg.add_task(push, s["user_id"], "LOW_STOCK", "low_stock", items="; ".join(low[:4]))
    return dict(row)


async def restore_stock(row: dict):
    """Order cancel/reject hone par stock wapas (sirf jin items ka qty track hota hai)."""
    async with pool().acquire() as c:
        async with c.transaction():
            for it in (row.get("items_json") or []):
                if isinstance(it, dict) and it.get("inventory_id") and it.get("qty"):
                    await c.execute(
                        """UPDATE store_inventory SET stock_qty = stock_qty + $2,
                                  in_stock = CASE WHEN stock_qty = 0 THEN TRUE ELSE in_stock END
                           WHERE id=$1 AND store_id=$3 AND stock_qty IS NOT NULL""",
                        int(it["inventory_id"]), int(it["qty"]), row["store_id"])


_ORDER_WITH_STORE = """SELECT o.*, s.shop_name, s.phone AS store_phone,
                       (SELECT rv.rating FROM reviews rv WHERE rv.order_id = o.id) AS my_rating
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
                     store_id: Optional[int] = None, user_id: Optional[int] = None, conn=None) -> dict:
    """Atomic status change. Double-tap / race me 409 deta hai. conn do to usi transaction me chalta hai."""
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
    async def _run(c):
        row = await c.fetchrow(f"UPDATE orders SET {set_sql}, updated_at=now() WHERE {where} RETURNING *",
                               *params, *args)
        if not row:
            cur = await c.fetchval("SELECT order_status FROM orders WHERE id=$1", order_id)
            if cur is None:
                raise HTTPException(404, T("order_not_found"))
            raise HTTPException(409, T("order_status_changed", status=cur))
        return dict(row)
    if conn is not None:
        return await _run(conn)
    async with pool().acquire() as c:
        return await _run(c)


@app.post("/api/orders/{order_id}/cancel")
async def customer_cancel(order_id: int, b: CancelIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    row = await transition(order_id, ["PLACED", "ACCEPTED"], "order_status='CANCELLED', cancel_reason=$A1",
                           [b.reason], user_id=uid)
    await restore_stock(row)
    async with pool().acquire() as c:
        owner = await c.fetchval("SELECT user_id FROM stores WHERE id=$1", row["store_id"])
    bg.add_task(push, owner, "ORDER_CANCELLED", "order_cancelled", order_id=row["id"], code=row["order_code"])
    return row


@app.post("/api/orders/{order_id}/review")
async def review_order(order_id: int, b: ReviewIn, bg: BackgroundTasks, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        o = await c.fetchrow("SELECT id, store_id, order_code, order_status FROM orders WHERE id=$1 AND user_id=$2",
                             order_id, uid)
        if not o:
            raise HTTPException(404, T("order_not_found"))
        if o["order_status"] != "DELIVERED":
            raise HTTPException(409, T("review_not_delivered"))
        comment = (b.comment or "").strip() or None
        r = await c.fetchrow(
            """INSERT INTO reviews (order_id, store_id, user_id, rating, comment) VALUES ($1,$2,$3,$4,$5)
               ON CONFLICT (order_id) DO NOTHING RETURNING id""", order_id, o["store_id"], uid, b.rating, comment)
        if not r:
            raise HTTPException(409, T("review_exists"))
        owner = await c.fetchval("SELECT user_id FROM stores WHERE id=$1", o["store_id"])
    bg.add_task(push, owner, "NEW_REVIEW", "new_review", order_id=order_id, code=o["order_code"], stars=b.rating)
    return {"ok": True, "rating": b.rating}


@app.get("/api/stores/{store_id}/reviews")
async def store_reviews(store_id: int, limit: int = Query(default=30, ge=1, le=100), uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        agg = await c.fetchrow(
            "SELECT ROUND(AVG(rating)::numeric,1)::float8 AS avg, COUNT(*)::int AS n FROM reviews WHERE store_id=$1", store_id)
        rows = await c.fetch(
            """SELECT r.rating, r.comment, r.created_at, split_part(u.name, ' ', 1) AS user_name
               FROM reviews r JOIN users u ON u.id=r.user_id
               WHERE r.store_id=$1 ORDER BY r.created_at DESC LIMIT $2""", store_id, limit)
        dist = await c.fetch("SELECT rating, COUNT(*)::int AS n FROM reviews WHERE store_id=$1 GROUP BY rating", store_id)
    counts = {int(r["rating"]): r["n"] for r in dist}
    return {"rating_avg": agg["avg"], "rating_count": agg["n"],
            "distribution": [counts.get(i, 0) for i in (1, 2, 3, 4, 5)],
            "reviews": [dict(r) for r in rows]}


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
                      m.mrp, i.custom_price AS price, i.bulk_qty, i.bulk_price, i.stock_qty, m.image_url, i.store_id, i.in_stock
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


async def off_lookup(code: str, stats: Optional[list] = None) -> Optional[dict]:
    """providers.py: 9 APIs ek saath + Gemini AI + web image search (keys api_keys.env / Render env se)."""
    try:
        return await asyncio.wait_for(providers.lookup(code, stats), timeout=40)
    except Exception as e:  # noqa
        print("barcode lookup fail:", repr(e))
        if stats is not None:
            stats.append({"provider": "all", "ok": False, "error": type(e).__name__})
        return None


async def rehost_image(uid: int, info: dict) -> Optional[str]:
    """Web ki photo download -> chhoti JPEG -> apne /img/N par save (link kabhi na tute). Na ho paye to https link hi."""
    url = info.get("image_url")
    if not url or str(url).startswith("/img/"):
        return url
    if not storage.is_ready():
        return url if providers.https_url(url) else None
    res = await providers.fetch_small_image(url, info.get("image_candidates"))
    if not res:
        return url if providers.https_url(url) else None
    data, mime = res
    file_key = f"{uuid.uuid4().hex}.jpg"
    try:
        await run_in_threadpool(storage.upload_bytes, file_key, data, mime)
        async with pool().acquire() as c:
            await c.execute("INSERT INTO images (user_id, file_key) VALUES ($1,$2)", uid, file_key)
    except Exception as e:  # noqa
        print("rehost fail:", repr(e))
        return url if providers.https_url(url) else None
    return f"/img/{file_key}"


@app.get("/api/products/barcode/{code}")
async def by_barcode(code: str, s=Depends(owner_dep)):
    code = code.strip()
    if not BARCODE_RE.match(code):
        raise HTTPException(400, T("bad_barcode"))
    from_web = False
    stats: list = []
    async with pool().acquire() as c:
        m = await c.fetchrow("SELECT * FROM master_products WHERE barcode=$1", code)
    if not m:
        info = await off_lookup(code, stats)
        if info:
            info["image_url"] = await rehost_image(s["user_id"], info)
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
            img = await rehost_image(s["user_id"], info)
            async with pool().acquire() as c:
                m = await c.fetchrow("UPDATE master_products SET image_url=$2 WHERE id=$1 AND image_url IS NULL RETURNING *",
                                     m["id"], img) or m
    if not m:
        ok = [x for x in stats if not x.get("error")]      # jawab aaya (mila ya "nahi mila")
        bad = [x for x in stats if x.get("error")]          # timeout / network / block
        print("barcode not found", code, "providers ok:", len(ok), "failed:", len(bad))
        return {"found": False, "barcode": code, "checked": len(stats), "reachable": len(ok), "errors": len(bad)}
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


@app.get("/api/admin/barcode-test")
async def admin_barcode_test(code: str = Query(min_length=6, max_length=14), uid: int = Depends(admin_dep)):
    """Admin: har barcode API alag se chala ke dikhao (kaunsi key lagi, kaunsi chali, kitni der)."""
    if not BARCODE_RE.match(code):
        raise HTTPException(400, T("bad_barcode"))
    return await providers.debug_all(code)


@app.get("/api/admin/admins")
async def admin_list_admins(uid: int = Depends(admin_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch("SELECT email, added_at FROM admins ORDER BY added_at")
    return [dict(r) for r in rows]


class AdminEmailIn(Strict):
    email: str = Field(min_length=5, max_length=120, pattern=r"^[^@\s]+@[^@\s]+\.[^@\s]+$")


@app.post("/api/admin/admins")
async def admin_add_admin(b: AdminEmailIn, uid: int = Depends(admin_dep)):
    em = b.email.strip().lower()
    async with pool().acquire() as c:
        await c.execute("INSERT INTO admins (email) VALUES ($1) ON CONFLICT DO NOTHING", em)
    ADMIN_EMAILS.add(em)
    return {"ok": True}


@app.delete("/api/admin/admins/{email}")
async def admin_remove_admin(email: str, uid: int = Depends(admin_dep)):
    em = email.strip().lower()
    if em in _BUILTIN_ADMINS:
        raise HTTPException(400, "Built-in admin ko hata nahi sakte")
    async with pool().acquire() as c:
        await c.execute("DELETE FROM admins WHERE email=$1", em)
    ADMIN_EMAILS.discard(em)
    return {"ok": True}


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
                """INSERT INTO store_inventory (store_id, master_product_id, custom_price, custom_name, stock_qty, in_stock)
                   VALUES ($1,$2,$3,$4,$5,COALESCE($5 > 0, TRUE))
                   ON CONFLICT (store_id, master_product_id) DO UPDATE SET custom_price=EXCLUDED.custom_price,
                       custom_name=COALESCE(EXCLUDED.custom_name, store_inventory.custom_name),
                       stock_qty=EXCLUDED.stock_qty, in_stock=EXCLUDED.in_stock
                   RETURNING id, custom_price, in_stock""", s["id"], m["id"], b.custom_price,
                (b.custom_name or "").strip() or None, b.stock_qty)
    return dict(row)


@app.post("/api/inventory/new-product")
async def new_product(b: NewProductIn, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            m = None
            if b.barcode.startswith("MM"):
                # bina-barcode (haath se likha) saman: wahi naam+unit pehle se ho to wahi use karo, photo na ho to ab laga do
                m = await c.fetchrow(
                    """UPDATE master_products SET image_url = COALESCE(image_url, $3)
                       WHERE id = (SELECT id FROM master_products WHERE barcode LIKE 'MM%%'
                                   AND lower(name)=lower($1) AND lower(unit)=lower($2) ORDER BY (image_url IS NULL), id LIMIT 1)
                       RETURNING *""", b.name.strip(), b.unit.strip(), b.image_url)
            if m is None:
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


@app.get("/api/store/browse")
async def store_browse(s=Depends(owner_dep), q: Optional[str] = None, category: Optional[str] = None,
                       limit: int = 60, offset: int = 0):
    """'Add products' tab: catalog ka wo saman jo is dukaan me abhi nahi hai (photo wale pehle)."""
    limit = max(1, min(limit, 100)); offset = max(0, offset)
    args: list = [s["id"]]
    cond, rank = smart_search(q, "m.name", "m.brand", args)
    where = ["NOT EXISTS (SELECT 1 FROM store_inventory i WHERE i.store_id=$1 AND i.master_product_id=m.id)", cond]
    if category and category != "ALL":
        args.append(category)
        where.append(f"m.category=${len(args)}")
    order = f"{rank}, (m.image_url IS NULL), m.id" if (q and q.strip()) else "(m.image_url IS NULL), m.id"
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT m.id AS master_id, m.barcode, m.name, m.brand, m.unit, m.category, m.mrp, m.image_url
                FROM master_products m WHERE {" AND ".join(where)} ORDER BY {order}
                LIMIT {limit} OFFSET {offset}""", *args)
    _WANT_PHOTO.extend(r["master_id"] for r in rows if not r["image_url"])
    del _WANT_PHOTO[:-300]
    return [dict(r) for r in rows]


@app.post("/api/admin/catalog/fetch-images")
async def admin_fetch_catalog_images(limit: int = 15, admin_uid: int = Depends(admin_dep)):
    """Bina-photo wale catalog saman ki photo web se laao (SERPER/GOOGLE_CSE/BRAVE key chahiye) aur B2 par rakho."""
    limit = max(1, min(limit, 40))
    async with pool().acquire() as c:
        rows = await c.fetch(
            "SELECT id, name, brand, unit FROM master_products WHERE image_url IS NULL AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%') ORDER BY id LIMIT $1", limit)
    done = 0
    stats: list = []
    async with httpx.AsyncClient(timeout=10, follow_redirects=True) as cl:
        for r in rows:
            try:
                urls = await providers.find_images(cl, f"{r['brand'] or ''} {r['name']} {r['unit']}".strip(), stats)
            except Exception:
                urls = []
            if not urls:
                continue
            if await save_catalog_photo(r["id"], urls, admin_uid):
                done += 1
    async with pool().acquire() as c:
        left = await c.fetchval("SELECT count(*) FROM master_products WHERE image_url IS NULL AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%')")
    return {"filled": done, "tried": len(rows), "still_without_photo": left,
            "hint": None if done or not rows else "Search key (SERPER_API_KEY / GOOGLE_CSE / BRAVE) set nahi ya photo nahi mili"}


_IMG_JOB = {"running": False, "filled": 0, "tried": 0}


@app.post("/api/admin/catalog/fetch-images-all")
async def admin_fetch_images_all(retry: bool = False, admin_uid: int = Depends(admin_dep)):
    """Saare bina-photo catalog items ki photo background me laata hai (status: GET .../fetch-images-status)."""
    if _IMG_JOB["running"]:
        return {"started": False, **_IMG_JOB}
    _IMG_JOB.update(running=True, filled=0, tried=0)

    async def job():
        try:
            async with pool().acquire() as c:
                if retry:
                    await c.execute("UPDATE master_products SET photo_tries=0 WHERE image_url IS NULL")
                rows = await c.fetch("SELECT id, name, brand, unit FROM master_products WHERE image_url IS NULL AND photo_tries < 3 "
                                     "AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%') ORDER BY id")
            async with httpx.AsyncClient(timeout=10, follow_redirects=True) as cl:
                for i in range(0, len(rows), 4):
                    res = await asyncio.gather(*[_photo_one(cl, r, admin_uid) for r in rows[i:i + 4]], return_exceptions=True)
                    _IMG_JOB["tried"] += len(res)
                    _IMG_JOB["filled"] += sum(1 for x in res if x is True)
                    await asyncio.sleep(0.5)
        finally:
            _IMG_JOB["running"] = False

    asyncio.create_task(job())
    return {"started": True}


@app.get("/api/admin/catalog/fetch-images-status")
async def admin_fetch_images_status(admin_uid: int = Depends(admin_dep)):
    async with pool().acquire() as c:
        left = await c.fetchval("SELECT count(*) FROM master_products WHERE image_url IS NULL AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%')")
        gave_up = await c.fetchval("SELECT count(*) FROM master_products WHERE image_url IS NULL AND photo_tries >= 3 AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%')")
        have = await c.fetchval("SELECT count(*) FROM master_products WHERE image_url IS NOT NULL AND (barcode LIKE 'SD%' OR barcode LIKE 'SG%')")
    return {**_IMG_JOB, "have_photo": have, "still_without_photo": left, "gave_up_after_3_tries": gave_up}


@app.get("/api/inventory/me")
async def my_inventory(s=Depends(owner_dep), q: Optional[str] = None):
    args: list = [s["id"]]
    cond, rank = smart_search(q, "COALESCE(i.custom_name, m.name)", "m.brand", args)
    order = f"{rank}, i.in_stock DESC, name" if (q and q.strip()) else "i.in_stock DESC, name"
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.brand, m.unit, m.category,
                       m.mrp, i.custom_price AS price, i.in_stock, i.stock_qty, i.bulk_qty, i.bulk_price, m.image_url, m.barcode
                FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
                WHERE i.store_id=$1 AND {cond} ORDER BY {order} LIMIT 500""", *args)
    out = []
    for r in rows:
        d = dict(r)
        d["low_stock"] = d["stock_qty"] is not None and d["stock_qty"] <= LOW_STOCK_AT
        out.append(d)
    return out


@app.patch("/api/inventory/{inv_id}")
async def patch_inventory(inv_id: int, b: InventoryPatchIn, s=Depends(owner_dep)):
    data = b.model_dump(exclude_none=True)
    if "custom_name" in data:
        data["custom_name"] = data["custom_name"].strip()
        if len(data["custom_name"]) < 2:
            raise HTTPException(400, T("bad_name") if "bad_name" in M else "Naam kam se kam 2 akshar ka ho")
    clear = data.pop("clear_stock", False)
    if clear:
        data.pop("stock_qty", None)
        data["stock_qty"] = None
    elif "stock_qty" in data:
        data["in_stock"] = data["stock_qty"] > 0 and data.get("in_stock", True)   # qty 0 ho to in_stock=true nahi ho sakta
    if data.pop("clear_bulk", False):
        data.pop("bulk_qty", None); data.pop("bulk_price", None)
        data["bulk_qty"] = None; data["bulk_price"] = None
    elif ("bulk_qty" in data) != ("bulk_price" in data):
        raise HTTPException(400, T("bad_bulk"))
    elif "bulk_qty" in data:
        async with pool().acquire() as c:
            cur_price = await c.fetchval("SELECT custom_price FROM store_inventory WHERE id=$1 AND store_id=$2", inv_id, s["id"])
        if cur_price is None:
            raise HTTPException(404, T("item_not_found"))
        price = data.get("custom_price", cur_price)
        if data["bulk_price"] <= 0 or data["bulk_qty"] < 2 or data["bulk_price"] >= data["bulk_qty"] * price:
            raise HTTPException(400, T("bad_bulk"))
    if not data:
        raise HTTPException(400, T("nothing_changed"))
    sets = ", ".join(f"{k}=${i + 3}" for i, k in enumerate(data))
    async with pool().acquire() as c:
        row = await c.fetchrow(
            f"UPDATE store_inventory SET {sets} WHERE id=$1 AND store_id=$2 RETURNING id, custom_price, in_stock, stock_qty, bulk_qty, bulk_price",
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
    await restore_stock(row)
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
    on_khata = b.collected_via == "KHATA"
    if on_khata:
        # ek hi transaction: khata account lock -> order DELIVERED -> udhaar entry (sab ya kuch nahi)
        async with pool().acquire() as c:
            async with c.transaction():
                acc = await c.fetchrow(
                    """SELECT a.id FROM orders o JOIN khata_accounts a ON a.store_id=o.store_id AND a.user_id=o.user_id
                       WHERE o.id=$1 AND o.store_id=$2 FOR UPDATE OF a""", order_id, s["id"])
                if not acc:
                    raise HTTPException(400, T("store_no_khata"))
                row = await transition(order_id, ["OUT_FOR_DELIVERY"],
                                       "order_status='DELIVERED', payment_method=$A1", [b.collected_via],
                                       store_id=s["id"], conn=c)
                await c.execute(
                    """INSERT INTO khata_entries (account_id, kind, amount, order_id, note)
                       VALUES ($1,'CREDIT',$2,$3,$4) ON CONFLICT DO NOTHING""",
                    acc["id"], row["total_amount"], order_id, row["order_code"])
    else:
        row = await transition(order_id, ["OUT_FOR_DELIVERY"],
                               "order_status='DELIVERED', payment_status='PAID', payment_method=$A1, utr_number=$A2",
                               [b.collected_via, utr], store_id=s["id"])
    _notify_customer(bg, row, "order_delivered", total=row["total_amount"])
    return row


@app.get("/api/store/summary")
async def store_summary(days: int = Query(default=1, ge=1, le=90), s=Depends(owner_dep)):
    """Dukaandaar ka hisaab: aaj (ya pichhle N din) ki bikri, Cash vs UPI, top saman. Din = India time."""
    tz = "Asia/Kolkata"
    since = "((now() AT TIME ZONE 'Asia/Kolkata')::date - ($2::int - 1))"
    day_of = f"(updated_at AT TIME ZONE '{tz}')::date"
    async with pool().acquire() as c:
        tot = await c.fetchrow(
            f"""SELECT COUNT(*)::int AS orders, COALESCE(SUM(total_amount),0)::bigint AS sales,
                       COALESCE(SUM(subtotal),0)::bigint AS items_sales,
                       COALESCE(SUM(delivery_charge),0)::bigint AS delivery,
                       COALESCE(SUM(total_amount) FILTER (WHERE payment_method='CASH'),0)::bigint AS cash,
                       COALESCE(SUM(total_amount) FILTER (WHERE payment_method='UPI'),0)::bigint AS upi,
                       COALESCE(SUM(total_amount) FILTER (WHERE payment_method='KHATA'),0)::bigint AS khata,
                       COUNT(*) FILTER (WHERE payment_method='KHATA')::int AS khata_orders,
                       COUNT(*) FILTER (WHERE payment_method='CASH')::int AS cash_orders,
                       COUNT(*) FILTER (WHERE payment_method='UPI')::int AS upi_orders
                FROM orders WHERE store_id=$1 AND order_status='DELIVERED' AND {day_of} >= {since}""", s["id"], days)
        cancelled = await c.fetchval(
            f"SELECT COUNT(*)::int FROM orders WHERE store_id=$1 AND order_status='CANCELLED' AND {day_of} >= {since}",
            s["id"], days)
        active = await c.fetchval(
            "SELECT COUNT(*)::int FROM orders WHERE store_id=$1 AND order_status IN ('PLACED','ACCEPTED','OUT_FOR_DELIVERY')",
            s["id"])
        top = await c.fetch(
            f"""SELECT it->>'name' AS name, SUM((it->>'qty')::int)::int AS qty, SUM((it->>'line_total')::int)::bigint AS amount
                FROM orders o, jsonb_array_elements(o.items_json) it
                WHERE o.store_id=$1 AND o.order_status='DELIVERED' AND (o.updated_at AT TIME ZONE '{tz}')::date >= {since}
                GROUP BY 1 ORDER BY 3 DESC LIMIT 5""", s["id"], days)
        daily = await c.fetch(
            f"""SELECT {day_of} AS day, COUNT(*)::int AS orders, COALESCE(SUM(total_amount),0)::bigint AS sales
                FROM orders WHERE store_id=$1 AND order_status='DELIVERED' AND {day_of} >= {since}
                GROUP BY 1 ORDER BY 1 DESC""", s["id"], days)
        low = await c.fetch(
            """SELECT i.id AS inventory_id, COALESCE(i.custom_name, m.name) AS name, m.unit, i.stock_qty
               FROM store_inventory i JOIN master_products m ON m.id=i.master_product_id
               WHERE i.store_id=$1 AND i.stock_qty IS NOT NULL AND i.stock_qty <= $2 ORDER BY i.stock_qty, name LIMIT 30""",
            s["id"], LOW_STOCK_AT)
        rating = await c.fetchrow("SELECT ROUND(AVG(rating)::numeric,1)::float8 AS avg, COUNT(*)::int AS n FROM reviews WHERE store_id=$1", s["id"])
        khata_pending = await c.fetchval(
            """SELECT COALESCE(SUM(CASE e.kind WHEN 'CREDIT' THEN e.amount ELSE -e.amount END),0)::bigint
               FROM khata_accounts a JOIN khata_entries e ON e.account_id=a.id WHERE a.store_id=$1""", s["id"])
    return {"days": days, "totals": dict(tot), "cancelled": cancelled, "active_orders": active,
            "top_products": [dict(r) for r in top], "daily": [dict(r) for r in daily],
            "low_stock": [dict(r) for r in low], "low_stock_at": LOW_STOCK_AT,
            "khata_pending": khata_pending,
            "rating_avg": rating["avg"], "rating_count": rating["n"]}


# ------------------------------------------------------------------ favourite shops
@app.get("/api/favorites")
async def list_favorites(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch("SELECT store_id FROM favorite_stores WHERE user_id=$1 ORDER BY created_at DESC", uid)
    return [r["store_id"] for r in rows]


@app.post("/api/favorites/{store_id}")
async def add_favorite(store_id: int, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        if not await c.fetchval("SELECT 1 FROM stores WHERE id=$1 AND status='APPROVED'", store_id):
            raise HTTPException(404, T("store_not_found"))
        await c.execute("INSERT INTO favorite_stores (user_id, store_id) VALUES ($1,$2) ON CONFLICT DO NOTHING", uid, store_id)
    return {"ok": True, "is_fav": True}


@app.delete("/api/favorites/{store_id}")
async def remove_favorite(store_id: int, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        await c.execute("DELETE FROM favorite_stores WHERE user_id=$1 AND store_id=$2", uid, store_id)
    return {"ok": True, "is_fav": False}


# ------------------------------------------------------------------ khata book (udhaar)
_KHATA_BAL = "COALESCE(SUM(CASE e.kind WHEN 'CREDIT' THEN e.amount ELSE -e.amount END),0)::int"


@app.post("/api/store/khata")
async def khata_add(b: KhataAddIn, bg: BackgroundTasks, s=Depends(owner_dep)):
    digits = re.sub(r"\D", "", b.phone)[-10:]
    async with pool().acquire() as c:
        u = await c.fetchrow("SELECT id, name, phone FROM users WHERE phone=$1 AND NOT blocked ORDER BY id LIMIT 1", digits)
        if not u:
            raise HTTPException(404, T("khata_user_none"))
        if u["id"] == s["user_id"]:
            raise HTTPException(400, T("khata_self"))
        row = await c.fetchrow(
            """INSERT INTO khata_accounts (store_id, user_id) VALUES ($1,$2)
               ON CONFLICT (store_id, user_id) DO UPDATE SET store_id=EXCLUDED.store_id RETURNING id, (xmax = 0) AS created""",
            s["id"], u["id"])
    if row["created"]:
        bg.add_task(push, u["id"], "KHATA", "khata_added", shop=s["shop_name"])
    return {"id": row["id"], "user_id": u["id"], "name": u["name"], "phone": u["phone"], "balance": 0, "created": row["created"]}


@app.get("/api/store/khata")
async def khata_list(s=Depends(owner_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT a.id, a.user_id, u.name, u.phone, {_KHATA_BAL} AS balance, MAX(e.created_at) AS last_at
                FROM khata_accounts a JOIN users u ON u.id=a.user_id LEFT JOIN khata_entries e ON e.account_id=a.id
                WHERE a.store_id=$1 GROUP BY a.id, u.name, u.phone ORDER BY balance DESC, u.name""", s["id"])
    out = [dict(r) for r in rows]
    return {"accounts": out, "total_due": sum(max(r["balance"], 0) for r in out)}


async def _khata_owned(c, acc_id: int, store_id: int):
    a = await c.fetchrow(
        f"""SELECT a.id, a.user_id, u.name, u.phone, {_KHATA_BAL} AS balance
            FROM khata_accounts a JOIN users u ON u.id=a.user_id LEFT JOIN khata_entries e ON e.account_id=a.id
            WHERE a.id=$1 AND a.store_id=$2 GROUP BY a.id, u.name, u.phone""", acc_id, store_id)
    if not a:
        raise HTTPException(404, T("khata_not_found"))
    return a


@app.get("/api/store/khata/{acc_id}")
async def khata_detail(acc_id: int, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        a = await _khata_owned(c, acc_id, s["id"])
        rows = await c.fetch("SELECT id, kind, amount, note, order_id, created_at FROM khata_entries WHERE account_id=$1 ORDER BY id DESC LIMIT 200", acc_id)
    return {"account": dict(a), "entries": [dict(r) for r in rows]}


@app.post("/api/store/khata/{acc_id}/entry")
async def khata_entry(acc_id: int, b: KhataEntryIn, bg: BackgroundTasks, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            await c.execute("SELECT 1 FROM khata_accounts WHERE id=$1 AND store_id=$2 FOR UPDATE", acc_id, s["id"])
            a = await _khata_owned(c, acc_id, s["id"])
            if b.kind == "PAYMENT" and b.amount > a["balance"]:
                raise HTTPException(400, T("khata_over", bal=max(a["balance"], 0)))
            await c.execute("INSERT INTO khata_entries (account_id, kind, amount, note) VALUES ($1,$2,$3,$4)",
                            acc_id, b.kind, b.amount, (b.note or "").strip() or None)
    bal = a["balance"] + (b.amount if b.kind == "CREDIT" else -b.amount)
    bg.add_task(push, a["user_id"], "KHATA", "khata_entry", shop=s["shop_name"], amount=b.amount, bal=bal,
                what=("credit" if b.kind == "CREDIT" else "paid"))
    return {"ok": True, "balance": bal}


@app.delete("/api/store/khata/{acc_id}")
async def khata_remove(acc_id: int, s=Depends(owner_dep)):
    async with pool().acquire() as c:
        async with c.transaction():
            await c.fetchval("SELECT id FROM khata_accounts WHERE id=$1 AND store_id=$2 FOR UPDATE", acc_id, s["id"])
            a = await _khata_owned(c, acc_id, s["id"])
            pending = await c.fetchval(
                """SELECT 1 FROM orders WHERE store_id=$1 AND user_id=(SELECT user_id FROM khata_accounts WHERE id=$2)
                   AND payment_pref='KHATA' AND order_status IN ('PLACED','ACCEPTED','OUT_FOR_DELIVERY') LIMIT 1""",
                s["id"], acc_id)
            if a["balance"] != 0 or pending:
                raise HTTPException(400, T("khata_not_zero", bal=a["balance"]))
            await c.execute("DELETE FROM khata_accounts WHERE id=$1", acc_id)
    return {"ok": True}


@app.get("/api/khata")
async def my_khatas(uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        rows = await c.fetch(
            f"""SELECT a.id, a.store_id, st.shop_name, st.phone AS store_phone, {_KHATA_BAL} AS balance
                FROM khata_accounts a JOIN stores st ON st.id=a.store_id LEFT JOIN khata_entries e ON e.account_id=a.id
                WHERE a.user_id=$1 GROUP BY a.id, st.shop_name, st.phone ORDER BY balance DESC""", uid)
    return [dict(r) for r in rows]


@app.get("/api/khata/{acc_id}")
async def my_khata_detail(acc_id: int, uid: int = Depends(uid_dep)):
    async with pool().acquire() as c:
        a = await c.fetchrow(
            f"""SELECT a.id, a.store_id, st.shop_name, st.phone AS store_phone, {_KHATA_BAL} AS balance
                FROM khata_accounts a JOIN stores st ON st.id=a.store_id LEFT JOIN khata_entries e ON e.account_id=a.id
                WHERE a.id=$1 AND a.user_id=$2 GROUP BY a.id, st.shop_name, st.phone""", acc_id, uid)
        if not a:
            raise HTTPException(404, T("khata_not_found"))
        rows = await c.fetch("SELECT id, kind, amount, note, created_at FROM khata_entries WHERE account_id=$1 ORDER BY id DESC LIMIT 200", acc_id)
    return {"account": dict(a), "entries": [dict(r) for r in rows]}


# ------------------------------------------------------------------ dukaan ka time (auto open/close) + daily report
IST = datetime.timezone(datetime.timedelta(hours=5, minutes=30))
_last_sweep = 0.0
REPORT_HOUR = int(os.environ.get("DAILY_REPORT_HOUR", "22"))


async def sweep_hours() -> dict:
    """closes_at ke baad is_open=false, opens_at par true (har din ek baar; owner baad me khud badle to wo chalega)."""
    now = datetime.datetime.now(IST)
    t, today = now.time().replace(tzinfo=None), now.date()
    async with pool().acquire() as c:
        closed = await c.fetch(
            """UPDATE stores SET is_open=FALSE, auto_closed_on=$2
               WHERE status='APPROVED' AND is_open AND closes_at IS NOT NULL AND $1 >= closes_at
                 AND auto_closed_on IS DISTINCT FROM $2 RETURNING user_id""", t, today)
        opened = await c.fetch(
            """UPDATE stores SET is_open=TRUE, auto_opened_on=$2
               WHERE status='APPROVED' AND NOT suspended AND NOT is_open AND opens_at IS NOT NULL AND $1 >= opens_at
                 AND (closes_at IS NULL OR $1 < closes_at) AND auto_opened_on IS DISTINCT FROM $2
                 AND (cod_enabled OR (online_qr_enabled AND upi_id IS NOT NULL)) RETURNING user_id""", t, today)
    for r in closed:
        await push(r["user_id"], "AUTO_CLOSE", "auto_close")
    for r in opened:
        await push(r["user_id"], "AUTO_OPEN", "auto_open")
    return {"closed": len(closed), "opened": len(opened)}


async def maybe_sweep():
    global _last_sweep
    if time.monotonic() - _last_sweep < 30:
        return
    _last_sweep = time.monotonic()
    try:
        await sweep_hours()
    except Exception as e:  # noqa
        print("sweep error:", repr(e))


async def build_daily_report() -> tuple[str, str]:
    today = datetime.datetime.now(IST).date()
    async with pool().acquire() as c:
        o = await c.fetchrow(
            """SELECT COUNT(*)::int AS placed,
                      COUNT(*) FILTER (WHERE order_status='DELIVERED')::int AS delivered,
                      COUNT(*) FILTER (WHERE order_status='CANCELLED')::int AS cancelled,
                      COALESCE(SUM(total_amount) FILTER (WHERE order_status='DELIVERED'),0)::bigint AS sales
               FROM orders WHERE (created_at AT TIME ZONE 'Asia/Kolkata')::date = $1""", today)
        users = await c.fetchval("SELECT COUNT(*)::int FROM users WHERE (created_at AT TIME ZONE 'Asia/Kolkata')::date=$1", today)
        shops = await c.fetchval("SELECT COUNT(*)::int FROM stores WHERE (created_at AT TIME ZONE 'Asia/Kolkata')::date=$1", today)
        pending = await c.fetchval("SELECT COUNT(*)::int FROM stores WHERE status='PENDING'")
        support = await c.fetchval("SELECT COUNT(*)::int FROM support_messages WHERE status='OPEN'")
        top = await c.fetch(
            """SELECT s.shop_name, COUNT(*)::int AS n, COALESCE(SUM(o.total_amount),0)::bigint AS amt
               FROM orders o JOIN stores s ON s.id=o.store_id
               WHERE o.order_status='DELIVERED' AND (o.created_at AT TIME ZONE 'Asia/Kolkata')::date=$1
               GROUP BY s.shop_name ORDER BY amt DESC LIMIT 5""", today)
    lines = [f"MohallaMart - daily report ({today:%d %b %Y})", "",
             f"Orders placed: {o['placed']}", f"Delivered: {o['delivered']}   Cancelled: {o['cancelled']}",
             f"Sales (delivered): Rs {o['sales']}", "",
             f"New users today: {users}", f"New shops today: {shops}",
             f"Shops waiting for approval: {pending}", f"Open support messages: {support}"]
    if top:
        lines += ["", "Top shops today:"] + [f"- {r['shop_name']}: {r['n']} orders, Rs {r['amt']}" for r in top]
    return f"MohallaMart daily report - {today:%d %b}", "\n".join(lines)


async def send_daily_report(force: bool = False) -> bool:
    today = datetime.datetime.now(IST).date().isoformat()
    async with pool().acquire() as c:
        last = await c.fetchval("SELECT value FROM app_state WHERE key='report_date'")
        if last == today and not force:
            return False
    if not ADMIN_EMAILS:
        return False
    subject, body = await build_daily_report()
    sent = 0
    for em in sorted(ADMIN_EMAILS):
        try:
            if await send_email(em, subject, body) is not False:
                sent += 1
        except Exception as e:  # noqa
            print("daily report email fail:", repr(e))
    if sent and not force:       # sirf nightly report 'bhej diya' mark hota hai, wo bhi email jaane ke baad
        async with pool().acquire() as c:
            await c.execute("INSERT INTO app_state (key, value) VALUES ('report_date',$1) ON CONFLICT (key) DO UPDATE SET value=$1", today)
    return bool(sent)


async def _background_loop():
    while True:
        try:
            await asyncio.sleep(60)
            await sweep_hours()
            if datetime.datetime.now(IST).hour >= REPORT_HOUR:
                await send_daily_report()
        except asyncio.CancelledError:
            raise
        except Exception as e:  # noqa
            print("background loop error:", repr(e))


@app.post("/api/admin/daily-report")
async def admin_daily_report(uid: int = Depends(admin_dep)):
    """Abhi ka report admin ko email + app me text bhi wapas."""
    subject, body = await build_daily_report()
    sent = await send_daily_report(force=True)
    return {"subject": subject, "body": body, "emailed": sent}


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
            """SELECT id, category, order_code, message, status, created_at, admin_reply, replied_at FROM support_messages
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
                      s.suspended, s.suspended_reason,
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
            """SELECT u.id, u.name, u.email, u.phone, u.area_name, u.created_at, u.blocked, u.blocked_reason,
                      s.id AS store_id, s.suspended AS store_suspended,
                      (SELECT COUNT(*) FROM orders o WHERE o.user_id=u.id) AS order_count,
                      s.status AS store_status, s.shop_name
               FROM users u LEFT JOIN stores s ON s.user_id=u.id
               ORDER BY u.created_at DESC LIMIT $1 OFFSET $2""", limit, offset)
    return [dict(r) for r in rows]


@app.post("/api/admin/users/{user_id}/block")
async def admin_block_user(user_id: int, b: BlockIn, admin: int = Depends(admin_dep)):
    async with pool().acquire() as c:
        email = await c.fetchval("SELECT email FROM users WHERE id=$1", user_id)
        if email is None:
            raise HTTPException(404, T("user_not_found"))
        if user_id == admin or is_admin_email(email):
            raise HTTPException(400, T("cant_block_admin"))
        await c.execute("UPDATE users SET blocked=TRUE, blocked_reason=$2, fcm_token=NULL WHERE id=$1", user_id, b.reason)
        # dukaandaar block ho to uski dukaan bhi band (naye order na aayein)
        await c.execute("UPDATE stores SET suspended=TRUE, suspended_reason=COALESCE(suspended_reason,'owner blocked'), is_open=FALSE WHERE user_id=$1", user_id)
    BLOCKED.add(user_id)
    return {"ok": True, "blocked": True}


@app.post("/api/admin/users/{user_id}/unblock")
async def admin_unblock_user(user_id: int, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        res = await c.execute("UPDATE users SET blocked=FALSE, blocked_reason=NULL WHERE id=$1", user_id)
    if res.endswith("0"):
        raise HTTPException(404, T("user_not_found"))
    BLOCKED.discard(user_id)
    return {"ok": True, "blocked": False}


@app.post("/api/admin/stores/{store_id}/suspend")
async def admin_suspend_store(store_id: int, b: BlockIn, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        res = await c.execute("UPDATE stores SET suspended=TRUE, suspended_reason=$2, is_open=FALSE WHERE id=$1",
                              store_id, b.reason)
    if res.endswith("0"):
        raise HTTPException(404, T("store_not_found"))
    return {"ok": True, "suspended": True}


@app.post("/api/admin/stores/{store_id}/unsuspend")
async def admin_unsuspend_store(store_id: int, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        res = await c.execute("UPDATE stores SET suspended=FALSE, suspended_reason=NULL WHERE id=$1", store_id)
    if res.endswith("0"):
        raise HTTPException(404, T("store_not_found"))
    return {"ok": True, "suspended": False}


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
            """SELECT m.id, m.category, m.order_code, m.message, m.status, m.created_at, m.admin_reply,
                      u.name AS user_name, u.email AS user_email, u.phone AS user_phone
               FROM support_messages m JOIN users u ON u.id=m.user_id
               WHERE m.status=$1 ORDER BY m.created_at DESC LIMIT $2""", status, limit)
    return [dict(r) for r in rows]


class SupportReplyIn(Strict):
    text: str = Field(min_length=2, max_length=1000)


@app.post("/api/admin/support/{msg_id}/reply")
async def admin_support_reply(msg_id: int, b: SupportReplyIn, bg: BackgroundTasks, _=Depends(admin_dep)):
    """Admin app se jawab: user ko push + support chat me dikhta hai; message DONE ho jata hai."""
    async with pool().acquire() as c:
        row = await c.fetchrow(
            """UPDATE support_messages SET admin_reply=$2, replied_at=now(), status='DONE'
               WHERE id=$1 RETURNING user_id""", msg_id, b.text.strip())
    if not row:
        raise HTTPException(404, T("support_not_found"))
    bg.add_task(push, row["user_id"], "SUPPORT_REPLY", "support_reply", text=b.text.strip()[:140])
    return {"ok": True}


@app.post("/api/admin/support/{msg_id}/done")
async def admin_support_done(msg_id: int, _=Depends(admin_dep)):
    async with pool().acquire() as c:
        res = await c.execute("UPDATE support_messages SET status='DONE' WHERE id=$1", msg_id)
    if res.endswith("0"):
        raise HTTPException(404, T("support_not_found"))
    return {"ok": True}
