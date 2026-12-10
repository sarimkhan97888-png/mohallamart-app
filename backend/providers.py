"""
Barcode -> product details + photo. Kai free + keyed APIs ek saath, fallback chain.

Keys kahan se aati hain (is order me): 1) Render Environment variables  2) /etc/secrets/api_keys.env (Render "Secret Files")
3) backend/api_keys.env (local; GitHub par mat daalna - .gitignore me hai).
Koi key na ho to us API ko chhod diya jata hai, baaki chalte rehte hain.
"""
import asyncio
import io
import ipaddress
import json
import os
import re
import socket
import time
from pathlib import Path
from typing import Optional
from urllib.parse import urlparse

import httpx

UA = "MohallaMart/2.2 (kirana app)"
HERE = Path(__file__).resolve().parent
KEY_NAMES = [
    "UPCITEMDB_KEY", "BARCODELOOKUP_KEY", "GOUPC_KEY", "EANSEARCH_TOKEN", "UPCDATABASE_KEY", "SPOONACULAR_KEY",
    "GEMINI_API_KEY", "SERPER_API_KEY", "GOOGLE_CSE_KEY", "GOOGLE_CSE_CX", "BRAVE_API_KEY", "GEMINI_MODEL",
    "B2_ENDPOINT_URL", "B2_KEY_ID", "B2_APP_KEY", "B2_BUCKET_NAME",
]


def _load_file(p: Path) -> dict:
    out = {}
    try:
        for line in p.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            out[k.strip()] = v.strip().strip('"').strip("'")
    except Exception:
        pass
    return out


_FILE_KEYS: dict = {}
for _p in (Path("/etc/secrets/api_keys.env"), HERE / "api_keys.env"):
    if _p.exists():
        for _k, _v in _load_file(_p).items():
            _FILE_KEYS.setdefault(_k, _v)


try:
    from config_keys import KEYS as _CODE_KEYS     # seedhe code me likhi keys (config_keys.py)
except Exception:
    _CODE_KEYS = {}


def key(name: str) -> str:
    return str(os.environ.get(name) or _FILE_KEYS.get(name) or _CODE_KEYS.get(name) or "").strip()


def keys_status() -> dict:
    """Kaunsi key lagi hai (value kabhi nahi dikhate)."""
    return {n: bool(key(n)) for n in KEY_NAMES if n != "GEMINI_MODEL"}


# ---------------------------------------------------------------- helpers
UNIT_RE = re.compile(r"(\d+(?:[.,]\d+)?)\s*(kg|kgs|g|gm|gms|gram|grams|ml|l|ltr|litre|liter|pcs|pc|pack)\b", re.I)
CATEGORY_HINTS = [
    ("Tel-Ghee", ("oil", "ghee", "vanaspati", "mustard oil", "sunflower")),
    ("Doodh-Dairy", ("milk", "dairy", "cheese", "butter", "curd", "yogurt", "yoghurt", "paneer", "cream")),
    ("Cold Drink", ("beverage", "drink", "soda", "juice", "cola", "water", "squash")),
    ("Biscuit-Snacks", ("biscuit", "cookie", "snack", "chips", "crisps", "namkeen", "wafer", "cracker", "chocolate", "candy", "sweet", "confectionery", "noodle", "pasta")),
    ("Masale", ("spice", "masala", "condiment", "seasoning", "salt", "sauce", "pickle", "herb")),
    ("Atta-Dal-Chawal", ("flour", "atta", "rice", "pulse", "lentil", "dal", "cereal", "grain", "wheat", "legume", "sugar")),
    ("Sabun-Safai", ("soap", "detergent", "cleaning", "cleaner", "dishwash", "laundry", "household")),
    ("Personal Care", ("shampoo", "cosmetic", "hygiene", "toothpaste", "body", "hair", "skin", "beauty", "personal", "deodorant")),
]


def https_url(u) -> Optional[str]:
    return u if isinstance(u, str) and u.startswith("https://") and len(u) < 300 else None


def guess_category(text: str) -> str:
    t = (text or "").lower()
    for cat, words in CATEGORY_HINTS:
        if any(w in t for w in words):
            return cat
    return "Anya"


def make(name, brand=None, unit=None, image=None, cat_text="", source="") -> Optional[dict]:
    name = re.sub(r"\s+", " ", (name or "")).strip()
    if len(name) < 2 or name.isdigit():
        return None
    brand = re.sub(r"\s+", " ", (brand or "")).strip() or None
    if brand and brand.lower() not in name.lower():
        name = f"{brand} {name}"
    unit = (unit or "").strip()
    if not unit:
        m = UNIT_RE.search(name)
        unit = m.group(0) if m else "1 pc"
    return {"name": name[:150], "brand": brand[:80] if brand else None, "unit": unit[:40],
            "image_url": https_url(image), "category": guess_category(f"{cat_text} {name}"), "source": source}


def code_variants(code: str) -> list:
    out = [code]
    if code.isdigit():
        if len(code) < 13:
            out.append(code.zfill(13))
        elif len(code) == 13 and code.startswith("0"):
            out.append(code[1:])
    return out[:2]


# ---------------------------------------------------------------- providers (har ek: async fn(cl, code) -> dict|None)
OFF_FIELDS = ("product_name,product_name_en,product_name_hi,generic_name,brands,quantity,image_front_small_url,"
              "image_front_url,image_small_url,image_thumb_url,image_url,selected_images,categories_tags,categories")


def _off_image(p: dict) -> Optional[str]:
    for k in ("image_front_url", "image_front_small_url", "image_url", "image_small_url", "image_thumb_url"):
        u = https_url(p.get(k))
        if u:
            return u
    sel = p.get("selected_images")
    if isinstance(sel, dict) and isinstance(sel.get("front"), dict):
        for kind in ("display", "small", "thumb"):
            d = sel["front"].get(kind)
            if isinstance(d, dict):
                for u in d.values():
                    if https_url(u):
                        return u
    return None


def parse_off(j, source="off") -> Optional[dict]:
    if not isinstance(j, dict) or j.get("status") != 1:
        return None
    p = j.get("product") or {}
    name = (p.get("product_name") or p.get("product_name_en") or p.get("generic_name") or p.get("product_name_hi") or "").strip()
    brand = (p.get("brands") or "").split(",")[0].strip()
    cats = " ".join(p.get("categories_tags") or []) + " " + (p.get("categories") or "")
    return make(name, brand, p.get("quantity"), _off_image(p), cats, source)


def _off(base: str, label: str):
    async def run(cl, code):
        r = await cl.get(f"{base}/api/v2/product/{code}.json", params={"fields": OFF_FIELDS})
        return parse_off(r.json(), label) if r.status_code == 200 else None
    return run


async def upcitemdb(cl, code):
    if not code.isdigit():
        return None
    k = key("UPCITEMDB_KEY")
    if k:
        r = await cl.get("https://api.upcitemdb.com/prod/v1/lookup", params={"upc": code},
                         headers={"user_key": k, "key_type": "3scale"})
    else:
        r = await cl.get("https://api.upcitemdb.com/prod/trial/lookup", params={"upc": code})
    if r.status_code != 200:
        return None
    items = (r.json() or {}).get("items") or []
    if not items or not isinstance(items[0], dict):
        return None
    it = items[0]
    img = next((u for u in (https_url(x) for x in (it.get("images") or [])) if u), None)
    return make(it.get("title"), it.get("brand"), it.get("size"), img, it.get("category") or "", "upcitemdb")


async def barcodelookup(cl, code):
    k = key("BARCODELOOKUP_KEY")
    if not k:
        return None
    r = await cl.get("https://api.barcodelookup.com/v3/products", params={"barcode": code, "formatted": "y", "key": k})
    if r.status_code != 200:
        return None
    ps = (r.json() or {}).get("products") or []
    if not ps:
        return None
    p = ps[0]
    img = next((u for u in (https_url(x) for x in (p.get("images") or [])) if u), None)
    return make(p.get("title") or p.get("product_name"), p.get("brand"), p.get("size") or p.get("weight"), img,
                p.get("category") or "", "barcodelookup")


async def goupc(cl, code):
    k = key("GOUPC_KEY")
    if not k:
        return None
    r = await cl.get(f"https://go-upc.com/api/v1/code/{code}", headers={"Authorization": f"Bearer {k}"})
    if r.status_code != 200:
        return None
    p = (r.json() or {}).get("product") or {}
    return make(p.get("name"), p.get("brand"), None, p.get("imageUrl"), p.get("category") or "", "goupc")


async def eansearch(cl, code):
    k = key("EANSEARCH_TOKEN")
    if not k:
        return None
    r = await cl.get("https://api.ean-search.org/api", params={"token": k, "op": "barcode-lookup", "ean": code, "format": "json", "language": 1})
    if r.status_code != 200:
        return None
    j = r.json()
    p = j[0] if isinstance(j, list) and j else j
    if not isinstance(p, dict) or not p.get("name"):
        return None
    return make(p.get("name"), None, None, None, p.get("categoryName") or "", "eansearch")


async def upcdatabase(cl, code):
    k = key("UPCDATABASE_KEY")
    if not k:
        return None
    r = await cl.get(f"https://api.upcdatabase.org/product/{code}", headers={"Authorization": f"Bearer {k}"})
    if r.status_code != 200:
        return None
    p = r.json() or {}
    if not p.get("success", True):
        return None
    return make(p.get("title") or p.get("alias"), p.get("brand"), p.get("size"), None, p.get("category") or "", "upcdatabase")


async def spoonacular(cl, code):
    k = key("SPOONACULAR_KEY")
    if not k or not code.isdigit():
        return None
    r = await cl.get(f"https://api.spoonacular.com/food/products/upc/{code}", params={"apiKey": k})
    if r.status_code != 200:
        return None
    p = r.json() or {}
    if p.get("status") == "failure":
        return None
    return make(p.get("title"), p.get("brand"), None, p.get("image"), p.get("category") or "", "spoonacular")


# Gemini + Google Search: Indian products ke liye sabse kaam ka (EAN 890...)
async def gemini_lookup(cl, code) -> Optional[dict]:
    k = key("GEMINI_API_KEY")
    if not k:
        return None
    model = key("GEMINI_MODEL") or "gemini-2.5-flash"
    prompt = (f"Barcode (EAN/UPC) {code}. Use web search to identify the exact retail product sold with this barcode "
              "(likely the Indian market). Reply with ONLY one JSON object, no markdown: "
              '{"found": true/false, "name": "product name without brand", "brand": "", "unit": "pack size like 500 g or 1 L", '
              '"category": "short category word", "confidence": 0.0-1.0}. '
              "If you cannot find a product whose barcode is exactly this, return found=false. Never guess.")
    body = {"contents": [{"parts": [{"text": prompt}]}], "tools": [{"google_search": {}}],
            "generationConfig": {"temperature": 0}}
    r = await cl.post(f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent",
                      headers={"x-goog-api-key": k}, json=body, timeout=25)
    if r.status_code != 200:
        return None
    try:
        text = "".join(p.get("text", "") for p in r.json()["candidates"][0]["content"]["parts"])
    except Exception:
        return None
    m = re.search(r"\{.*\}", text, re.S)
    if not m:
        return None
    try:
        j = json.loads(m.group(0))
    except Exception:
        return None
    if not j.get("found") or float(j.get("confidence") or 0) < 0.6:
        return None
    out = make(j.get("name"), j.get("brand"), j.get("unit"), None, j.get("category") or "", "gemini")
    if out:
        out["ai"] = True
    return out


PROVIDERS = [  # (naam, fn) - merge me isi order ki priority
    ("openfoodfacts", _off("https://world.openfoodfacts.org", "openfoodfacts")),
    ("barcodelookup", barcodelookup),
    ("goupc", goupc),
    ("upcitemdb", upcitemdb),
    ("eansearch", eansearch),
    ("upcdatabase", upcdatabase),
    ("spoonacular", spoonacular),
    ("openbeautyfacts", _off("https://world.openbeautyfacts.org", "openbeautyfacts")),
    ("openproductsfacts", _off("https://world.openproductsfacts.org", "openproductsfacts")),
]


async def _safe(name, fn, cl, code, stats):
    t = time.monotonic()
    try:
        res = await asyncio.wait_for(fn(cl, code), timeout=9)
        stats.append({"provider": name, "code": code, "ok": bool(res), "ms": int((time.monotonic() - t) * 1000),
                      "name": (res or {}).get("name"), "has_image": bool((res or {}).get("image_url"))})
        return res
    except Exception as e:
        stats.append({"provider": name, "code": code, "ok": False, "ms": int((time.monotonic() - t) * 1000),
                      "error": type(e).__name__})
        return None


def merge(results: list) -> Optional[dict]:
    found = [r for r in results if r]
    if not found:
        return None
    best = dict(found[0])
    best["sources"] = [r["source"] for r in found]
    if not best.get("image_url"):
        best["image_url"] = next((r["image_url"] for r in found if r.get("image_url")), None)
    if best.get("unit") == "1 pc":
        best["unit"] = next((r["unit"] for r in found if r.get("unit") and r["unit"] != "1 pc"), "1 pc")
    if best.get("category") == "Anya":
        best["category"] = next((r["category"] for r in found if r.get("category") and r["category"] != "Anya"), "Anya")
    if not best.get("brand"):
        best["brand"] = next((r["brand"] for r in found if r.get("brand")), None)
    return best


async def lookup(code: str, stats: Optional[list] = None) -> Optional[dict]:
    """Sab APIs ek saath -> merge. Naam na mile to Gemini (AI + web search). Photo na mile to image search."""
    stats = stats if stats is not None else []
    async with httpx.AsyncClient(timeout=8, follow_redirects=True, headers={"User-Agent": UA}) as cl:
        variants = code_variants(code)
        jobs = [_safe(n, fn, cl, v, stats) for v in variants for n, fn in PROVIDERS]
        results = await asyncio.gather(*jobs)
        info = merge(list(results))
        if not info:
            info = await _safe("gemini", gemini_lookup, cl, code, stats)
            if info:
                info["sources"] = ["gemini"]
        if info and not info.get("image_url"):
            urls = await find_images(cl, f"{info.get('brand') or ''} {info['name']} {info.get('unit') if info.get('unit') != '1 pc' else ''}".strip(), stats)
            info["image_candidates"] = urls
            if urls:
                info["image_url"] = urls[0]
        elif info:
            info["image_candidates"] = []
    return info


# ---------------------------------------------------------------- web se photo dhoondhna
async def find_images(cl, query: str, stats: Optional[list] = None) -> list:
    """Product ki photo ke https candidates (Serper -> Google CSE -> Brave, jo key lagi ho)."""
    stats = stats if stats is not None else []
    q = f"{query} product pack"

    async def serper():
        k = key("SERPER_API_KEY")
        if not k:
            return []
        r = await cl.post("https://google.serper.dev/images", headers={"X-API-KEY": k}, json={"q": q, "num": 10, "gl": "in"})
        return [x.get("imageUrl") for x in (r.json().get("images") or [])] if r.status_code == 200 else []

    async def gcse():
        k, cx = key("GOOGLE_CSE_KEY"), key("GOOGLE_CSE_CX")
        if not k or not cx:
            return []
        r = await cl.get("https://www.googleapis.com/customsearch/v1",
                         params={"key": k, "cx": cx, "q": q, "searchType": "image", "num": 8, "imgSize": "medium", "safe": "active"})
        return [x.get("link") for x in (r.json().get("items") or [])] if r.status_code == 200 else []

    async def brave():
        k = key("BRAVE_API_KEY")
        if not k:
            return []
        r = await cl.get("https://api.search.brave.com/res/v1/images/search", params={"q": q, "count": 10, "country": "in"},
                         headers={"X-Subscription-Token": k, "Accept": "application/json"})
        return [((x.get("properties") or {}).get("url")) for x in (r.json().get("results") or [])] if r.status_code == 200 else []

    async def off_sal():  # Open Food Facts ka naya fast search (free, key nahi)
        r = await cl.get("https://search.openfoodfacts.org/search",
                         params={"q": query, "page_size": 8, "langs": "en", "fields": "code,product_name,image_front_url,image_url"})
        if r.status_code != 200:
            return []
        return [(x.get("image_front_url") or x.get("image_url")) for x in (r.json().get("hits") or [])]

    async def off_search():  # free, key nahi chahiye
        r = await cl.get("https://world.openfoodfacts.org/cgi/search.pl",
                         params={"search_terms": query, "search_simple": 1, "action": "process", "json": 1,
                                 "page_size": 6, "fields": "image_front_small_url,image_front_url", "tagtype_0": "countries",
                                 "tag_contains_0": "contains", "tag_0": "india"})
        if r.status_code != 200:
            return []
        return [(x.get("image_front_url") or x.get("image_front_small_url")) for x in (r.json().get("products") or [])]

    for name, fn in (("serper", serper), ("google_cse", gcse), ("brave", brave), ("off_sal", off_sal), ("off_search", off_search)):
        try:
            urls = await asyncio.wait_for(fn(), timeout=9)
        except Exception as e:
            stats.append({"provider": "img_" + name, "ok": False, "error": type(e).__name__})
            continue
        urls = [u for u in urls if https_url(u)]
        stats.append({"provider": "img_" + name, "ok": bool(urls), "count": len(urls)})
        if urls:
            return urls[:8]
    return []


# ---------------------------------------------------------------- photo download + chhota karke apne server par save
def _public_host(host: str) -> bool:
    try:
        for fam, _, _, _, sa in socket.getaddrinfo(host, 443, proto=socket.IPPROTO_TCP):
            if not ipaddress.ip_address(sa[0]).is_global:
                return False
        return True
    except Exception:
        return False


async def _download(url: str, max_bytes=3_000_000) -> Optional[bytes]:
    """Sirf public https; redirect max 2 aur har baar host check (SSRF se bachav)."""
    async with httpx.AsyncClient(timeout=10, follow_redirects=False, headers={"User-Agent": UA, "Accept": "image/*"}) as cl:
        for _ in range(3):
            u = urlparse(url)
            if u.scheme != "https" or not u.hostname or not await asyncio.to_thread(_public_host, u.hostname):
                return None
            async with cl.stream("GET", url) as r:
                if r.status_code in (301, 302, 303, 307, 308) and r.headers.get("location"):
                    url = str(httpx.URL(url).join(r.headers["location"]))
                    continue
                if r.status_code != 200:
                    return None
                buf = bytearray()
                async for ch in r.aiter_bytes():
                    buf += ch
                    if len(buf) > max_bytes:
                        return None
                return bytes(buf)
    return None


def _shrink(data: bytes, max_out=140_000, px=600) -> Optional[tuple]:
    """Photo ko JPEG me badal ke <=140KB karo (Pillow chahiye). (bytes, mime) ya None."""
    try:
        from PIL import Image
    except Exception:
        return None
    try:
        im = Image.open(io.BytesIO(data))
        im.load()
        if min(im.size) < 80:
            return None                      # bahut chhoti / icon
        if im.mode in ("RGBA", "LA", "P"):
            bg = Image.new("RGB", im.size, (255, 255, 255))
            im = im.convert("RGBA")
            bg.paste(im, mask=im.split()[-1])
            im = bg
        else:
            im = im.convert("RGB")
        im.thumbnail((px, px))
        for q in (85, 75, 65, 55, 45):
            out = io.BytesIO()
            im.save(out, "JPEG", quality=q, optimize=True)
            if out.tell() <= max_out:
                return out.getvalue(), "image/jpeg"
        return None
    except Exception:
        return None


async def fetch_small_image(url: str, extra_candidates: Optional[list] = None, max_out=140_000, px=600) -> Optional[tuple]:
    """url (aur fallback candidates) me se pehli achhi photo download karke chhoti JPEG banao."""
    for u in [url] + list(extra_candidates or []):
        if not https_url(u):
            continue
        try:
            raw = await _download(u)
        except Exception:
            raw = None
        if raw and len(raw) > 2000:
            res = await asyncio.to_thread(_shrink, raw, max_out, px)
            if res:
                return res
    return None


async def debug_all(code: str) -> dict:
    """Admin ke liye: har API alag chala ke dikhao (kaunsi chali, kaunsi nahi, kitni der)."""
    stats: list = []
    info = await lookup(code, stats)
    return {"keys": keys_status(), "result": info, "calls": stats}
