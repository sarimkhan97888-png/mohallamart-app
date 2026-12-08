# MohallaMart v2

App **Hindi + English** (alag-alag, Hinglish nahi). Login screen aur Profile me language badal sakte ho. Server ke error/notification bhi usi bhasha me aate hain.
Admin ab **app ke andar** hai (web `/admin` page hata diya).

```
backend/   FastAPI + Neon  (schema.sql, main.py)                  -> Render (live)
app/       Android Kotlin + XML (splash animation, naya icon)     -> GitHub Actions se APK
render.yaml   Render blueprint (koi .env file nahi)
```

## 1. Neon
SQL Editor me: (purana v1 data ho to pehle `reset_old.sql` ⚠️ sab uda dega) phir `schema.sql`.
Ye dobara chalane par bhi safe hai.

## 2. Render (live backend)
Render → New → **Blueprint** → ye repo (render.yaml apne aap settings bhar deta hai).
Dashboard → Environment me sirf ye bharo (kahin file/GitHub/code me nahi):

| Key | Kya |
|---|---|
| `DATABASE_URL` | Neon connection string |
| `GOOGLE_CLIENT_ID` | Firebase/Google ka **Web client ID** |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | service-account JSON (push ke liye, optional) |
| `ADMIN_EMAILS` | (optional) aur admin ke Google email, comma se alag. Owner ka email `sarimkhan97888@gmail.com` code me hi built-in admin hai, env zaruri nahi |
| `JWT_SECRET` | Render khud generate karta hai |

## Naye order ke alerts (awaaz + notification)
- Dukaan **ONLINE** rakho (panel ke upar switch). Tab app ek **backup listener** chalata hai (har 8 sec naye order dekhta hai), isliye Firebase push na bhi chale tab bhi tez awaaz + notification + bolkar alert aata hai.
- Store Profile me **"🔔 Test alert"** button: dabao, awaaz + notification + voice aana chahiye. Neeche status dikhta hai (notification allowed? push connected?).
- Pehli baar online karte hi notification permission aur battery setting poochhi jaati hai (**Unrestricted** kar do).
- Awaaz: `res/raw/new_order.wav` (channel `orders_alert_v2`). Phone ka notification volume on rakho.

## Server URL (BASE_URL)
GitHub Variable `BASE_URL` set karo (ya repo ke `gradle.properties` me `BASE_URL=https://....onrender.com/` line). Set na ho to login par "Server URL is not set" dikhta hai.

## Admin (app ke andar)
Apne ADMIN_EMAILS wale Google account se login karo → neeche **Admin** tab dikhega (baaki users ko nahi dikhta, aur server har call par email check karta hai).
- **Dashboard**: kitne users (aaj kitne jude), dukaanein (pending / approved / online / rejected), products aur out-of-stock, orders (aaj, chalu, delivered, cancelled), bikri (total + aaj)
- **Requests**: naye dukaan-request, tap karke photos/details dekho → Approve / Reject (reason ke saath)
- **Shops / Rejected / Users / Orders** ki list. Dukaan par tap = uske products, out-of-stock, orders, online/offline
- Naya request aate hi admin ko **push notification** milta hai.

## 3. Google login + Firebase
1. Firebase console → naya project → Android app: package `com.mohallamart.app`,
   SHA-1: `DA:E9:8D:48:E9:E7:F4:7F:45:2C:DC:DC:19:86:DA:14:72:62:3E:BF`
2. `google-services.json` download → repo me `app/google-services.json`.
3. Authentication → Sign-in method → **Google** on.
4. Google Cloud → Credentials → **Web client (auto created by Google Service)** ka Client ID → Render me `GOOGLE_CLIENT_ID` + GitHub variable `GOOGLE_WEB_CLIENT_ID`.
5. Push: Firebase → Project settings → Service accounts → new private key → JSON ka text Render me `FIREBASE_SERVICE_ACCOUNT_JSON`.

## 4. Termux se update + build + APK (python ki zarurat nahi)
Pehli baar: `pkg install git gh unzip` , `gh auth login` , `termux-setup-storage`.
Zip ko phone ke Download me rakho: `/sdcard/Download/mohallamart.zip`

```sh
cd ~/mohallamart
# 1) purani app/backend/workflow hatao, zip ki nayi files lagao
rm -rf app backend .github/workflows
unzip -oq /sdcard/Download/mohallamart.zip -d ~/mm_tmp
cp -a ~/mm_tmp/mohallamart/. ~/mohallamart/
rm -rf ~/mm_tmp
# 2) google-services.json (Firebase se download ki hui) rakho
cp /sdcard/Download/google-services.json app/google-services.json

# 3) GitHub variables (public config; ek baar)
gh variable set BASE_URL --body "https://<tumhara-app>.onrender.com/"
gh variable set GOOGLE_WEB_CLIENT_ID --body "<xxxx>.apps.googleusercontent.com"

# 4) commit + push
git add -A
git commit -m "MohallaMart v2"
git branch -M main
git push -u origin main

# 5) build dekho, APK download karo
sleep 10
RUN=$(gh run list --workflow android.yml --limit 1 --json databaseId --jq '.[0].databaseId')
gh run watch "$RUN" --exit-status
rm -rf ~/apk && gh run download "$RUN" -n MohallaMart-debug-apk -D ~/apk
cp ~/apk/app-debug.apk /sdcard/Download/MohallaMart.apk && echo "APK ready: /sdcard/Download/MohallaMart.apk"
```
Build fail ho to: `gh run view "$RUN" --log-failed | tail -60`

## Security (kya laga hai)
- App: sirf HTTPS (network_security_config + OkHttp https-only + modern TLS, redirects band), BASE_URL https na ho to build hi fail.
- Login token Android Keystore se encrypted; backup band; koi secret APK me nahi (google-services.json aur Web client ID public config hain).
- Release build me debuggable/debugger ho to app band; R8 shrink on.
- Backend: Google login verify, JWT (iss/exp), admin sirf ADMIN_EMAILS (har call par server check, APK me koi key nahi), HTTPS-only (Render), security headers, rate-limit, body-size limit, anjaan field reject, har input validate, API docs band, CORS band.
- `app/debug.keystore` sirf debug signing ke liye (fixed SHA-1 taaki Google login na toote). Release key kabhi repo me mat daalo.

## Dhyan do
- Free Render pehli request par 30-60 sec le sakta hai (app 60 sec tak ruka rehta hai).
- Photos ≤150KB karke DB me jaati hain. Product naam/photo Open Food Facts se auto aata hai.

## v2.1 additions

**Email (approval / rejection / support)** — Render free blocks SMTP, so mail goes over HTTPS via Brevo:
set `BREVO_API_KEY`, `MAIL_FROM` (a sender verified in Brevo) and optionally `SUPPORT_EMAIL` (default sarimkhan97888@gmail.com) in Render env.
Without them, mails are only logged; in-app popup + push still work.

**New endpoints**: `POST /api/support`, `GET /api/support/mine`, `GET /api/admin/support`, `POST /api/admin/support/{id}/done`, `GET /api/products/suggest`.
The `support_messages` table and `pg_trgm` extension are created automatically at startup.

**App**: Support / Privacy / Rules / About screens (Profile), photo + brand in all order screens, Cash/UPI selector on the delivery screen,
themed popups (`MmDialog`), real loading dialog, edible-oil category icon, related-item search, barcode auto-fill with photo + name suggestions,
approval watcher (popup + notification when the shop is approved).

## v2.2 — Admin panel, chat Support, loader, barcode engine

**Admin** — admins ab database (`admins` table) me save hote hain. Built-in + `ADMIN_EMAILS` startup par table me seed ho jate hain.
Profile me admin ko "Open Admin Panel" button dikhta hai. Admin add/remove: `POST /api/admin/admins {"email": ...}`, `DELETE /api/admin/admins/{email}`.

**Support** — chat jaisa: topic -> 36 taiyaar messages (EN/HI) -> team ko. Khud likhne par milta-julta message dhoondh leta hai. Neeche email line.
Admin tab me "Support" list. Categories: ORDER, PAYMENT, DELIVERY, PRODUCT, ACCOUNT, SHOP, OTHER (table ka CHECK apne aap update hota hai).

**Barcode** — `backend/providers.py`: 9 APIs ek saath (Open Food/Beauty/Products Facts, UPCitemdb, Barcode Lookup, Go-UPC, EAN-Search,
UPCdatabase, Spoonacular) -> naam na mile to Gemini + Google Search -> photo na mile to Serper / Google CSE / Brave se web image.
Photo download hokar chhoti JPEG banke apne server (`/img/N`) par save hoti hai (Pillow). Dobara scan par database se turant.

Keys: Render Environment variables me, ya `backend/api_keys.env` (template: `api_keys.env.example`), ya Render > Secret Files > `api_keys.env`.
**`api_keys.env` ko GitHub par commit mat karo** (.gitignore me hai).
Test: admin login karke `GET /api/admin/barcode-test?code=8901058000000` — dikhata hai kaunsi key lagi aur kaunsi API chali.

## v2.3 — Photos on Backblaze B2

`images` table ab sirf `(id, user_id, file_key)`. Photos B2 **private bucket** me; `GET /img/{file_key}` 1 ghante ka pre-signed link bana ke redirect karta hai.
Env / key file / `backend/config_keys.py` me chahiye: `B2_ENDPOINT_URL`, `B2_KEY_ID`, `B2_APP_KEY`, `B2_BUCKET_NAME`.
Purani DB wali photos startup par apne aap B2 me upload hoti hain (har photo verify hone ke baad hi purane columns hat-te hain); purane `/img/12` links chalte rehte hain.
Keys na hon to app crash nahi hota — upload "storage unavailable" deta hai.
