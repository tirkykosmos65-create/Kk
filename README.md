# IronPulse — Multi-Tenant Gym Management SaaS (Android + Firebase)

IronPulse is a dark-mode (`#08080A` canvas, `#FF6A00` accents) multi-tenant Gym Management SaaS application built natively for **Android (Kotlin + Jetpack Compose + Material 3)** and backed by **Firebase Authentication (Google Sign-In via Jetpack Credential Manager)**, **Cloud Firestore**, and **Firebase Cloud Functions v2 (TypeScript)**.

> **Platform Note:** This workspace runs in the AI Studio Android runtime, so the frontend is a native responsive Android Jetpack Compose app (bottom navigation on phones, sidebar `NavigationRail` on tablets/wide screens).

---

## Features by Role

### 1. Super Admin
- View all registered gyms with search & status filters (`Pending`, `Approved`, `Suspended`, `Rejected`).
- Approve, reject, suspend, or reactivate gyms with optional status notes visible to owners.
- Platform-wide KPI summary: total gyms, active/pending counts, total members, and total confirmed revenue.
- Broadcast announcements to all gyms.
- Securely link a signed-in Google account to a gym's member record (`role: "member"`).
- Optional toggle to create and operate a personal gym without losing Super Admin privileges.

### 2. Gym Owner
- Registers a gym profile (logo via zero-permission Android Photo Picker, name, phone, address).
- **Approval Gate:** Newly created gyms strictly stay `pending` until a Super Admin approves them (enforced by `firestore.rules`).
- **Dashboard:** Total, active, expired members, today's attendance, monthly income, pending dues, new registrations, and an animated **6-month confirmed income chart**.
- **Members:** Add, edit, delete, search by name or phone, filter chips, photo picker, auto-calculated expiry from selected plan, and scannable **Member QR Pass**.
- **Plans:** Custom plans (`monthly`, `quarterly`, `half_yearly`, `yearly`, `custom`) with price and duration in days.
- **Payments (Zero Fake Success):**
  - Cash & UPI start as `pending_confirmation` and transition to `paid` **only** after the owner explicitly taps **Confirm Receipt** (with optional membership renewal extension).
  - Online gateway payments strictly remain `unverified` until your server-side webhook verifies the HMAC-SHA256 signature.
  - Native **printable receipts** (`PrintManager`) and shareable **PDF receipts** (`PdfDocument`).
- **Attendance:** One-tap daily check-in, live **CameraX + ZXing QR-code scanner** (with manual token fallback), history log, and monthly frequency report.
- **Trainers:** Photo, contact, specialty, monthly salary payroll total, and shift schedule.
- **Workouts:** Weekly workout plans with exercises, sets, reps, and direct member assignment.
- **Fee Reminders (Honest Backend Status):**
  - Checks the server-only document `gyms/{gymId}/system/reminderStatus`.
  - If Cloud Functions or WhatsApp/Twilio secrets are not deployed, displays a prominent **Automated Reminders Are NOT Active** setup screen.
  - Customizable fee & expiry templates with clickable `[Member Name]`, `[Amount]`, `[Due Date]` placeholders and live preview.
  - Manual **Send Now** queues a reminder (`queued` if backend active, `skipped_unconfigured` if not — **never faked as `sent`**).
- **Notifications:** New member, payment confirmed, fee due, expiry, and Super Admin announcements.
- **Reports & Exports:** Daily, monthly, and yearly income, pending fees ledger, active vs expired breakdown, attendance count, upcoming renewals, plus **Export PDF** and **Export Excel (`.xls` multi-sheet workbook)**.

### 3. Member
- Sees **only** their own membership expiry countdown, pending fees, QR check-in pass, payment history (with printable PDF receipts), assigned workout plans, and check-in log.

---

## Firestore Data Model

```text
admins/{uid}                           # Server/Console-managed Super Admin allowlist
users/{uid}                            # role ("super_admin"|"owner"|"member"), gymId, memberId
gyms/{gymId}                           # name, status, ownerUid, remindersConfig, KPI counters
  ├── members/{memberId}               # member profile, plan, dates, pendingFees, qrCode, memberAuthUid
  ├── plans/{planId}                   # custom membership plans
  ├── payments/{paymentId}             # cash/upi/gateway payments (strict verification rules)
  ├── attendance/{date_memberId}       # deduplicated daily check-ins (manual | qr)
  ├── trainers/{trainerId}             # coach profiles, salaries, schedules
  ├── workouts/{workoutId}             # weekly plans & assignedMemberAuthUids
  ├── reminders/{dedupeKey}            # deduplicated reminder queue & delivery history
  ├── notifications/{notificationId}   # activity alerts & admin announcements
  └── system/reminderStatus            # server-ONLY readiness doc (written solely by Cloud Functions)
```

> **Named Database ID:** This project uses the provisioned Firestore Enterprise database:
> `ai-studio-android-ironpuls-47e24ba0-ff10-4872-92a1-ab278b30c905` (configured in `app/src/main/res/values/firebase_applet_config.xml`).

---

## Beginner-Friendly Firebase Setup & Deployment Guide

### Prerequisites
1. Install [Node.js 20+](https://nodejs.org/).
2. Install the Firebase CLI:
   ```bash
   npm install -g firebase-tools
   firebase login
   ```
3. Select your Firebase project (`gen-lang-client-0846939418` or your own project ID):
   ```bash
   firebase use gen-lang-client-0846939418
   ```
4. Upgrade your Firebase project to the **Blaze (pay-as-you-go)** plan if you want to deploy scheduled Cloud Functions and call external APIs (WhatsApp / Twilio).

### Step 1: Test & Deploy Firestore Security Rules
Run the local security rules test suite against the Firestore emulator:
```bash
firebase emulators:start --only firestore --project demo-no-project
# In another terminal:
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
Deploy the rules to your named Firestore database:
```bash
firebase deploy --only firestore:rules
```

### Step 2: Configure Server-Side Secrets (WhatsApp, Twilio & Payment Webhook)
Never put API keys in Android frontend code! Store them securely in Google Cloud Secret Manager:

```bash
# Official Meta WhatsApp Business Cloud API (from developers.facebook.com)
firebase functions:secrets:set WHATSAPP_ACCESS_TOKEN
firebase functions:secrets:set WHATSAPP_PHONE_NUMBER_ID

# Twilio SMS (from console.twilio.com)
firebase functions:secrets:set TWILIO_ACCOUNT_SID
firebase functions:secrets:set TWILIO_AUTH_TOKEN
firebase functions:secrets:set TWILIO_FROM_NUMBER

# Online Payment Gateway Webhook HMAC-SHA256 Secret (from Razorpay / Stripe dashboard)
firebase functions:secrets:set PAYMENT_WEBHOOK_SECRET
```

### Step 3: Deploy Cloud Functions
```bash
cd functions
npm install
npm run build
cd ..
firebase deploy --only functions
```
This deploys:
- **`dailyFeeAndExpiryReminders`** — Runs daily at `09:00 UTC`. Sends deduplicated reminders 7 days before, 3 days before, on the due date, and every 3 days overdue until `pendingFees == 0` or the member renews. Writes live status to `gyms/{gymId}/system/reminderStatus`.
- **`processManualReminder`** — Dispatches manual **Send Now** reminders immediately via WhatsApp/Twilio and updates status to `sent` or `failed`.
- **`paymentGatewayWebhook`** — HTTPS endpoint verifying `x-webhook-signature` (HMAC-SHA256) before marking an `unverified` online gateway payment as `paid` (`gatewayVerified: true`).
- **`refreshReminderStatus`** — Callable function to refresh `system/reminderStatus` on demand.
- **`linkMemberAccount`** — Callable function allowing an approved gym owner or Super Admin to link a member's verified Google email to their member profile (`role: "member"`).

### Step 4: Configure Online Payment Gateway Webhook
Point your payment provider webhook URL to your deployed `paymentGatewayWebhook` function URL with header `x-webhook-signature` set to the hex HMAC-SHA256 digest of the raw JSON body using `PAYMENT_WEBHOOK_SECRET`:
```json
{
  "gymId": "gym_xxx",
  "paymentId": "pay_xxx",
  "gatewayOrderId": "order_xxx",
  "eventStatus": "captured",
  "referenceNo": "txn_12345"
}
```

### Step 5: Optional — Enable Firebase Storage for Cloud Photo Sync
By default, photos picked via Android's zero-permission Photo Picker are resized and cached privately inside app storage (`filesDir/media/`), and you can also paste any direct HTTPS photo URL. To enable cross-device cloud photo uploads, open the **Firebase Console → Storage → Get Started**, configure tenant-scoped Storage rules, and wire `FirebaseStorage.getInstance()` inside `PhotoPickerField`.

### Step 6: Adding Additional Super Admins
Self-signup is **strictly blocked** from creating `super_admin` or `member` roles in `firestore.rules`. To grant another user Super Admin access, create a document in Firebase Console Firestore at:
```text
/admins/{targetFirebaseAuthUid}
  email: "admin@yourdomain.com"
  createdAt: <timestamp>
```
