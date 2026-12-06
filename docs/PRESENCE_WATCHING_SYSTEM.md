# Presence ("don't ping the chat I'm looking at") — design + REVERSAL (2026-11-30)

## Why
Lease-based suppression guessed at "watching" via turn leases (acquired at turn
start, released BEFORE the final message row lands). Every window heuristic
eventually leaked (120s missed long turns; field-verified twice). Presence is a
direct signal: the app states what it is looking at.

## Design
- App (this repo): while a chat session is on screen, every ~15s send RPC
  `session.presence {session_id}` over the existing gateway WS; also send once
  immediately on becoming visible. (Absence = not watching; no close-frame
  needed thanks to TTL.)
- Gateway (hermes-agent, tui_gateway): handler upserts
  `session_presence(session_id PRIMARY KEY, expires_at REAL)` in state.db with
  expires_at = now+45s. Stale rows expire by themselves.
- hermes-ops turnwatch: before publishing a turn push, check
  `EXISTS(session_presence WHERE session_id=? AND expires_at>now)` → suppress.
  If the table does not exist → fall back to the old lease rules (safe deploy
  order: turnwatch first). Kill-switch: env TURNWATCH_USE_PRESENCE=0.

## Reversal (independent, any order)
1. turnwatch: `git revert <sha>` in ~/hermes-ops + `systemctl --user restart hermes-ops.service`
   (or just set TURNWATCH_USE_PRESENCE=0 without reverting).
2. gateway: `git revert <sha>` in ~/.hermes/hermes-agent + `hermes gateway restart`
   (app reconnects automatically). Harmless if left in place unused.
3. app: `git revert <sha>` on clone-parity + ship follow-up release via normal flow.

## ROOT CAUSE + LIVE PROOF (2026-12-01 23:30 MST)
Symptom: app pinged session.presence every 15s, gateway answered -32601 forever.
CAUSE: port 9119 (/api/ws — what the app and laptop connect to) is served by
`hermes-dashboard.service`, NOT `hermes-gateway.service`. All my "restarts" were
restarting the wrong unit; the dashboard had been up since Nov 28 (pre-presence code).
- `hermes-gateway.service` = messaging platforms + :8650 api_server.
- `hermes-dashboard.service` = the web UI + /api/ws on :9119 (tui_gateway server).
RULE: any tui_gateway RPC change (new/changed verb) needs
`systemctl --user restart hermes-dashboard.service` to reach the app.
Restarting the dashboard also drops the app/laptop websockets (auto-reconnect; app
needs foreground to resume the presence heartbeat).
PROOF: presence row for this chat advances every 15s (45s TTL); turnwatch
_presence_watching() -> True while watched, False otherwise. Lease heuristics now
pure fallback (presence.db exists => leases never consulted).

## SUPERSEDED (vc101 / 0.5.52-watch-quiet, 2026-12-06)

The design above was never fully landed and is replaced by a purely
client-side guard — no server changes at all:

* **App heartbeat REMOVED (vc101).** The vc93/vc94 code pinged `session.presence`
  every 15s. Verified against the current hermes-agent tree (2026-12-06): that
  verb is not registered anywhere — the only presence RPC is `client.activity`,
  and dispatch is a direct name lookup with no aliasing. Every ping answered
  -32601, swallowed by runCatching. (The PROOF section above describes a
  deployment state that no longer matches the source tree; treat it as history.)
* **Replaced by quiet-while-watching in the app:** `WatchedChat` + a silent
  notification channel in `NtfyNotifications.post()` — a turn card for the chat
  on screen posts SILENTLY (same id, Reply action kept) while the app is
  foregrounded. Design + behavior matrix: `docs/ntfy-delivery.md` §
  Quiet-while-watching.
* **Server side stays as-is:** no gateway verb added, no turnwatch change, no
  presence.db writer. The stale rows in `~/.hermes/presence.db` (last expiry
  2026-12-02) keep turnwatch in its "presence deployed and silent → push" mode,
  which is exactly what the app-side guard expects: pushes always arrive, the
  app decides loud vs silent at post time.
* **Reversal list above:** step 3 (app) executed as removal in vc101; steps 1–2
  are moot — nothing server-side was ever landed to revert.
