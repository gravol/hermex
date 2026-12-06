package com.gravol.hermesclone.model

/**
 * vc101: process-wide "which chat is on screen right now" signal — the client-side
 * watched-chat guard for ntfy turn cards (docs/ntfy-delivery.md, Quiet-while-watching).
 *
 * Written ONLY from the code that owns the values (AppViewModel.openChat/closeChat and
 * the process lifecycle observer) — never from Compose composition effects. The ordering
 * trap that left the predecessor app's visibleSessionId permanently "" was exactly that:
 * a composition effect writing state the owning function should publish.
 *
 * Read at notification post time by NtfyNotifications.post(). Both the writer and the
 * reader live in the same process (the ntfy subscription is a foreground service inside
 * the app), so a plain @Volatile singleton is sufficient — no IPC, no flow plumbing.
 */
object WatchedChat {
    /** Long session id of the chat currently on screen; "" when no chat is open. */
    @Volatile var sessionId: String = ""

    /** App in the foreground (ProcessLifecycleOwner). Fail-safe default: false → loud. */
    @Volatile var appForeground: Boolean = false

    fun onChatOpen(longId: String) {
        if (longId.isNotBlank()) sessionId = longId
    }

    /** Clear only our own claim — a different chat's key is never wiped by this one. */
    fun onChatClose(longId: String?) {
        if (longId == null || sessionId == longId) sessionId = ""
    }

    /** True when a card for [id] belongs to the chat on screen while the app is foregrounded. */
    fun isWatching(id: String?): Boolean =
        appForeground && sessionId.isNotEmpty() && !id.isNullOrEmpty() && id == sessionId
}