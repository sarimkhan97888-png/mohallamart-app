
## v2.4 / v2.5 (naye features)
- **Reviews**: `POST /api/orders/{id}/review` (sirf DELIVERED, ek baar), `GET /api/stores/{id}/reviews`; dukaan par ⭐ rating.
- **Offline cache** (app me), **Hindi/English voice search** (mic), **Hisaab**: `GET /api/store/summary?days=1|7|30` (cash / UPI / khata, top saman, kam stock).
- **Stock quantity + low-stock push**, order par ghatta, cancel/reject par wapas. **Bulk offer**: `bulk_qty`+`bulk_price` (10 ke Rs140).
- **Admin**: user block/unblock, dukaan suspend/unsuspend, `POST /api/admin/daily-report` (roz raat 22:00 IST email; `DAILY_REPORT_HOUR` env).
- **Order note**, **favourite shops**, **delivery time (ETA)**, **dukaan ka time** (`opens_at`/`closes_at`, auto open/close), **Khata-book** (`/api/store/khata...`, customer `/api/khata`; payment `KHATA`).
- Naye tables/columns app start par apne aap bante hain (`ensure_schema`), `schema.sql` me bhi hain.
