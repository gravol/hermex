package com.gravol.hermesclone.ntfy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.gravol.hermesclone.MainActivity
import com.gravol.hermesclone.R
import com.gravol.hermesclone.model.NtfyConfig
import com.gravol.hermesclone.model.NtfyTopicEntry
import com.gravol.hermesclone.model.NotificationRouting
import com.gravol.hermesclone.model.SavedGateway
import com.gravol.hermesclone.model.WatchedChat
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * vc77: notification channels + posting for the ntfy rail.
 *
 * Category gating is ONLY from the user's explicit `topic=category` assignment —
 * topic names are never guessed. Generic topics (no assignment) land on the generic
 * Messages channel, which is not gated by any category toggle (documented honestly in
 * docs/ntfy-delivery.md: with no frame metadata and no assignment, nothing else can be
 * reliably classified).
 *
 * vc78 click policy (replaces the vc77 "ignore all clicks" policy): the ntfy `click`
 * field is consumed ONLY when it parses to exactly `hermex://session/<id>` under the
 * strict rules in [NotificationRouting]. A valid link becomes an EXPLICIT PendingIntent
 * to THIS app's MainActivity carrying the session id as an extra — never an implicit or
 * external intent, never a browser/other-app hand-off. Anything else (bad scheme, host,
 * path, query, credentials in the URI, oversized id) falls back to the plain app-open
 * intent exactly as before. Navigation is by the validated id only — never by matching
 * message text.
 *
 * Inline reply (vc78): a session-linked notification carries a RemoteInput "Reply"
 * action ONLY when the user has configured the gateway/profile association
 * (Settings ▸ Notifications ▸ Session links). The reply routes through the authenticated
 * gateway session (NtfyReplyService → session.resume + prompt.submit) — it is NEVER a
 * blind POST to an ntfy inbound topic (that would create a separate ntfy chat instead of
 * answering THIS session). The RemoteInput PendingIntent is FLAG_MUTABLE because Android
 * requires mutability to attach RemoteInput results; the intent itself is an explicit
 * component intent to this app's non-exported service, and every routing extra
 * (session id, gateway id, profile) is written by our own code at post time.
 */
object NtfyNotifications {
    const val CHANNEL_GENERIC = "ntfy_messages"
    const val CHANNEL_SERVICE = "ntfy_service"
    /** LOW card while an inline reply is in flight (its own id, never a message id). */
    const val CHANNEL_REPLY = "ntfy_reply"
    /** vc101: quiet rail — the on-screen chat's cards post here SILENTLY (no sound,
     *  vibration or badge), same notification id + Reply action as the loud card. */
    const val CHANNEL_QUIET = "ntfy_quiet"
    const val ONGOING_ID = 7701
    internal const val MSG_ID_BASE = 7710
    internal const val MSG_ID_SPAN = 900
    /** Reply-in-flight card: fixed id, disjoint from 7701 and 7710..8609. */
    const val REPLY_PROGRESS_ID = 8610
    /** Reply outcomes (answered / failed / unconfirmed), keyed per session:
     *  8620..8919 — provably disjoint from ONGOING_ID and the message-id range. */
    internal const val REPLY_RESULT_BASE = 8620
    internal const val REPLY_RESULT_SPAN = 300
    /** Message notifications always carry this tag (defense in depth alongside the
     *  provably disjoint id range: 7710..8609 can never equal ONGOING_ID 7701). */
    const val MSG_TAG = "ntfy_msg"
    /** RemoteInput key the reply service reads. */
    const val KEY_REPLY_TEXT = "reply_text"

    /** hm_local keys for the user-configured session-link association. */
    const val PREF_LINK_GW = "ntfy_link_gw"
    const val PREF_LINK_PROFILE = "ntfy_link_profile"

    /** Stable notification id for a message id. MUST use floorMod: `%` in Kotlin/Java
     *  returns a NEGATIVE remainder for negative hashCodes, and
     *  `7710 + (hash % 900)` could therefore land exactly on ONGOING_ID 7701 and
     *  replace the FGS Stop/status card. floorMod keeps the result in
     *  [MSG_ID_BASE, MSG_ID_BASE + MSG_ID_SPAN) — provably disjoint from ONGOING_ID.
     */
    fun messageNotificationId(id: String?): Int =
        MSG_ID_BASE + Math.floorMod(id?.hashCode() ?: 0, MSG_ID_SPAN)

    /** Per-session reply-outcome id: 8620..8919, disjoint from every other id here. */
    fun replyResultId(sessionId: String): Int =
        REPLY_RESULT_BASE + Math.floorMod(sessionId.hashCode(), REPLY_RESULT_SPAN)

    private val categoryChannels = mapOf(
        "agent" to "ntfy_agent",
        "approvals" to "ntfy_approvals",
        "automations" to "ntfy_automations",
        "gateway" to "ntfy_gateway",
    )

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_GENERIC, "Messages", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Messages from your ntfy server" })
        categoryChannels.values.forEach { id ->
            nm.createNotificationChannel(NotificationChannel(
                id, id.substringAfter("ntfy_").replaceFirstChar(Char::uppercase),
                NotificationManager.IMPORTANCE_DEFAULT))
        }
        // The FGS ongoing card: persistent, LOW importance, no sound/badge.
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_SERVICE, "Delivery service", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Keeps your ntfy subscription connected"; setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_REPLY, "Reply sending", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Inline notification reply in flight"; setShowBadge(false) })
        // vc101: watched-chat quiet rail — LOW importance, silent, no badge. Card
        // content is IDENTICAL to the loud path; only the alerting is muted while
        // the user is looking at that session (WatchedChat guard in post()).
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_QUIET, "Watched chats", NotificationManager.IMPORTANCE_LOW)
            .apply {
                description = "Turn cards for the chat on your screen — silent"
                setShowBadge(false); setSound(null, null); enableVibration(false)
            })
    }

    fun hasNotifPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun channelFor(topic: NtfyTopicEntry, priority: Int?): String {
        // A high-priority message keeps DEFAULT importance on its channel; the
        // channel choice is category-or-generic only (never topic-name magic).
        return topic.category?.let { categoryChannels[it] } ?: CHANNEL_GENERIC
    }

    /** Sanitized status line for the ongoing card (never the token, never secrets). */
    fun ongoingNotification(ctx: Context, status: String): Notification {
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = android.app.PendingIntent.getService(
            ctx, 1, Intent(ctx, NtfySubscriptionService::class.java)
                .setAction(NtfySubscriptionService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(ctx, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_ntfy_stat)
            .setContentTitle("ntfy delivery")
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Stop", stop)
            .build()
    }

    /** The user's session-link association: gateway id ("" = unset) + profile. */
    fun linkAssociation(ctx: Context): Pair<String, String> {
        val p = ctx.getSharedPreferences("hm_local", Context.MODE_PRIVATE)
        return (p.getString(PREF_LINK_GW, "") ?: "") to
            (p.getString(PREF_LINK_PROFILE, "") ?: "")
    }

    /** Resolve the associated saved gateway WITHOUT ever logging its password.
     *  Reads the same `gateways` prefs store the switcher uses. */
    fun findLinkGateway(ctx: Context, gwId: String): SavedGateway? {
        if (gwId.isEmpty()) return null
        val raw = ctx.getSharedPreferences("gateways", Context.MODE_PRIVATE)
            .getString("gateways", null) ?: return null
        return runCatching {
            Json { ignoreUnknownKeys = true }
                .decodeFromString(ListSerializer(SavedGateway.serializer()), raw)
                .firstOrNull { it.id == gwId }
        }.getOrNull()
    }

    /** Explicit app-open intent carrying the validated session id (immutable —
     *  RemoteInput is never on this one). */
    private fun openSessionIntent(ctx: Context, sessionId: String, title: String, requestCode: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_OPEN_SESSION, sessionId)
            putExtra(MainActivity.EXTRA_OPEN_TITLE, title)
        }
        return PendingIntent.getActivity(
            ctx, requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * RemoteInput Reply action. MUTABLE is required by the platform for the PendingIntent
     * that carries RemoteInput results (an immutable PI here throws at build time and the
     * notification dies silently — a fact inherited from the predecessor app's audit).
     * The surface stays locked down: explicit component to our NON-exported service, and
     * all routing extras are written here from validated values, never from the frame.
     */
    fun replyAction(ctx: Context, sessionId: String, title: String, gwId: String, profile: String):
        NotificationCompat.Action {
        val i = Intent(ctx, NtfyReplyService::class.java).apply {
            putExtra(NtfyReplyService.EXTRA_SESSION_ID, sessionId)
            putExtra(NtfyReplyService.EXTRA_TITLE, title)
            putExtra(NtfyReplyService.EXTRA_GW_ID, gwId)
            putExtra(NtfyReplyService.EXTRA_PROFILE, profile)
        }
        val pi = PendingIntent.getService(
            ctx, Math.floorMod(sessionId.hashCode(), 100_000) + 20_000, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send, "Reply", pi)
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY_TEXT).setLabel("Reply").build())
            .build()
    }

    /** True when the association exists AND names a still-saved gateway — the
     *  fail-closed gate for offering the Reply affordance at all. */
    fun replyReady(ctx: Context): Boolean {
        val (gwId, _) = linkAssociation(ctx)
        return gwId.isNotEmpty() && findLinkGateway(ctx, gwId) != null
    }

    /** Post one message notification. Returns the notification id used. */
    fun post(ctx: Context, topic: NtfyTopicEntry, frame: NtfyFrame): Int {
        val title = frame.title?.take(120) ?: topic.name
        val text = (frame.message ?: "").take(400).ifBlank { "Notification on ${topic.name}" }
        val high = (frame.priority ?: 0) >= 4
        val id = messageNotificationId(frame.id ?: topic.name)

        // vc78: validated session deep link → exact-session tap + (when the user
        // associated a gateway/profile) the inline Reply affordance. The turnwatch
        // title is "Turn finished | <chat title>"; strip the prefix so the chat
        // header and the card describe the same session the same way.
        val link = NotificationRouting.parseSessionClick(frame.click)
        // vc101: quiet-while-watching — a card for the session on screen (app
        // foregrounded) posts SILENT on its own LOW channel: same id, Reply action
        // kept. Never a skip: visibility can change a second later, and a skipped
        // card is gone with its inline-reply affordance. A loud push for the same
        // message id later REPLACES the quiet card (same notification id).
        val quiet = link != null && WatchedChat.isWatching(link.sessionId)
        val (gwId, profile) = linkAssociation(ctx)
        val contentIntent = if (link != null) {
            openSessionIntent(ctx, link.sessionId, title.substringAfter(" | ").ifBlank { "Hermes" }, id)
        } else {
            PendingIntent.getActivity(
                ctx, frame.id?.hashCode() ?: MSG_ID_BASE,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val builder = NotificationCompat.Builder(
            ctx, if (quiet) CHANNEL_QUIET else channelFor(topic, frame.priority))
            .setSmallIcon(R.drawable.ic_ntfy_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(if (high) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        if (link != null && gwId.isNotEmpty() && findLinkGateway(ctx, gwId) != null)
            builder.addAction(replyAction(ctx, link.sessionId, title.substringAfter(" | ").ifBlank { "Hermes" }, gwId, profile))
        if (quiet) builder.setSilent(true) // vc101: belt-and-suspenders over the LOW channel
        val n = builder.build()
        ctx.getSystemService(NotificationManager::class.java).notify(MSG_TAG, id, n)
        return id
    }

    // ---- vc78: inline-reply outcome surface (NtfyReplyService) ----------------
    // Every outcome takes the gateway/profile route captured AT SUBMISSION TIME:
    // the card's Reply action must follow the same association the reply actually
    // used, never a re-read of mutable global association state (the user may have
    // changed Settings while the turn was running).

    fun postReplyProgress(ctx: Context, title: String): Notification {
        ensureChannels(ctx)
        val label = if (title.isNotBlank()) " to $title" else ""
        return NotificationCompat.Builder(ctx, CHANNEL_REPLY)
            .setSmallIcon(R.drawable.ic_ntfy_stat)
            .setContentTitle("Sending reply$label…")
            .setContentText("Through your gateway — the answer lands in the same session.")
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** The turn answered (ONLY for an idle-claimed submit — see ReplyCorrelation):
     *  same per-session card id, Reply action kept so the loop chains. */
    fun postReplyAnswered(ctx: Context, sessionId: String, title: String,
                          gwId: String, profile: String, answer: String) {
        postReplyOutcome(ctx, sessionId, title, gwId, profile,
            title.ifBlank { "Hermes" },
            answer.take(400).ifBlank { "Your reply was answered." }, false, false)
    }

    /** Accepted without an answerable turn: busy-injected / queued / unclear status.
     *  Honest, preview-free; NOT a failure, so no Retry action (the prompt may well
     *  have been admitted — re-tapping Reply would duplicate). */
    fun postReplyAccepted(ctx: Context, sessionId: String, title: String,
                          gwId: String, profile: String, line: String) {
        postReplyOutcome(ctx, sessionId, title, gwId, profile,
            (title.ifBlank { "Hermes" }) + " — reply accepted", line, false, false)
    }

    /** Known-rejected BEFORE the gateway could admit the prompt: retry is a tap. */
    fun postReplyFailed(ctx: Context, sessionId: String, title: String,
                        gwId: String, profile: String, reason: String) {
        postReplyOutcome(ctx, sessionId, title, gwId, profile,
            (title.ifBlank { "Hermes" }) + " — reply failed",
            "$reason · Tap Reply to try again.", true, false)
    }

    /** Submitted but outcome unconfirmed. Deliberately NOT claimed as failed or
     *  delivered: the prompt may have reached the gateway and produced a turn we
     *  never saw finish. The copy states only what the code knows. */
    fun postReplyUnconfirmed(ctx: Context, sessionId: String, title: String,
                             gwId: String, profile: String, line: String) {
        postReplyOutcome(ctx, sessionId, title, gwId, profile,
            (title.ifBlank { "Hermes" }) + " — no confirmation", line, true, true)
    }

    private fun postReplyOutcome(ctx: Context, sessionId: String, title: String,
                                 gwId: String, profile: String,
                                 cardTitle: String, cardText: String,
                                 retry: Boolean, warn: Boolean) {
        ensureChannels(ctx)
        val open = openSessionIntent(ctx, sessionId, title, replyResultId(sessionId))
        val b = NotificationCompat.Builder(ctx, CHANNEL_GENERIC)
            .setSmallIcon(R.drawable.ic_ntfy_stat)
            .setContentTitle(cardTitle.take(120))
            .setContentText(cardText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cardText))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (retry && gwId.isNotEmpty() && findLinkGateway(ctx, gwId) != null)
            b.addAction(replyAction(ctx, sessionId, title, gwId, profile))
        if (warn) b.setOnlyAlertOnce(false)
        ctx.getSystemService(NotificationManager::class.java)
            .notify(MSG_TAG, replyResultId(sessionId), b.build())
    }

    /** Cancel THIS job's progress card only (per-job ids — never a shared id). */
    fun cancelReplyProgress(ctx: Context, id: Int) =
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(id) }
}
