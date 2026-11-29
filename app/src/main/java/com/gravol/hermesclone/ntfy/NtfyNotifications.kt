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
import com.gravol.hermesclone.MainActivity
import com.gravol.hermesclone.R
import com.gravol.hermesclone.model.NtfyTopicEntry

/**
 * vc77: notification channels + posting for the ntfy rail.
 *
 * Category gating is ONLY from the user's explicit `topic=category` assignment —
 * topic names are never guessed. Generic topics (no assignment) land on the generic
 * Messages channel, which is not gated by any category toggle (documented honestly in
 * docs/ntfy-delivery.md: with no frame metadata and no assignment, nothing else can be
 * reliably classified).
 *
 * Click policy: the ntfy `click` field is DELIBERATELY ignored for now — launching an
 * arbitrary publisher-supplied URI is an open redirect / credential-scheme surface, and
 * correct-session routing (hermex://session/<id>) does not exist in this lineage yet.
 * Every notification's content tap opens THIS app only. Deferred, not silently wired.
 */
object NtfyNotifications {
    const val CHANNEL_GENERIC = "ntfy_messages"
    const val CHANNEL_SERVICE = "ntfy_service"
    const val ONGOING_ID = 7701
    internal const val MSG_ID_BASE = 7710
    internal const val MSG_ID_SPAN = 900
    /** Message notifications always carry this tag (defense in depth alongside the
     *  provably disjoint id range: 7710..8609 can never equal ONGOING_ID 7701). */
    const val MSG_TAG = "ntfy_msg"

    /**
     * Stable notification id for a message id. MUST use floorMod: `%` in Kotlin/Java
     * returns a NEGATIVE remainder for negative hashCodes, and
     * `7710 + (hash % 900)` could therefore land exactly on ONGOING_ID 7701 and
     * replace the FGS Stop/status card. floorMod keeps the result in
     * [MSG_ID_BASE, MSG_ID_BASE + MSG_ID_SPAN) — provably disjoint from ONGOING_ID.
     */
    fun messageNotificationId(id: String?): Int =
        MSG_ID_BASE + Math.floorMod(id?.hashCode() ?: 0, MSG_ID_SPAN)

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

    /** Post one message notification. Returns the notification id used. */
    fun post(ctx: Context, topic: NtfyTopicEntry, frame: NtfyFrame): Int {
        val open = PendingIntent.getActivity(
            ctx, frame.id?.hashCode() ?: MSG_ID_BASE,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = frame.title?.take(120) ?: topic.name
        val text = (frame.message ?: "").take(400).ifBlank { "Notification on ${topic.name}" }
        val high = (frame.priority ?: 0) >= 4
        return NotificationCompat.Builder(ctx, channelFor(topic, frame.priority))
            .setSmallIcon(R.drawable.ic_ntfy_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(if (high) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
            .let { n ->
                val id = messageNotificationId(frame.id ?: topic.name)
                ctx.getSystemService(NotificationManager::class.java).notify(MSG_TAG, id, n)
                id
            }
    }
}
