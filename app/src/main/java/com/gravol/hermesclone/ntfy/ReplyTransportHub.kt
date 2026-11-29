package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.net.WsClient

/**
 * vc78 review-fix: the reply service REUSES the app's live authenticated gateway
 * socket when the app owns one, instead of opening a second socket.
 *
 * Why (VERIFIED, tui_gateway/methods_prompt.py prompt.submit handler):
 *   "Re-bind to the current transport: streaming must stay on the active
 *    websocket" — prompt.submit itself calls _rebind_live_transport(sid, session,
 *    current_transport()). So a reply submitted on a SECOND socket steals the
 *    session's event stream from the app's open chat even if the service never
 *    calls session.resume itself. The old "documented limitation" was a real
 *    functional regression: the open chat stopped receiving events mid-turn.
 *
 * Fix shape (minimal, no server change, no invented RPC flags): the service runs
 * in the app process, so AppViewModel registers its live (gatewayId, WsClient)
 * here; the reply service submits on THAT socket, where events keep flowing to
 * the chat as usual. When no app-owned socket exists (app not running, or the
 * reply's gateway differs from the connected one — nothing to steal), the
 * service falls back to its own short-lived connection.
 */
object ReplyTransportHub {
    @Volatile
    private var entry: Pair<String, WsClient>? = null

    fun register(gatewayId: String, ws: WsClient) {
        if (gatewayId.isNotEmpty()) entry = gatewayId to ws
    }

    /** Identity-checked: a stale socket's close must not unregister a newer one. */
    fun unregister(ws: WsClient) {
        if (entry?.second === ws) entry = null
    }

    /** The app-owned open socket for this gateway, or null. */
    fun forGateway(gatewayId: String): WsClient? =
        entry?.takeIf { it.first == gatewayId && it.second.isOpen }?.second
}
