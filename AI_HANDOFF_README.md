# MohallaMart — AI Handoff README

Is file ko kisi AI (Claude / ChatGPT / Gemini / Cursor) ko poore project ke saath do. Isme sab hai: app kya hai, code kahan hai, kya ban chuka, kya toota hai, aur AI ko kya karna hai.

> **Owner ki bhasha:** Hinglish. AI ke replies Hinglish me ho. App ke andar ka text sirf **English + Hindi** (`tr("English", "हिन्दी")`).

---

## 1. App kya hai
MohallaMart = mohalle ki grocery delivery app (India).
- **Customer:** paas ki dukaan dekho, cart, order, track, review, khata, favourite shop.
- **Shopkeeper (dukaan-daar):** apni dukaan ke orders, products, price, stock, khata book, daily accounts, shop timing. **Dukaan khud delivery karti hai.**
- **Admin:** dukaan approve/reject, user/dukaan block, support replies, daily report.
- **Ek order = ek dukaan** (cart single-store hai; dusri dukaan ka item daalne par naya cart). Multi-shop cart **nahi** banana.

## 2. Tech stack
| Hissa | Tech |
|---|---|
| Android app | Kotlin + XML, ViewBinding, Material3, minSdk 24, target/compile 34, Retrofit+Gson, Glide, CameraX + ML Kit barcode, FCM |
| Backend | FastAPI (Python), asyncpg, pydantic v2 (`Strict`), PyJWT, httpx, Pillow, boto3 |
| DB | Neon Postgres |
| Hosting | Render free (so jata hai; SMTP blocked, isliye email Brevo HTTPS API se) |
| Photos | Backblaze B2 (presigned), `/img/{file_key}` redirect |
| Push | Firebase FCM |
| Login | Google sign-in (Firebase) |

## 3. Folder structure
```
mohallamart/
├─ backend/
│  ├─ main.py            # saare API endpoints + business logic (bada file)
│  ├─ providers.py       # barcode lookup engine (9 APIs + Gemini + photo search)
│  ├─ storage.py         # B2 upload / presign
│  ├─ seed_catalog.py    # 225 common kirana products (naam+brand+unit, price nahi)
│  ├─ schema.sql         # DB tables
│  ├─ config_keys.py     # API keys (khali; repo PRIVATE rakho)
│  ├─ api_keys.env.example
│  └─ README.md          # version-wise changelog
├─ app/src/main/java/com/mohallamart/app/
│  ├─ data/   Models.kt, ApiService.kt, Net.kt, Cart.kt (Cart + StoreSession), Prefs
│  ├─ ui/     SplashActivity, SupportActivity (+SupportCatalog), HelpRows
│  ├─ ui/customer/  MainActivity, Home/Stores/Orders/Profile fragments, StoreCatalogActivity,
│  │                CartActivity, OrderTrackingActivity, ReviewsActivity, MyKhataActivity, ProductUi
│  ├─ ui/store/     StorePanelActivity (4 tabs), StoreOrders/Products/Profile fragments,
│  │                ScannerActivity, StoreKhataActivity, StoreSummaryActivity, ShopHoursDialog
│  ├─ ui/admin/     AdminFragment, AdminStoreDetailActivity
│  ├─ util/   MmLoader (loading), MmDialog, AmountDialog, OfflineCache, VoiceSearch, Categories, Utils
│  └─ fcm/    MohallaFcmService, OrderWatcherService
├─ app/src/main/res/  layouts, drawables, menus, values (en) + values-hi
├─ render.yaml, build.gradle, settings.gradle
```

## 4. Setup
**Backend (Render):** env vars → `DATABASE_URL`, `JWT_SECRET`, `GOOGLE_CLIENT_ID`, `ADMIN_EMAILS` (comma separated), `FIREBASE_SERVICE_ACCOUNT_JSON`, `BREVO_API_KEY`, `MAIL_FROM`, `SUPPORT_EMAIL`, B2 keys (see `storage.py`), optional `DAILY_REPORT_HOUR`. Barcode/photo keys: `backend/config_keys.py` ya Render env (see `providers.py` top: `SERPER_API_KEY`, `GOOGLE_CSE_*`, `BRAVE_*`, `GEMINI_API_KEY`, `BARCODELOOKUP_API_KEY`, `GOUPC_API_KEY`, `UPCITEMDB`, `EANSEARCH`, `UPCDATABASE`, `SPOONACULAR`).
Start: `pip install -r requirements.txt` → `uvicorn main:app`. Schema + migrations `ensure_schema` startup par khud chalte hain; catalog seed bhi.

**Android:** `BASE_URL` (https) aur `GOOGLE_WEB_CLIENT_ID` Gradle property / GitHub Actions variable se. `google-services.json` chahiye. Build: `./gradlew assembleDebug`.

## 5. Important rules / conventions
- Error messages bilingual: backend `M`/`T()`/`msg()`; app `tr(en, hi)`.
- Android: har network call `apiCall { Net.api.xxx() }` (Result), error `fail(it)`; popups `MmDialog` (themed); loading `Loading.show` / `MmLoader`.
- Retrofit/Gson: nulls omitted; Kotlin models `@SerializedName("snake_case")`.
- Backend: owner endpoints `owner_dep`, admin `admin_dep`, user `uid_dep`; blocked user → 403 `user_blocked`; suspended store → 403 `store_suspended`.
- Order status: PLACED → ACCEPTED → OUT_FOR_DELIVERY → DELIVERED (ya CANCELLED/REJECTED). Payment: CASH / UPI / KHATA. Khata sirf tab jab dukaandaar ne user ko phone se add kiya ho. Dukaan ka online payment off ho to sirf cash.
- **Price har dukaan ka apna** (`store_inventory.custom_price`). Master catalog me sirf naam/brand/unit/photo; MRP seed me 0.
- UI chhoti-chhoti cheez par bhi icon + animation chahiye. Theme **green** (red nahi).
- Chhote bugs dikhen to owner ko batao (chupke fix mat karo).

## 6. Kya-kya ban chuka (features)
Login/approval + email + push · admin panel (approve/reject, users, block/suspend, support reply, daily report email) · chat-style Support (36 presets → seedha jawab; "Not listed" → likho → admin reply, push) · barcode scan + 9-API autofill + photo rehost · **Add items tab** (catalog se price daalke add) · Products tab (sirf added, stock switch, price/stock/bulk edit) · bulk price (10 for ₹140) · reviews/ratings · offline cache · shopkeeper daily accounts · low-stock alert · Hindi voice search · order note · favourite shop · shop opening/closing auto online/offline · delivery ETA · khata book · MmLoader (Choreographer-based spinner) · bottom-nav restyle · shop profile tools tiles.

## 7. ⚠️ Known problems (AI ko ISI se shuru karna hai)
1. **Android code kabhi compile nahi hua** (sandbox me SDK nahi tha). Owner kehta hai "aadhe se zyada jagah error". **Pehla kaam:** project Android Studio me build karo, saare compile/runtime errors ek-ek fix karo (unresolved refs, type mismatch, missing imports, ViewBinding ids, manifest, nullability). Static check me sirf ids/resources/XML sahi mile.
2. **Barcode autofill owner ke phone par kaam nahi kar raha.** Check: (a) Render par naya backend deployed? (b) `config_keys.py`/env me keys? (c) `GET /api/admin/barcode-test?code=<barcode>` ka output; (d) Render cold start (60s tak); (e) ScannerActivity camera permission + ML Kit detection real phone par; (f) `providers.lookup` ke `stats` (`checked/reachable/errors` response me aate hain). Indian (890…) barcodes free DBs me kam milte hain — keys zaroori.
3. **Loading spinner** pehle ghoomta nahi tha → ab `MmLoader` Choreographer loop; phone par verify karo.
4. Catalog products me **photo nahi**; `POST /api/admin/catalog/fetch-images?limit=15` (SERPER/CSE/BRAVE key chahiye) chalao, ya Add-items me gallery se photo lagane ka option jodo.
5. Kuch purane `MaterialAlertDialogBuilder` dialogs themed `MmDialog` me nahi (location, scanner, admin, khata phone prompt, ShopHoursDialog).
6. Judge-review baaki: backend judge ke kuch points pending — `restore_stock` cancel/reject ke saath atomic nahi; `khata_add` kisi bhi registered phone ka naam/phone dikha deta hai (consent/rate-limit nahi), phone unique nahi; `BLOCKED` set in-memory (restart par DB se load, multi-instance par stale); `sweep_hours` request ke andar push await karta hai; daily summary `updated_at` se bucket karta hai (delivered_at chahiye).
7. Zomato-style premium redesign (home/catalog/cart ke naye layout) abhi baaki; sirf bottom-nav aur shop tiles restyle hue.
8. Tests: backend ke local scripts (`test_*.py`) repo me nahi hain; naye banao (pytest + TestClient + local Postgres).

## 8. Agla kaam (priority order)
1. Android Studio build errors → zero.
2. Barcode end-to-end real device par chalana (diagnostics ke saath).
3. Remaining backend judge fixes (upar #6).
4. Zomato-jaisa home/catalog/cart UI (green theme, card-based, smooth animation, back-navigation sahi).
5. Remaining dialogs `MmDialog` par.
6. Catalog photos + gallery photo option.

## 9. AI ke liye prompt (copy-paste)
> Ye MohallaMart project hai (README upar). Pehle `AI_HANDOFF_README.md` padho. Phir Android Studio ke build errors fix karo (main bhejunga). Har fix me: kya galat tha, kaunsi file, kya badla — Hinglish me batao. App text sirf English/Hindi `tr()` me. Naya feature mat jodo jab tak build clean na ho. Chhote bugs dikhen to batao.

## v2.9 update
- Catalog: `backend/seed_catalog.py` now ~2268 products (old SD codes + SG hashed codes), seeded on startup (ON CONFLICT DO NOTHING). Tune size with `TARGET`.
- Photos: `POST /api/admin/catalog/fetch-images-all` (background) + `GET /api/admin/catalog/fetch-images-status`; sources Serper/Google CSE/Brave keys, else free Open Food Facts name search.
- New green basket placeholder drawable (`ic_placeholder`) + cross-fade in `loadUrl`.

## v2.10
- Shop Products tab: row = photo + name (+price/qty); tap opens edit popup (name, price, qty, in-stock switch, bulk, remove).
- Server auto-fetches catalog photos in background (`_auto_photo_loop`, disable with AUTO_PHOTOS=0); browse prioritises items on screen.
- PATCH /api/inventory/{id} accepts custom_name (min 2 chars).

## v2.11
- Add-items tab: tap product -> popup (name, price, qty) -> Add. `POST /api/inventory/add` accepts custom_name, stock_qty.
- Catalog has ~590 unbranded loose items (dal, rice, atta, masale, dry fruits), total ~2850.
- Search: 1-2 letters = word-prefix match (r -> rice, ragi); "rice" pulls related (chawal, basmati, poha...).

## v2.12 - catalog photos: download once, stored in B2 (never in the DB)
- `save_catalog_photo(master_id, urls, uid)` downloads once (<=60KB, 480px JPEG), uploads to B2, sets master_products.image_url='/img/<key>'. Already-filled rows are never fetched again. B2 not configured = nothing saved (no hotlinks).
- /img/ is a 302 to a locally signed URL (no B2 API call); files carry `Cache-Control: immutable`, and the app (Glide) caches by URL, so B2 is hit about once per device per photo.
- New free source: Open Food Facts Search-a-licious (`off_sal`).

## v2.15 - Release APK
- `app/build.gradle`: `signingConfigs.release` reads KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD from env, keystore file `app/mohalla-release.keystore`; release has minify + shrinkResources + proguard-rules.pro. Without the keystore it falls back to debug signing (local only).
- `.github/workflows/android.yml`: decodes KEYSTORE_BASE64, runs `:app:assembleRelease`, uploads `MohallaMart-release-apk`. Needs Secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD and Variables BASE_URL, GOOGLE_WEB_CLIENT_ID.
- Add the release SHA-1 (printed in the workflow log) to Firebase / Google OAuth, otherwise Google login fails in release.
- Fixes kept: location 21.1.0, `JsonParser().parse`, no `#` comments in Kotlin, `requireContext().toast`, styles `MM` / `MM.BottomNav` once.
- Backend: `/api/health`, `/api/admin/keepalive`; catalog photos stored once in B2 (`/img/<key>`).
- NOT done: InstaBox 7h suspend/resume (user said do it only when asked).

## v2.16 - photo loop fix
- Bug: auto photo loop re-read the same first 60 failing rows forever (tries were in memory) -> stuck at ~60 photos. Now `master_products.photo_tries` (DB) caps 3 tries/item, SQL skips exhausted rows, 4 parallel, 'brand name' then 'name' fallback, survives restarts.
- `POST /api/admin/catalog/fetch-images-all?retry=true` resets tries; `GET .../fetch-images-status` shows have_photo / still_without_photo / gave_up_after_3_tries.
