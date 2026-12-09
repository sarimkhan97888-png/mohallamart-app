
## v2.4 / v2.5 (naye features)
- **Reviews**: `POST /api/orders/{id}/review` (sirf DELIVERED, ek baar), `GET /api/stores/{id}/reviews`; dukaan par ⭐ rating.
- **Offline cache** (app me), **Hindi/English voice search** (mic), **Hisaab**: `GET /api/store/summary?days=1|7|30` (cash / UPI / khata, top saman, kam stock).
- **Stock quantity + low-stock push**, order par ghatta, cancel/reject par wapas. **Bulk offer**: `bulk_qty`+`bulk_price` (10 ke Rs140).
- **Admin**: user block/unblock, dukaan suspend/unsuspend, `POST /api/admin/daily-report` (roz raat 22:00 IST email; `DAILY_REPORT_HOUR` env).
- **Order note**, **favourite shops**, **delivery time (ETA)**, **dukaan ka time** (`opens_at`/`closes_at`, auto open/close), **Khata-book** (`/api/store/khata...`, customer `/api/khata`; payment `KHATA`).
- Naye tables/columns app start par apne aap bante hain (`ensure_schema`), `schema.sql` me bhi hain.

## v2.6 (fixes)
- MmLoader: Choreographer frame-loop (animator-scale 0 par bhi ghoomta hai)
- Barcode: not-found response me `checked/reachable/errors`; app saaf message dikhata hai
- Khata deliver/remove atomic (transaction + row lock); manual open/close ko auto-sweep override nahi karta
- Daily report: sirf email jaane ke baad "sent" mark; forced report nightly ko nahi rokta
- Owner block => dukaan bhi suspend/band; qty 0 par in_stock=true nahi; bulk price validation
- UI: Zomato-style red theme (colors.xml, header, search, cards)

## v2.7
- Support: preset par seedha jawab; "Other" par likho -> team; admin `POST /api/admin/support/{id}/reply` (user ko push + chat me jawab)
- Barcode: providers me redirect follow, server warm-up ping, saaf error messages
- Theme wapas green; shop panel me tools upar tiles me; naya bottom nav

## v2.8
- Shop panel: 4 tabs (Orders | Products | Add items | Profile). Products = sirf add kiya hua saman (in/out of stock).
  "Add items" = 225 common kirana products ka catalog (seed_catalog.py), category chips + search, price daalo -> Add (list se hat jata hai); Scan aur "No barcode" bhi isi tab me.
- `GET /api/store/browse` (owner), `POST /api/admin/catalog/fetch-images?limit=15` (admin, SERPER/GOOGLE_CSE/BRAVE key se photos laata hai, B2 par rakhta hai)
