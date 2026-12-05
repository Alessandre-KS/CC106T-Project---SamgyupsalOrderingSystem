# Samgyupsal Ordering System (`v1.0.8`)

An Android application for managing unlimited Korean BBQ (Samgyupsal) table ordering, kitchen preparation, floor service, dining timers, and restaurant administration — built for our **CC106 Application Development** project for _Sir Catindoy_.

---

## Core Features

### 1. Customer Mode
- **Table Check-In & Zone Capacity Limits (`MainActivity`):** Guests can scan a table QR code (**Scan QR**), enter a table code manually, or use quick-select pills across **Indoor**, **Outdoor**, and **VIP** zones with per-table maximum guest enforcement.
- **Select Meal Plan & Upfront PWD / Senior Care (`SetSelectionActivity`):**
  - Confirm **Party Size** within the table's zone capacity and declare **PWD / Senior Citizen (20% Off)** guests upfront so staff prioritize accessibility and safer grill service from the start.
  - Choose one unlimited dining package per table and tap **Confirm Meal Plan**:
    - **Set Meal A (`₱499`/pax):** Pork cuts, banchan & side dishes, steamed rice, and ssamjang dip.
    - **Set Meal B (`₱549`/pax):** Everything in Set A + Unlimited Melted Cheese Dip.
    - **Set Meal C (`₱599`/pax):** Everything in Set B + Beef Brisket (`Woosamgyup`) & Sweet Bulgogi Beef.
- **One-Screen 2-Column Food Menu (`MenuActivity`):**
  - Displays all 13 core grill items (plus active owner-added items) across *Signature Meats*, *Side Dishes & Banchan*, and *Rice & Dips* on a single screen without vertical scrolling.
  - Automatically dims higher-tier items and disables sold-out ingredients marked **Not Available** by the Admin.
  - Protects active billing sessions by blocking accidental Back-to-Tables navigation until checkout.
- **Live 60-Minute Dining Timer & Top Bar Actions:**
  - Countdown begins automatically once Staff serve the first tray (`PREPARING` → `READY_FOR_PICKUP` → `SERVED`), reacts in real time when Staff pause for spills/accidents, and supports paid extensions (**`+Extend`**: `+15m`, `+30m`, `+1h`).
  - Top bar provides **`Plan`**, **`Staff`** (water, lettuce, charcoal, tongs, or assistance alerts), and **`Checkout`**.

### 2. Staff & Kitchen Mode (`Backsite` — `StaffActivity`)
- **Kitchen Display (KDS):** Shows live `Active Kitchen Tickets` in chronological order with table zone, party size, set meal, `INITIAL ORDER` vs. refill badge, **PWD / Senior Priority Assistance** alerts, itemized tray counts, and **`Mark Ready`**.
- **Floor Service:** Unifies customer **Service & Checkout Alerts**, **Active Table Timers** (with **`Pause` / `Resume`** for accidents or grill swaps, **`Extend`**, and **`Checkout`** shortcuts), and **Ready for Table Delivery** (**`Serve & Start Timer`** / **`Serve to Table`**).
- **Anti-Fraud ID Verification at Checkout:** Displays the declared PWD/Senior count alongside **Verified Discounted Total** vs. **Full Regular Total (No Valid ID)**. Floor Staff inspect physical OSCA/PWD IDs before choosing **`Approve IDs`**, **`Cancel`**, or **`Reject / Adjust ID`** (`0` to party size), recalculating the final bill in Cloud Firestore before settlement.

### 3. Admin Console (`AdminActivity`)
- **Executive Dashboard:** Displays `Today's Net Revenue` Hero Card (gross sets − verified PWD/Senior discounts + time extensions), a 3-column Live Pulse (`Active Tables`, `Orders Served`, `Out of Stock`), and grouped quick-action tiles.
- **Active Timers Override:** Inspect live table countdowns, **`Pause / Resume Timer`**, or trigger **`Checkout a Table`**.
- **Ingredients & Set Pricing:** Toggle any menu item **`Not Available`** / **`Available`** (`Reset All Available`) in real time, and update per-pax prices for Set A, Set B, and Set C.
- **Owner Menu Builder (`Add Set / Dish`):** Add or remove custom side dishes, meats, and promotional set packages dynamically without rebuilding the app.
- **Tables & Zones, Staff Security & Reports:** Configure zone labels and guest limits per table, rotate Staff/Admin passkeys, review the **Daily Sales & Consumption Report**, or run **Reset Database & Sessions** after closing.

---

## How to Run & Build

### Option A: Install Pre-Built APK
1. Open the [Releases](https://github.com/Alessandre-KS/CC106T-Project---SamgyupsalOrderingSystem/releases) page.
2. Download **`SamgyupsalOrderingSystem-v1.0.8.apk`**.
3. Install and launch on your Android device (Android 7.0+ / API 24+).

### Option B: Build from Source (Android Studio / CLI)
Firebase configuration files containing project API keys are excluded from Git tracking. Before building locally:

1. Clone this repository.
2. Copy the public templates and fill in your own Firebase Android app credentials:
   - Copy `app/google-services.example.json` → `app/google-services.json`
   - Copy `.firebaserc.example` → `.firebaserc`
3. Deploy Cloud Firestore rules (`firestore.rules`) and indexes (`firestore.indexes.json`) to your Firebase project.
4. Open the folder in Android Studio and click **Run (▶)**, or run tests and build the named debug APK from the terminal:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleDebug
   ```
   The compiled APK will be generated at `app/build/outputs/apk/debug/SamgyupsalOrderingSystem-v1.0.8.apk`.

---

## Tech Stack & Repository Structure
- **Platform:** Android (Java, `minSdk 24` / `targetSdk 34`, Gradle 9 / AGP 9)
- **UI & Hardware:** Material Design 3 Components, ZXing Android Embedded (portrait QR scanner)
- **Cloud Backend:** **Firebase Cloud Firestore** (`orders`, `table_sessions`, `service_requests`, `config`)
- **Automated Tests:** JUnit 4 unit test suite (`36` tests across `8` test classes in `app/src/test`)
- **Legacy Backends (Archived):** `backend_somee/` and `backend_x10hosting/` are kept only as historical REST reference backups (`api.php` reads credentials from environment variables).
