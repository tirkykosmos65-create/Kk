import * as crypto from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import { logger } from "firebase-functions";

const app = initializeApp();
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-ironpuls-47e24ba0-ff10-4872-92a1-ab278b30c905";
const db = getFirestore(app, DATABASE_ID);

// ---------------------------------------------------------------------------
// Server-Side Secrets (stored ONLY in Google Cloud Secret Manager)
// Set via: firebase functions:secrets:set <SECRET_NAME>
// ---------------------------------------------------------------------------
const whatsappAccessToken = defineSecret("WHATSAPP_ACCESS_TOKEN");
const whatsappPhoneNumberId = defineSecret("WHATSAPP_PHONE_NUMBER_ID");
const twilioAccountSid = defineSecret("TWILIO_ACCOUNT_SID");
const twilioAuthToken = defineSecret("TWILIO_AUTH_TOKEN");
const twilioFromNumber = defineSecret("TWILIO_FROM_NUMBER");
const paymentWebhookSecret = defineSecret("PAYMENT_WEBHOOK_SECRET");

const ALL_REMINDER_SECRETS = [
  whatsappAccessToken,
  whatsappPhoneNumberId,
  twilioAccountSid,
  twilioAuthToken,
  twilioFromNumber,
  paymentWebhookSecret,
];

function safeSecret(secret: ReturnType<typeof defineSecret>): string {
  try {
    return (secret.value() || "").trim();
  } catch {
    return "";
  }
}

function getSecretReadiness() {
  const whatsappReady =
    safeSecret(whatsappAccessToken).length > 0 &&
    safeSecret(whatsappPhoneNumberId).length > 0;
  const twilioReady =
    safeSecret(twilioAccountSid).length > 0 &&
    safeSecret(twilioAuthToken).length > 0 &&
    safeSecret(twilioFromNumber).length > 0;
  const webhookReady = safeSecret(paymentWebhookSecret).length > 0;
  return { whatsappReady, twilioReady, webhookReady };
}

function todayIsoUtc(): string {
  return new Date().toISOString().slice(0, 10);
}

function daysBetweenIso(fromIso: string, toIso: string): number {
  const from = new Date(`${fromIso}T00:00:00Z`).getTime();
  const to = new Date(`${toIso}T00:00:00Z`).getTime();
  return Math.round((to - from) / (1000 * 60 * 60 * 24));
}

function formatCurrency(amount: number): string {
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency: "USD",
    maximumFractionDigits: amount % 1 === 0 ? 0 : 2,
  }).format(amount);
}

function interpolateTemplate(
  template: string,
  memberName: string,
  amountDue: number,
  dueDate: string
): string {
  return template
    .replaceAll("[Member Name]", memberName)
    .replaceAll("[Amount]", formatCurrency(amountDue))
    .replaceAll("[Due Date]", dueDate);
}

function normalizePhoneE164(phone: string): string {
  const digits = phone.replace(/[^\d+]/g, "");
  return digits.startsWith("+") ? digits : `+${digits}`;
}

/**
 * Official Meta WhatsApp Business Cloud API (Graph v20.0)
 */
async function sendWhatsAppMessage(toPhone: string, body: string): Promise<void> {
  const token = safeSecret(whatsappAccessToken);
  const phoneId = safeSecret(whatsappPhoneNumberId);
  if (!token || !phoneId) {
    throw new Error("WhatsApp Business Cloud API credentials are missing.");
  }

  const cleanTo = normalizePhoneE164(toPhone).replace("+", "");
  const url = `https://graph.facebook.com/v20.0/${phoneId}/messages`;
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      messaging_product: "whatsapp",
      recipient_type: "individual",
      to: cleanTo,
      type: "text",
      text: { preview_url: false, body },
    }),
  });

  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`WhatsApp API ${resp.status}: ${errText.slice(0, 200)}`);
  }
}

/**
 * Official Twilio Programmable SMS REST API
 */
async function sendTwilioSms(toPhone: string, body: string): Promise<void> {
  const sid = safeSecret(twilioAccountSid);
  const token = safeSecret(twilioAuthToken);
  const from = safeSecret(twilioFromNumber);
  if (!sid || !token || !from) {
    throw new Error("Twilio SMS credentials are missing.");
  }

  const url = `https://api.twilio.com/2010-04-01/Accounts/${sid}/Messages.json`;
  const form = new URLSearchParams({
    To: normalizePhoneE164(toPhone),
    From: from,
    Body: body,
  });

  const authHeader = Buffer.from(`${sid}:${token}`).toString("base64");
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Basic ${authHeader}`,
      "Content-Type": "application/x-www-form-urlencoded",
    },
    body: form.toString(),
  });

  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`Twilio API ${resp.status}: ${errText.slice(0, 200)}`);
  }
}

async function dispatchReminderChannels(
  channel: string,
  phone: string,
  message: string
): Promise<{ status: "sent" | "failed" | "skipped_unconfigured"; error?: string }> {
  const { whatsappReady, twilioReady } = getSecretReadiness();
  const wantWa = channel === "whatsapp" || channel === "both";
  const wantSms = channel === "sms" || channel === "both";

  const canWa = wantWa && whatsappReady;
  const canSms = wantSms && twilioReady;
  if (!canWa && !canSms) {
    return {
      status: "skipped_unconfigured",
      error: "WhatsApp and Twilio secrets are not configured in Cloud Functions Secret Manager.",
    };
  }

  const errors: string[] = [];
  let succeeded = false;

  if (canWa) {
    try {
      await sendWhatsAppMessage(phone, message);
      succeeded = true;
    } catch (err) {
      errors.push(err instanceof Error ? err.message : String(err));
    }
  }
  if (canSms) {
    try {
      await sendTwilioSms(phone, message);
      succeeded = true;
    } catch (err) {
      errors.push(err instanceof Error ? err.message : String(err));
    }
  }

  if (succeeded && errors.length === 0) return { status: "sent" };
  if (succeeded) return { status: "sent", error: `Partial delivery error: ${errors.join(" | ").slice(0, 240)}` };
  return { status: "failed", error: errors.join(" | ").slice(0, 280) };
}

// ---------------------------------------------------------------------------
// 1. Scheduled Daily Cloud Function: Fee & Expiry Reminders
//    - 7 days before, 3 days before, due date, then every 3 days overdue
//    - Prevents duplicates (1 record per member + expiryDate + stage)
//    - Stops automatically once pendingFees <= 0 or member renews (expiryDate advances)
// ---------------------------------------------------------------------------
export const dailyFeeAndExpiryReminders = onSchedule(
  {
    schedule: "0 9 * * *",
    timeZone: "UTC",
    secrets: ALL_REMINDER_SECRETS,
    retryCount: 1,
  },
  async () => {
    const today = todayIsoUtc();
    const readiness = getSecretReadiness();
    const gymsSnap = await db.collection("gyms").where("status", "==", "approved").get();

    for (const gymDoc of gymsSnap.docs) {
      const gym = gymDoc.data();
      const gymId = gymDoc.id;
      const cfg = gym.remindersConfig || {};

      // Always write truthful server-only readiness status so Android app shows real status
      await gymDoc.ref.collection("system").doc("reminderStatus").set(
        {
          gymId,
          ownerUid: gym.ownerUid,
          backendDeployed: true,
          whatsappReady: readiness.whatsappReady,
          twilioReady: readiness.twilioReady,
          webhookReady: readiness.webhookReady,
          lastScheduledRunAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      if (!cfg.enabled) continue;

      const dFirst = Number(cfg.daysBeforeFirst ?? 7);
      const dSecond = Number(cfg.daysBeforeSecond ?? 3);
      const overdueEvery = Math.max(1, Number(cfg.overdueIntervalDays ?? 3));
      const channel =
        cfg.whatsappEnabled && cfg.smsEnabled
          ? "both"
          : cfg.whatsappEnabled
          ? "whatsapp"
          : cfg.smsEnabled
          ? "sms"
          : "whatsapp";

      const membersSnap = await gymDoc.ref.collection("members").get();
      for (const memDoc of membersSnap.docs) {
        const m = memDoc.data();
        if (m.status === "inactive" || !m.expiryDate) continue;

        const daysUntilExpiry = daysBetweenIso(today, m.expiryDate);
        const pendingFees = Number(m.pendingFees ?? 0);

        let stage: string | null = null;
        let template = String(cfg.messageTemplate || "Hi [Member Name], fee [Amount] due [Due Date].");

        if (pendingFees > 0) {
          if (daysUntilExpiry === dFirst) stage = "before_7d";
          else if (daysUntilExpiry === dSecond) stage = "before_3d";
          else if (daysUntilExpiry === 0) stage = "due_day";
          else if (daysUntilExpiry < 0 && Math.abs(daysUntilExpiry) % overdueEvery === 0) {
            const overdueDays = Math.abs(daysUntilExpiry);
            stage =
              overdueDays === 3
                ? "overdue_3d"
                : overdueDays === 6
                ? "overdue_6d"
                : overdueDays === 9
                ? "overdue_9d"
                : "overdue_recurring";
          }
        } else if (daysUntilExpiry === 0 || daysUntilExpiry === dSecond) {
          // Paid member whose membership is about to expire -> send renewal/expiry notice
          stage = "expiry";
          template = String(
            cfg.expiryTemplate ||
              "Hi [Member Name], your gym membership expires on [Due Date]. Renew now to avoid interruption."
          );
        }

        if (!stage) continue;

        // Deterministic dedupeKey guarantees at most ONE reminder per member + expiryDate + stage
        const overdueSuffix =
          stage === "overdue_recurring" ? `_${Math.abs(daysUntilExpiry)}d` : "";
        const dedupeKey = `${memDoc.id}_${m.expiryDate}_${stage}${overdueSuffix}`.replace(/[^a-zA-Z0-9_-]/g, "_");
        const reminderRef = gymDoc.ref.collection("reminders").doc(dedupeKey);

        const message = interpolateTemplate(template, m.name, pendingFees, m.expiryDate);

        // Atomic create lock prevents race-condition duplicates across retries
        try {
          await reminderRef.create({
            gymId,
            ownerUid: gym.ownerUid,
            memberId: memDoc.id,
            memberName: m.name,
            memberPhone: m.phone,
            expiryDate: m.expiryDate,
            stage,
            channel,
            amountDue: pendingFees,
            message,
            status: "queued",
            dedupeKey,
            triggeredBy: "scheduled",
            createdAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          });
        } catch {
          // Document already exists -> duplicate prevented!
          continue;
        }

        const result = await dispatchReminderChannels(channel, m.phone, message);
        await reminderRef.update({
          status: result.status,
          ...(result.error ? { errorMessage: result.error } : {}),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }
    logger.info("Completed dailyFeeAndExpiryReminders run", { today, count: gymsSnap.size });
  }
);

// ---------------------------------------------------------------------------
// 2. Manual "Send Now" Reminder Trigger
// ---------------------------------------------------------------------------
export const processManualReminder = onDocumentCreated(
  {
    document: "gyms/{gymId}/reminders/{reminderId}",
    database: DATABASE_ID,
    secrets: ALL_REMINDER_SECRETS,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    if (data.triggeredBy !== "manual" || data.status !== "queued") return;

    const result = await dispatchReminderChannels(
      String(data.channel || "whatsapp"),
      String(data.memberPhone || ""),
      String(data.message || "")
    );
    await snap.ref.update({
      status: result.status,
      ...(result.error ? { errorMessage: result.error } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
);

// ---------------------------------------------------------------------------
// 3. Payment Gateway Webhook (HMAC-SHA256 verified ONLY)
//    Transitions unverified online gateway payments -> paid + gatewayVerified: true
// ---------------------------------------------------------------------------
export const paymentGatewayWebhook = onRequest(
  { secrets: [paymentWebhookSecret] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method Not Allowed" });
      return;
    }

    const secret = safeSecret(paymentWebhookSecret);
    if (!secret) {
      res.status(503).json({ error: "Webhook secret is not configured on server." });
      return;
    }

    const signature = String(req.header("x-webhook-signature") || "").trim();
    const rawBody = req.rawBody ? req.rawBody.toString("utf8") : JSON.stringify(req.body || {});
    const expected = crypto.createHmac("sha256", secret).update(rawBody).digest("hex");

    const sigBuf = Buffer.from(signature, "utf8");
    const expBuf = Buffer.from(expected, "utf8");
    if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
      res.status(401).json({ error: "Invalid webhook signature." });
      return;
    }

    const { gymId, paymentId, gatewayOrderId, eventStatus, referenceNo } = req.body || {};
    if (!gymId || !paymentId || !eventStatus) {
      res.status(400).json({ error: "Missing gymId, paymentId, or eventStatus." });
      return;
    }

    const gymRef = db.collection("gyms").doc(String(gymId));
    const payRef = gymRef.collection("payments").doc(String(paymentId));

    await db.runTransaction(async (tx) => {
      const paySnap = await tx.get(payRef);
      if (!paySnap.exists) throw new Error("Payment not found.");
      const payment = paySnap.data()!;
      if (payment.method !== "gateway") throw new Error("Not a gateway payment.");
      if (payment.status === "paid" && payment.gatewayVerified === true) return; // Idempotent
      if (gatewayOrderId && payment.gatewayOrderId && payment.gatewayOrderId !== gatewayOrderId) {
        throw new Error("Gateway order ID mismatch.");
      }

      if (eventStatus === "captured" || eventStatus === "succeeded") {
        const memRef = gymRef.collection("members").doc(String(payment.memberId));
        const memSnap = await tx.get(memRef);

        tx.update(payRef, {
          status: "paid",
          gatewayVerified: true,
          confirmedAt: FieldValue.serverTimestamp(),
          ...(referenceNo ? { referenceNo: String(referenceNo).slice(0, 120) } : {}),
          updatedAt: FieldValue.serverTimestamp(),
        });

        if (memSnap.exists) {
          const curPending = Number(memSnap.data()!.pendingFees ?? 0);
          tx.update(memRef, {
            pendingFees: Math.max(0, curPending - Number(payment.amount ?? 0)),
            updatedAt: FieldValue.serverTimestamp(),
          });
        }

        tx.update(gymRef, {
          totalConfirmedRevenue: FieldValue.increment(Number(payment.amount ?? 0)),
          updatedAt: FieldValue.serverTimestamp(),
        });
      } else if (eventStatus === "failed") {
        tx.update(payRef, {
          status: "failed",
          gatewayVerified: false,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });

    res.status(200).json({ ok: true });
  }
);

// ---------------------------------------------------------------------------
// 4. Callable: Refresh server-only Reminder Backend Status doc
// ---------------------------------------------------------------------------
export const refreshReminderStatus = onCall(
  { secrets: ALL_REMINDER_SECRETS },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");
    const gymId = String(request.data?.gymId || "");
    if (!gymId) throw new HttpsError("invalid-argument", "gymId is required.");

    const gymRef = db.collection("gyms").doc(gymId);
    const gymSnap = await gymRef.get();
    if (!gymSnap.exists) throw new HttpsError("not-found", "Gym not found.");
    const gym = gymSnap.data()!;
    if (gym.ownerUid !== uid) throw new HttpsError("permission-denied", "Only the gym owner may refresh status.");

    const readiness = getSecretReadiness();
    await gymRef.collection("system").doc("reminderStatus").set(
      {
        gymId,
        ownerUid: gym.ownerUid,
        backendDeployed: true,
        ...readiness,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    return { backendDeployed: true, ...readiness };
  }
);

// ---------------------------------------------------------------------------
// 5. Callable: Securely Link Member Auth Account (never via self-signup!)
// ---------------------------------------------------------------------------
export const linkMemberAccount = onCall(async (request) => {
  const callerUid = request.auth?.uid;
  if (!callerUid) throw new HttpsError("unauthenticated", "Sign in required.");

  const gymId = String(request.data?.gymId || "");
  const memberId = String(request.data?.memberId || "");
  const memberEmail = String(request.data?.memberEmail || "").trim().toLowerCase();
  if (!gymId || !memberId || !memberEmail) {
    throw new HttpsError("invalid-argument", "gymId, memberId, and memberEmail are required.");
  }

  const gymSnap = await db.collection("gyms").doc(gymId).get();
  if (!gymSnap.exists) throw new HttpsError("not-found", "Gym not found.");
  const isOwner = gymSnap.data()!.ownerUid === callerUid && gymSnap.data()!.status === "approved";
  const isAdmin = (await db.collection("admins").doc(callerUid).get()).exists;
  if (!isOwner && !isAdmin) {
    throw new HttpsError("permission-denied", "Only an approved gym owner or Super Admin may link members.");
  }

  const targetUser = await getAuth().getUserByEmail(memberEmail);
  const memberRef = db.collection("gyms").doc(gymId).collection("members").doc(memberId);
  const memberSnap = await memberRef.get();
  if (!memberSnap.exists) throw new HttpsError("not-found", "Member record not found.");

  const batch = db.batch();
  batch.set(
    db.collection("users").doc(targetUser.uid),
    {
      role: "member",
      displayName: targetUser.displayName || memberSnap.data()!.name,
      email: targetUser.email || memberEmail,
      gymId,
      memberId,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
  batch.update(memberRef, {
    memberAuthUid: targetUser.uid,
    email: memberEmail,
    updatedAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();

  return { linkedUid: targetUser.uid, role: "member", gymId, memberId };
});
