# ntfy delivery (vc77 / 0.5.28-ntfy)

App-native background notification delivery via a **user-configured ntfy server**.
This is the intentional and ONLY background transport in this app lineage.

## Transport policy — why there is no "native push" to disable

This clone lineage **never contained Nous/FCM native push**:

* No Firebase/GMS dependency has ever existed in `app/build.gradle.kts`.
* No `FirebaseMessagingService`, token registration, push receiver or
  `POST_NOTIFICATIONS` path existed before vc77 (verified by full-tree grep and
  on-device `dumpsys package` at HEAD 5d427ac8 — audit:
  `../work/notification-ntfy-plan.md` §1, evidence under `../work/ntfy-vc77/`).

So "preserve the old native push by disabling it" resolves to: **there is nothing
to comment out or feature-flag — and nothing was deleted.** The official
`ai.nousresearch.hermes.mobile` app (separate product, on-device reference) and
HermexV3 (`com.hermex.v3`, separate app with its own working ntfy rail) are
untouched and remain the places where vendor push / the predecessor rail live.
Source comments stating this policy live in `AndroidManifest.xml`,
`ui/SettingsSubScreens.kt` (Notifications screen) and
`state/AppViewModel.kt` (ntfy section header).

## Architecture (smallest working slice)

```
Settings ▸ Notifications ▸ "ntfy Delivery"        (ui/SettingsSubScreens.kt)
   server URL · topics · optional bearer token · master switch · Test Connection
        │ persisted in hm_local (ntfy_* keys); token NEVER in UiState/logs/export
        ▼
NtfySubscriptionService (ntfy/NtfySubscriptionService.kt)
   foreground service, type=specialUse (persistent user-configured delivery
   subscription; NOT dataSync — no quota semantics; NOT remoteMessaging —
   reserved for vendor chat-app message sync)
   ONE OkHttp WebSocket: ws(s)://host/<t1,t2,...>/ws?since=<cursor>
   reconnect backoff 5s→60s · Stop action persists ntfy_enabled=false
        │ frame → NtfyFrames.parse → NtfyCursorStore (cursor + id dedupe,
        │ persisted per server+topic) → category gate → NtfyNotifications.post
        ▼
Notification channels: ntfy_messages (generic) + ntfy_{agent,approvals,
automations,gateway} (explicit assignment) + ntfy_service (LOW, ongoing)
VISIBILITY_PRIVATE · content tap opens THIS app only
```

Measured protocol facts (live probe 2026-11-28, `../work/ntfy-vc77/probe-output.txt`):
WS endpoint is `/<topic>/ws` (the bare `/ws` is an SPA catch-all that answers 200 +
HTML); frames carry `event` not `type`; ntfy accepts NO client frames; ids are
base64 snowflakes and are NOT order-comparable — the cursor is the `time` field,
dedupe is by id. **`since=latest` replays the newest retained message** (measured),
so a fresh subscription pins `since=<now>` instead; reconnects use `cursor − 5 s`
with persisted id dedupe, which survives process restart.

## Fail-closed rules

* Server, topics, token and the master switch default **empty/off**. No compiled-in
  dev-server addresses, no auto-subscribed public topics, no fallback rail.
* Enabled-but-incomplete config → service never starts; status row shows
  `not configured`.
* `POST_NOTIFICATIONS` must be granted; enabling from the UI requests it first.
* No `BOOT_COMPLETED` receiver — no boot auto-start is promised because none is
  implemented; the rail re-arms only when the app itself is opened.

## Cleartext policy and its residual limitation

`NtfyConfig.validateServerUrl` accepts `https://` for any host, and `http://` ONLY
for hosts provably private without DNS: loopback, RFC1918, link-local and the
100.64.0.0/10 CGNAT/Tailscale range as **literal IPs**. Hostnames that would need
a DNS answer to classify are refused for cleartext.

Residual limitation (documented, not silently ignored): the manifest keeps the
pre-existing global `android:usesCleartextTraffic="true"` (a global config change
was out of scope), and `network_security_config` CANNOT scope cleartext to a
runtime-configured host — it is static XML. So the app-side config validation
above is the actual enforcement point; a malicious preference write could still
make OkHttp speak cleartext to a public host. Tightening this properly (per-host
dynamic network policy) is deferred.

## Category gating — honest scope

The existing `cp_notif_*` toggles gate ONLY topics the user explicitly assigned a
category to, via the Topics field syntax `topic=agent|approvals|automations|gateway`.
Topic names are never magic-matched. Generic topics (no assignment) arrive on the
generic Messages channel ungated — with no frame metadata and no assignment there
is nothing that can be reliably classified, and the UI says so.

## Click / deep-link policy

The ntfy `click` field is **deliberately ignored**: launching a publisher-supplied
URI is an open-redirect / credential-scheme surface, and correct-session routing
(`hermex://session/<id>`) does not exist in this lineage. Every notification's tap
opens this app (MainActivity). Deferred: session deep links (needs an intent
scheme + verified routing), inline reply (needs an inbound topic contract — never
existed in this clone), turn-finished end-to-end semantics (separate from generic
delivery; not claimed).

## Test Connection semantics

`Test Connection` = authenticated, NON-publishing `GET /<first-topic>/json?poll=1`
using the SAME server + SAME bearer token as the subscription. It proves
reachability + read auth only — the UI states it is not proof a push reaches the
phone. No publish side effects, no subscription opened.

## Token handling

`ntfy_token` is stored in `hm_local` only. It is never placed in `UiState`, never
logged, never written to status/error strings (service `sanitize()` strips it), and
the Debug export masks every pref key containing `password` or `token` (all stores).
The settings field is write-only: it shows whether a token is stored, never its
value, with an explicit Clear action.

## Revert / removal instructions

To remove the feature entirely (revert to vc76 behavior):

1. Delete `model/NtfyConfig.kt`, `ntfy/`, `res/drawable/ic_ntfy_stat.xml`,
   `test/.../ntfy/`.
2. In `AndroidManifest.xml` remove the POST_NOTIFICATIONS / FOREGROUND_SERVICE*
   permissions and the `<service>` block.
3. In `AppViewModel.kt` remove the `ntfy*` UiState fields, the "vc77: ntfy
   delivery config" section and the `loadNtfy()/ensureNtfyService()` calls in
   `init` (keep the token-masking lines — they are generic).
4. In `SettingsSubScreens.kt` remove `NtfyDeliverySection` and its call; the
   category toggles keep working as pure prefs (vc76 state).
5. App data: `ntfy_*` keys in `hm_local` become inert leftovers.

No server, gateway or other-app state was changed by this feature; nothing else
needs reverting.

## vc77 parent-review fix pass (same versionCode, unpublished — re-verified 2026-11-28)

Six reviewed findings fixed; all device-re-verified on the bench:

1. **Notification-id namespace**: message ids are now
   `7710 + floorMod(hash, 900)` (was `%`, whose negative remainder could land on
   the ongoing-card id 7701 and replace the FGS Stop/status card). Range
   7710..8609 is provably disjoint from 7701; messages also carry tag
   `ntfy_msg`. Regression test brute-forces the adversarial collision case.
2. **Case sensitivity**: `normalizedServerUrl` lowercases only scheme+host and
   PRESERVES path case/encoding (URL paths are case-sensitive); path dot-segments
   and `%2e` traversal are rejected. Topic names are case-sensitive end to end
   (`foo` ≠ `Foo`: distinct cursors + dedupe). `serverId` is now SHA-256 (16 hex)
   of the canonical URL — `String.hashCode` was collision-prone and a collision
   would silently share cursor/seen state across servers.
3. **Lifecycle**: every start/reload/stop bumps a generation counter; the old
   loop job AND socket are always cancelled first, and every listener callback
   of a superseded connection is a no-op (no stale status/cursor/notify).
   `stopRequested` resets only at a validated start boundary. ACTION_STOP
   (user Stop) persists `ntfy_enabled=false`; ACTION_RELOAD is the internal
   transport stop and NEVER touches the preference (a temporarily invalid config
   no longer silently disables the user's intent). FGS-start failure degrades to
   a sanitized status instead of crashing.
4. **Test Connection bounds**: dedicated probe client (derived from the shared
   one) with a 10s callTimeout, `followRedirects(false)` (a 3xx is REPORTED,
   never followed — no bearer token forwarded to another origin, no
   https→public-http cleartext bypass), and a hard 64KiB body cap. JVM tests use
   a local raw-ServerSocket fixture incl. a deliberately hanging endpoint.
5. **Per-topic first connect**: topics without a cursor get a per-topic
   watermark (server time from the `open` frame); frames older than the
   watermark on a fresh topic are dropped BEFORE dedupe/cursor. Adding a new
   topic to an existing config can no longer replay that topic's retained
   history through the older shared `since=`. Existing topics keep catch-up.
   Stale `since=latest` comments corrected.
6. **Token masking** is now the unit-tested `NtfyConfig.maskSecret(key, value)`
   helper (synthetic fixture only — no real credential was used anywhere), used
   by the debug export.

## Second review pass (A/B, same vc77, unpublished — re-verified 2026-11-28)

A. **WS redirects refused**: the shared subscription client now sets
   `followRedirects(false)` + `followSslRedirects(false)` — a 3xx on the handshake
   is a hard failure, never followed (no token/subscription move to an origin the
   private-only gate never approved; no fallback). Test: local raw-socket fixture
   answers the upgrade with 302 → `onFailure(response.code=302)`, redirect target
   never contacted, plus direct config assertions.

B. **Persisted initial cursor per fresh topic**: the `open` frame now seeds each
   genuinely-new server+topic identity's cursor (setIfAbsent — never overwritten
   forward by later opens, no seen-ids invented). A topic stays history-guarded
   (frames older than its initial cursor dropped) until its FIRST accepted
   message, and that guard survives reconnects and process restarts. This closes
   the hole where a fresh topic with zero delivered messages, disconnected, then
   received its first message while offline only to have it dropped by since=now
   on reconnect. Device QA also caught and fixed a wiring bug the store-level
   tests could not see: the just-seeded topic must be guarded for the CURRENT
   connection too (retained frames follow the open frame immediately).

## Quiet-while-watching (vc101 / 0.5.52-watch-quiet)

Turn cards for the session **on screen** post SILENTLY while the app is in the
foreground — same card, same notification id, same Reply action, no sound, no
vibration, no badge. Everything else (other sessions, backgrounded app, frames
without a session click) alerts exactly as before. Purely app-side: **no
gateway, turnwatch or ntfy-server change.**

Mechanism (`model/WatchedChat.kt` + `ntfy/NtfyNotifications.kt`):

* `WatchedChat` — process-wide holder of the on-screen chat's LONG session id
  and the app-foreground flag. Written ONLY from the code that owns those
  values: `AppViewModel.openChat` / `closeChat` / `deleteSession` and the
  ProcessLifecycleOwner observer. Never from Compose composition effects (the
  ordering trap that left the predecessor app's visible-session key permanently
  empty). `onChatClose` clears only a matching claim — a different chat's key
  is never wiped by another chat's close.
* `post()` reads the guard at post time: when the frame's parsed click link
  (`hermex://session/<id>`, vc78 policy) matches the watched id AND the app is
  foregrounded, the card goes to `CHANNEL_QUIET` (`ntfy_quiet`: IMPORTANCE_LOW,
  `setSound(null,null)`, no vibration, no badge) plus `setSilent(true)` on the
  builder.

**Silent, never skipped.** A skip would delete the card — and with it the
inline-reply affordance — at the exact moment visibility can change (glance
away, screen off a second later). The quiet card sits in the shade; a later
loud push for the same message id REPLACES it (same notification id), so
returning to a notification list that reflects reality.

Why not the server: turnwatch's presence suppression needs a writer for
`~/.hermes/presence.db` and a gateway verb; both are server-side changes this
lineage deliberately avoids (update-mess). The vc93/vc94 `session.presence`
heartbeat is REMOVED in vc101 — the verb was never registered on the gateway
(only `client.activity` exists), so every ping answered -32601 into a
runCatching. See `docs/PRESENCE_WATCHING_SYSTEM.md` § SUPERSEDED.

Behavior matrix (guard = watched id match AND app foreground):

| situation                                | card        |
|------------------------------------------|-------------|
| turn finished for the chat on screen     | SILENT      |
| turn finished for another session        | loud (normal)|
| app backgrounded / screen off            | loud (normal)|
| no chat open (roster/settings)           | loud (normal)|
| frame without a session click (cron etc.)| loud (normal)|

QA: compiled clean (0.5.52-watch-quiet); device verification pending — bench
first, then the user's phone.
