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
