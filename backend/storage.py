"""
Backblaze B2 (S3-compatible) private bucket me photos. boto3 blocking hai, isliye main.py ise run_in_threadpool se chalata hai.

Env / key file / config_keys.py me ye 4 chahiye:
    B2_ENDPOINT_URL   jaise https://s3.us-west-004.backblazeb2.com
    B2_KEY_ID         Application Key ID
    B2_APP_KEY        Application Key
    B2_BUCKET_NAME    bucket ka naam (Private)
Inme se koi bhi na ho to app crash nahi hota; sirf upload "storage not configured" error deta hai.
"""
import re
import threading
import time
from typing import Optional

import boto3
from botocore.config import Config

from providers import key

SIGN_TTL = 3600           # pre-signed URL kitni der valid (sec)
CACHE_TTL = 1800          # same URL itni der server par dobara use (SIGN_TTL se kam hi rakho)

_lock = threading.Lock()
_client = None
_client_sig = None
_url_cache: dict = {}


def settings() -> Optional[dict]:
    cfg = {n: key(n) for n in ("B2_ENDPOINT_URL", "B2_KEY_ID", "B2_APP_KEY", "B2_BUCKET_NAME")}
    return cfg if all(cfg.values()) else None


def is_ready() -> bool:
    return settings() is not None


def get_client():
    """boto3 client (ek hi baar banta hai). Config adhoori ho to None."""
    global _client, _client_sig
    cfg = settings()
    if not cfg:
        return None
    sig = tuple(cfg.values())
    with _lock:
        if _client is not None and _client_sig == sig:
            return _client
        _url_cache.clear()          # key/bucket badli to purane signed links bekaar
        endpoint = cfg["B2_ENDPOINT_URL"].strip().rstrip("/")
        if not endpoint.startswith("http"):
            endpoint = "https://" + endpoint
        m = re.search(r"s3\.([a-z0-9-]+)\.backblazeb2\.com", endpoint)
        _client = boto3.client(
            "s3",
            endpoint_url=endpoint,
            aws_access_key_id=cfg["B2_KEY_ID"],
            aws_secret_access_key=cfg["B2_APP_KEY"],
            region_name=m.group(1) if m else "us-east-1",
            config=Config(signature_version="s3v4", s3={"addressing_style": "path"},
                          retries={"max_attempts": 3, "mode": "standard"}, connect_timeout=10, read_timeout=20),
        )
        _client_sig = sig
        return _client


def upload_bytes(file_key: str, data: bytes, content_type: str) -> None:
    """BLOCKING: B2 par file daalo. Async code me run_in_threadpool se hi bulao."""
    cl = get_client()
    if cl is None:
        raise RuntimeError("B2 storage configured nahi hai")
    cl.put_object(Bucket=settings()["B2_BUCKET_NAME"], Key=file_key, Body=data, ContentType=content_type,
                  CacheControl="public, max-age=31536000, immutable")


def object_exists(file_key: str) -> bool:
    """BLOCKING: file B2 me hai ya nahi (migration verify ke liye)."""
    cl = get_client()
    if cl is None:
        return False
    try:
        cl.head_object(Bucket=settings()["B2_BUCKET_NAME"], Key=file_key)
        return True
    except Exception:
        return False


def presigned_url(file_key: str) -> str:
    """BLOCKING: 1 ghante ka pre-signed GET url (thodi der memory me cache hota hai)."""
    now = time.time()
    cl = get_client()
    if cl is None:
        raise RuntimeError("B2 storage configured nahi hai")
    hit = _url_cache.get(file_key)
    if hit and now - hit[1] < CACHE_TTL:
        return hit[0]
    url = cl.generate_presigned_url("get_object", Params={"Bucket": settings()["B2_BUCKET_NAME"], "Key": file_key},
                                    ExpiresIn=SIGN_TTL)
    if len(_url_cache) > 5000:
        _url_cache.clear()
    _url_cache[file_key] = (url, now)
    return url
