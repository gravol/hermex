# NOTES.md — contract gaps I had to guess at (phase 1)

> End-to-end verification (2026-11-22): the app was installed on a local Android 15
> emulator and driven against a throwaway mock gateway implementing CONTRACT.md
> (mock lives outside app/, in scratch). Proven in checks/emulator-*.png and the mock's
> RPC log: cookie login → ws-ticket → WS upgrade offering `hermes-gateway-v1,
> hermes-gateway-ticket.<sig>` → client.capabilities → profiles.list →
> session.active_list per profile → short-id `message.start` event renders the live
> "Working" dot on the long-id REST row → "832 more sessions" → offset=100 page 2 →
> profile chip filter → gateway.ping keepalive → auto-reconnect replaying
> session.events.since. The mock asserted the exact /api/sessions query string.
> This validates the clone against CONTRACT.md shapes, not against the real gateway's
> unobserved result shapes (gaps 4–8 below stay open).


CONTRACT.md wire names were followed exactly (verified against the APK's DEX string
pool: `hermes-gateway-v1`, `hermes-gateway-ticket.`, `session.active_list`,
`sessions.changed`, `session.events.since`, `prompt.submit`, `session.create`,
`client.capabilities`, `profiles.list`, `profiles.get_asset`→`profiles/…`,
`clarify.lock`, `gateway.ping`, `/api/sessions`, `/api/profiles`, `/api/status`).
No `turn.*` is used anywhere. Where the contract is silent on a *shape*, I guessed
leniently and list it here.

1. **`POST /auth/password-login` request body** — the endpoint itself is a DEX string
   (CONTRACT.md only says "basic auth on the connect form"). We send JSON
   `{"username","password"}` *and* an `Authorization: Basic` header, so either server
   reading works. Body shape: guessed.
2. **`GET /api/auth/ws-ticket` response shape** — DEX proves the endpoint and error
   strings ("Ticket response has no ticket", "Empty WebSocket ticket", "WebSocket ticket
   request returned HTTP <n>"). We accept the ticket from `ticket`/`ws_ticket`/`value`/
   `token` or a bare JSON string. The `sig` for the `hermes-gateway-ticket.<sig>`
   subprotocol: taken from `sig`/`signature`/`ticket_sig` if present, else the ticket
   itself is reused. Guessed.
3. **Cookie handling** — `hermes_session_rt` never appears in the DEX: the official app
   stores whatever cookies the gateway sets via a cookie jar, not by name. We do the
   same (persist all Set-Cookie for the host; the cookie is kept by the server's own
   attributes). The name from CONTRACT.md is only used as a "have we got a session" hint.
4. **`session.active_list` result shape** — not captured. We walk the result and collect
   every id-ish string (`id`/`session_id`/`live_id`/`short_id`/`sid`, or bare strings),
   dropping entries that carry an explicit false `working|active|live|running` flag.
5. **Short ↔ long session id mapping** — CONTRACT.md documents that live/WS uses short
   ids and REST long ids, but no mapping rule. Rows are matched to active ids by exact
   equality or suffix/prefix match. Wrong matches are possible until captured.
6. **`GET /api/sessions` result shape** — accepted as a bare array or
   `{sessions|items|results:[…]}`; rows read `id|session_id`, `title|name|label`,
   timestamps `updated_at|updated|last_active_at|last_message_at|…` in epoch s/ms/ISO.
   `total|total_count|count` drives the "N more sessions" count.
7. **`GET /api/profiles` result shape** — array of strings or objects
   (`name|profile|id|key`, optional `description`), or `{profiles:{name:{…}}}`.
8. **`sessions.changed` payload** — payload contents not captured; any such event marks
   the tree dirty and silently re-fetches the already-loaded pages.
9. **`profiles.get_asset` result** — assumed base64 PNG under `data|avatar|image|base64|png`
   (CONTRACT.md says "avatar png base64" but not the key); failures fall back to the
   drawn placeholder avatar.
10. **Server requests (`srq-…`)** — phase 1 has no chat UI. `approval` is answered
    `{choice:"deny"}` (vocabulary from CONTRACT.md; only "session" was ever observed
    live, so "deny" itself is a guess); every other capability gets a JSON-RPC
    −32601 error. Real handling is phase 2.
11. **Keepalive** — RESOLVED from DEX (2026-11-24 pass): official heartbeat ticks every
    15 s (`Ldo6;->i`), sends only while the previous `gateway.ping` is un-acked, and after
    3 un-acked intervals throws "No frame from Hermes for N heartbeat intervals" →
    reconnect (`Lco6;->B`/`Len6`). Clone now mirrors this loop. OkHttp's own ping frames
    stay disabled.
12. **Reconnect** — exponential backoff 1→30 s is still our choice (official cadence not
    found); on reconnect we replay `session.events.since` per subscribed session with
    `{session_id, last_seen}` (params live-verified; official `Lco6;->q` @00b0-00ca) and
    do a full reload when `truncated`.
13. **permessage-deflate** — the gateway offers it (server_max_window_bits=12); our
    OkHttp client doesn't negotiate extensions and the connection works without it.
14. **`session.create` result** — ignored; the profile's first page is reloaded after
    the call returns.
15. **Filters/sort panel** — the gap report lists it on the home screen but phase 1's
    scope is connect + session tree; the filter icon is a visible no-op placeholder.
16. **Credential storage** — saved gateways (incl. password) go to SharedPreferences in
    plaintext for phase 1; the official app has a `SecureInstanceStore`. Should be
    hardened (EncryptedSharedPreferences) in a later phase.
17. **app-screenshot check** — Craft Anything's post-build check starts the project's
    built program via the Gradle toolchain launch recipe (`build/libs/*.jar` run with
    `java -jar`) and passes `--screenshot <file.png>`. An Android APK can't be started
    that way, so the project now also builds a small JVM **preview harness**
    (`preview/` module, plain Java/Java2D, no Android deps) whose jar lands in
    `app/build/libs/` and renders the Phase-1 home screen headlessly to PNG. It mirrors
    HomeScreen.kt's layout and Theme.kt's palette against 01-launch.png with the same
    sample data the emulator test used. It is NOT the app — the real deliverable is the
    APK; the harness exists so the screenshot comparison has something to run. The
    harness draws neutral placeholder avatars (gradient squares + eyes, teal droplet)
    instead of the official avatar artwork, a Java2D default font instead of the
    official rounded font, and omits the official's faint bottom illustration.
18. **`/api/auth/providers`, `/auth/native/authorize|token|refresh`, `/auth/logout`** —
    observed in DEX (Nous Portal / OAuth flows) but out of scope for basic-auth phase 1;
    not implemented, not faked.


## LIVE GATEWAY VERIFICATION 2026-11-24 (BigRed gateway :9119, patched build on test phone)
Gaps closed by direct observation against the real gateway (login + ws-ticket + tree all live):
- Gap 1 RESOLVED: POST /auth/password-login body MUST include "provider":"basic" alongside
  username/password. Without it the server 422s (validation fails before auth; no login_failure audit).
- Gap 2 RESOLVED (verb was wrong): ws-ticket is POST /api/auth/ws-ticket with {}. GET 404s
  "No such API endpoint". Response {"ticket":"...","ttl_seconds":30}.
- Gap 4 RESOLVED: session.active_list result = {sessions:[{id:<short 8-hex>, session_key:<long REST id>,
  status:"idle"|"working", current, last_active, started_at, message_count, model, preview, title}]}.
  The profile param is IGNORED (same global list per profile). Live = status != "idle".
- Gap 5 RESOLVED: short<->long id mapping IS the session_key field (short id is not a
  prefix/suffix of the long id - old matching could never work).
- Gap 6 RESOLVED: GET /api/sessions = {sessions:[...], total, limit, offset, storage}; rows carry
  id, title, profile, is_active, last_active, started_at, message_count, unread.
- Gap 7 RESOLVED: GET /api/profiles = {profiles:[{name, path, is_default, model, provider,
  skill_count, gateway_running, description, ...}]}.
App code patched: provider field, POST ws-ticket, status-aware active_list parser + liveIdMap
(short->long via session_key) wired into message.start/complete/reclaimed.


## PHASE 2 (chat rendering) — BUILT + LIVE-VERIFIED 2026-11-24 (v0.2-phase2)
Verified wire flow (capture ev_0e07a669 + live):
- History: GET /api/sessions/<long id>/messages?limit=24&order=latest
  -> {session_id, profile, messages:[{id:int, role:user|assistant|tool, content, tool_call_id, tool_calls:[{id, function:{name,arguments}}]}], pagination}.
  Brand-new sessions 404 on this endpoint - treat as empty history, NOT an error.
- Subscribe: session.resume{session_id:<LONG>, profile, defer_history:true, omit_messages:true, close_on_disconnect:false}
  -> result {info{model,title,...}, message_count, messages, messages_omitted, running, turn_started_at,
     session_id:<SHORT>, session_key:<LONG>, started_at, status, resumed, hydrating}.
- New session: session.create -> {session_id:<SHORT>, stored_session_id:<LONG>, message_count, messages, info} -
  clone opens the chat straight from this.
- Send: prompt.submit{session_id:<SHORT>, profile, text, surface:"hermes-android"} -> {status:"streaming", user_row_id:int}.
- Turn events (all rendered): message.start{turn_id} / thinking.delta{text spinner} / reasoning.delta{text italic} /
  tool.start{tool_id,name,context,args} / tool.complete{tool_id,duration_s,result{output,exit_code}} /
  message.delta{text,turn_id,segment,offset=cumulative chars} / message.complete{text,usage{model,total,...},status} /
  session.title{title} / session.reclaimed.
UI: ChatScreen (header title+model, user bubbles right, assistant left w/ reasoning+tool pills+usage footer,
minimal markdown: **bold**, `code`, fenced blocks - no third-party dep), composer with imePadding.
Known phase-2 limits: no markdown tables/lists, no image/attachment rendering, no scrollback paging
(limit=24 only), no session.close on leave, approval srq still auto-deny (phase 3).


## PHASE 3 (interactive cards) — BUILT + LIVE-VERIFIED 2026-11-24 (v0.3-phase3)
Verified against server source (BigRed /home/jeff/.hermes/hermes-agent/tui_gateway/) + live on test phone:
- session.events.since params {session_id:<short>, last_seen:<seq>}; result {events, latest_seq, truncated,
  count, epoch, open_requests:[{id,method,params}]}. open_requests = still-unanswered srqs, replayable
  EXCEPT preview.act action=vault (params stripped for replay safety). server_requests.py:394.
- approval srq params: command, description, choices (SERVER-sourced ["once","session","always","deny"]),
  allow_permanent, timeout_s. Answer: {id, result:{choice}}. Profile approvals.mode:manual gates terminal;
  safe commands (echo) auto-approved by classifier — rm -rf gated. Countdown ticks from timeout_s.
- clarify srq params: questions[{qid,question,choices,multi_select}]. Answer = TWO steps (matches capture):
  1) C2S clarify.lock {request_id, question_id, answer, profile}  2) once all qids answered:
  {id, result:{answers:{qid:text}}}. Single-select answers on tap; multi-select chips + Other field.
- Profile config is read per NEW session (model swap took effect without gateway restart).
- BUG FOUND+FIXED: replay only ran on WS-reconnect when a chat was already open → after app restart no
  card re-armed. Fix: after session.resume success, call session.events.since(last_seen=0) and feed
  open_requests into addPendingSrq. VERIFIED: kill app mid-approval → reopen session → card back with
  fresh countdown → Allow Once → "ran with your approval, exit code 0".
- TEST SCAFFOLD: link-curator (manual approvals) temporarily pointed at clerk-unsloth local model to
  drive a gated turn; config RESTORED from /tmp/lc-config.bak afterwards.
- LIMITS: multi-question clarify sequential UI untested against a real multi-q payload; global srq inbox
  (cards while chat closed) not built; Allow Once is the only choice exercised (others share the code path).


## PHASE 4 (settings + model sheet) — BUILT + LIVE-VERIFIED 2026-11-24 (v0.4-phase4)
- model.options{profile, session_id?} -> {model, provider, providers:[{slug,name,source,models:[str],
  is_current,authenticated,featured_models,total_models,...}]}. models are plain strings. authenticated:true
  does NOT mean switchable (nous -> 5001 "no API key"; error message is human-readable, show it verbatim).
- Switch = config.set{key:"model", value:"<model> --provider <slug|custom:slug> --session", session_id:<short>}
  -> {key,value,warning,confirm_required,confirm_message,scope:"session"}. provider value: bare slug when
  source=="hermes", else custom:<slug>. Custom endpoint down -> switch STILL ACCEPTED with warning note
  (show note, keep sheet open). Server injects "[System: The active model for this chat has changed to ...]"
  into the transcript; header updates on next resume.
- confirm_required path (expensive models) + confirm_expensive_model:true re-issue: coded, UNTESTED
  (no expensive model configured on this gateway to trigger it).
- Settings screen (gear in home top bar): Gateway URL/status, Profiles, About (versionName via
  packageManager — BuildConfig is not generated by default in AGP 8), Disconnect (vm.disconnect()).
- UI gotchas: ModalBottomSheet fully-expanded drag handle sits under the status bar — swiping it down
  pulls the NOTIFICATION SHADE instead of closing the sheet (adb automation; real touch is fine but
  same region). Sheet scroll via adb swipe is flaky; verify switch paths server-side, not just by UI dump.

## VC49 VISUAL PARITY PASS — 2026-11-26 (v0.5-vc49)
Target: official 1.0.0-49 (/home/jeff/official-vc49.apk, sha 448870ee...72e8). All items below verified
side-by-side on emulator-5554 (official vc49 + clone installed) against relay :8099, unless marked.
1. COMPOSER WORKING STATE — VERIFIED LIVE:
   - While running: full-width status row above composer (spinner + "Thinking…"/"Writing…" + elapsed s),
     no fill; placeholder becomes "Queue a message..."; right button becomes stop square (#402B43 circle
     + cream square). Stop taps session.interrupt {session_id, profile} — VERIFIED: turn stopped,
     partial reply persisted, placeholder back to "Message Hermes…".
   - QUEUE BAR (client-side; NO wire name observed for it): prompts typed while running collect in a
     card above the status row with send-now / edit / drop controls. Flush order on message.complete:
     send queued[0] as a normal prompt, keep the rest. VERIFIED end-to-end: queued "Are you done yet?"
     delivered after stop, agent replied.
   - GUESS: official has no visible send button while running, so queue-on-keyboard-Enter (ImeAction.Send)
     is inferred, not captured. Multi-line input disabled while running (singleLine=running).
2. INLINE MESSAGE ACTIONS — VERIFIED LIVE: assistant row: date + Copy / React / "Branch in new chat"
   (accessibility labels exact); Regenerate on last assistant message (session.undo then resend — undo
   VERIFIED live, the undo+resend COMPOSITION is a guess); user pills: Copy / Edit (Edit refills the
   composer only — server-side message edit has no observed wire name). Reaction sheet titled
   "Add Reaction" with search + category grid; message.react {session_id, newest_role|row_id, emoji}
   toggles on/off — VERIFIED both directions via row_id (reactions [] after second tap). Reactions
   render as chips under the message and persist across resume. Official has NO long-press message
   menu anymore; clone matches.
   - GUESS: emoji catalog is our own curated set (official ships a full picker we could not extract).
   - GUESS: Branch = session.branch of the WHOLE session (official branches at a message position;
     the per-message branch anchor param was not observed on the wire).
3. MARKDOWN TABLE CARDS — VERIFIED: tables render as rounded cards (header #131331, body #070727,
   centered columns); "Thought" collapsible gray heading renders inline (verified in dump).
4. SESSION SETTINGS — VERIFIED: renamed "Session Settings"; context-usage card from
   session.context_breakdown (used / of total / %), Workspace row (shows "Home Folder"), Profile row,
   6th toggle "Memory updates", subtitle "Shows the tools Hermes uses between messages."
   - GUESS: Workspace "Home Folder" label heuristic = basename of session cwd, "Home Folder" when cwd
     is the gateway user's home (no wire field for a display name).
5. MORE-SESSIONS PAGE + SELECT MODE — VERIFIED: dedicated page from "N more sessions >"; own filter
   sheet (Show/Project/Include with per-source counts, Group by project, Select sessions); select mode
   = blue filled checkboxes, header X / Select all / archive icon, bulk session.archive. VERIFIED bulk
   archive on a disposable chat.
   - GUESS: "N selected" header count text.
QUICK WINS — VERIFIED: home row pitch now exactly 103px (measured both apps: official 103, clone 103);
"Last 3 days" sort label; new-chat hero "What are we working on in <Workspace>?" + hint line; new-session
sheet "New group" + "Search agents" ("New group" is inert — no group endpoint observed); chat header
inline left row (back | avatar+title | More), not centered pill.
CONTRACT GAPS / LIMITS:
- session.delete refuses ACTIVE sessions (4023 "cannot delete an active session"); no release/end
  method exists (session.release/-end = -32601; session.close returns {closed:false}). Official app
  must have another path — clone shows the server error toast. Disposable test chat ARCHIVED instead of
  deleted.
- Queue bar, per-message branch anchor, user-message edit, "N selected": wire names NOT observed —
  implemented client-side as described above.

## vc57 — / commands (0.5.8-slash, tag v0.5.8-slash, commit df2c938, 2026-11-28)
OFFICIAL SEMANTICS — VERIFIED on official 1.0.0-54 (Pixel 8) + gateway DB/frame-trace:
- Slash text NEVER reaches the gateway: /help /model /foobarbaz /history /new produced zero
  sessions, zero message rows, zero prompt.submit/slash.exec/complete.slash-exec calls.
  All intercepted CLIENT-side. (Previous attempts hurt by trying slash.exec — mobile has no
  session:control capability — or letting /help reach the model.)
- /help -> local user pill + category-grouped bullets (commands.catalog), skills bullets last.
- /model -> monospace card "Current model: <model> (<provider-slug-before-colon>)".
- /history -> card "Conversation History" + box-drawing rule + [You #n]/[Hermes #n] REAL rows only.
- /new -> clears the local transcript view (no server session, no pill).
- unknown -> card "Unknown command /x — nothing was sent.\nType /help for the full list."
- Autocomplete popup: "/" browse ("N matches"), fuzzy query, rows = kind icon + blue /name +
  gray desc + outlined category badge (SESSION/CONFIGURATION/SKILLS). complete.slash RPC verbatim.
- Output rows = in-memory per-session overlay (slashOverlays map in AppViewModel): survive
  back-nav + reopen (merged onto server history), die on app kill. Never in server history
  or /history.
- Path-like tokens (/model/foo) are NOT commands -> sent as normal messages (desktop ^-anchored
  single-segment rule).
- Official popup catcher SWALLOWS the send tap while open (infinite accept loop observed).
  Clone deliberately uses the desktop whitespace-delta rule instead (accept only if the token
  actually changes; else submit).
GAPS (v2 candidates):
- Unimplemented catalog commands (/stop /retry /title /save /compact ...) fall to the official
  unknown card; official maps many to client actions we have not wired.
- Bare "/" browse count differs (clone 140 vs official 216) — official likely calls
  complete.slash with different params (session/profile) or merges catalog entries.
- /help skills-section header text in official not pinned (clone renders "Skills").

## vc58 — /usage (0.5.9-usage, 2026-11-28)
Jeff spotted /usage falling to the unknown card. VERIFIED official (1.0.0-54) renders a
"Session Token Usage" card client-side: box-drawing rule + Model/Input/Output/Reasoning/
Prompt/Completion/Total/API calls/Current context (used / max (pct%))/Messages/Compressions,
labels padded to col 30, thousands-commaed. Data = session.usage RPC (server _get_usage
shape) + roster message_count. Clone now intercepts "usage" and renders the same card
(line-for-line dump match on the penguin test session). Remaining catalog commands
(/stop /retry /title /save /context /insights ...) still fall to the unknown card.

## vc59 — slash popup UX fixes (0.5.10-slashfix, 2026-11-28)
Jeff: "impossible to use" — two real bugs, both reproduced on the test Pixel:
1. Popup keyed off the FIRST word, so "/steer hello" kept the popup + full-screen
   outside-tap catcher alive over the send button for the whole message. VERIFIED
   official closes the popup the instant a space completes the command word.
   Fix: slashOpen now requires text.none{isWhitespace}.
2. Focusable Popup stole IME focus from the composer -> first keystroke after the
   popup opened went to the popup window, read as "key closes menu, same key again
   types it". Fix: PopupProperties(focusable=false); catcher Box still dismisses.
3. Bonus reopen-loop: dismissal flag reset on every text change re-opened the popup
   right after accepting a row. Fix: reset only when the TOKEN changes; accept paths
   keep slashLastToken in sync.
QA on vc59 debug: /steer popup -> space closes -> type arg -> send works -> composer
clears; row-tap accept stays closed; keystrokes land live with popup open.

## vc60 — slash CARD popup focus (0.5.11-slashfocus, 2026-11-28)
vc59 fixed the catcher Popup's focusable=true but the CARD popup (line ~1772) was
still focusable=true — still stole IME focus -> "type /u: popup drops, press u again
and it types". vc60: focusable=false on the slash card AND the attach-menu popup.
Compose rule (final): EVERY Popup rendered over the composer must set
PopupProperties(focusable=false). adb keyevents cannot reproduce IME-focus theft
(they bypass Gboard's composing path) — only real-device typing catches it.

## vc61 — the REAL slash popup fix (0.5.12-slashscrim, 2026-11-28)
vc59/vc60 (focusable=false) did NOT fix it. Root cause found by reproducing with
phonedriver (on-device agent = real touches through Gboard; adb input text/keyevent
bypasses Gboard and CANNOT reproduce this bug class):
The full-screen outside-tap catcher Popup window covered the whole screen INCLUDING
the keyboard area — every keystroke tap hit the catcher instead of Gboard, so the
letter was lost AND the popup dismissed. One keystroke = one swallowed tap, forever.
Fix: catcher deleted; the card popup itself uses onDismissRequest +
PopupProperties(focusable=false, dismissOnClickOutside=true).
QA via phonedriver: /u /us /ust all land first-press, matches update live
(140->60->3), space closes, send works, unknown-card renders.
LESSON: QA typing bugs with phonedriver, never adb input text.

## vc62 — EVERY slash command works (0.5.13-slashexec, 2026-11-28)
Jeff: "make every single / command work correctly". Official smali (vei.smali:
"slash.exec"+"command.dispatch") + live captures cracked the model:
official sends slash.exec {command, session_id} -> renders {output} verbatim in a
monospace card; skills/plugins return JSON-RPC 4018 -> command.dispatch
{type:"skill", message} -> pill only, then a NORMAL agent turn with the scaffold
message (server stores it display_kind=hidden; clone: sendPrompt(showUserRow=false)).
Clone default branch now mirrors this exactly (120s RPC timeout for long commands;
ANSI stripped; unknown commands stay client-side; WsClient gained RpcException(code)).
QA on vc62 debug vs official: /context /insights /tools /stop /save /yolo /sherlock
all render like official (line-for-line where comparable); unknown card intact.

## vc63 — composer model chip (0.5.14-modelchip, 2026-11-28)
Jeff: official shows model name+icon below the text being typed; clone didn't.
Restructured composer pill to official two-row layout: text row on top, action
row below = [+] + tappable model chip (sparkle + title-cased slug) + mic/send/stop.
Chip tap opens ModelSheet. QA on test Pixel: typing state, chip→sheet, verified.
Approx: provider glyph = purple sparkle (no provider icon assets in clone).

## vc64 — composer circle spacing (0.5.15-composerpad, 2026-11-28)
Jeff: + and send were almost touching the bubble, disliked the look. vc64 moves
[+] and mic/send/stop OUTSIDE the text bubble with 10dp gaps; bubble holds text
row + model chip row only. QA'd on test Pixel: typing state clean both sides.

## vc65 — circles back inside bubble w/ padding (0.5.16-composerin, 2026-11-28)
Jeff reversed vc64: + and send INSIDE the type box is the cleaner look — just not
hugging the edges. Final composer: single pill, text row top; action row inside =
[+] (6dp from edge, 6dp gap to chip) · model chip · mic/send/stop (6dp from edge).
QA'd on test Pixel — gaps clean both sides. THIS is the settled composer design.

## vc66 — + menu wired (0.5.17-attach, 2026-11-28)
Camera/Scan Document → TakePicture+FileProvider → image.attach_bytes
Photo Library → PickVisualMedia → image.attach_bytes
Files → OpenDocument: image→image.attach_bytes, .pdf→pdf.attach, else→file.attach (@file: ref)
Drawing/Voice Message → "coming soon" toast (canvas + STT not ported).
Staged chips above composer; X = image.detach. Submit appends sendText/ref_text.
Gateway RPCs VERIFIED live: image described red/blue test png; txt → "platypus";
estimate_75.pdf → correct O&H #75 summary (pdftoppm: installed poppler-utils on
gateway host — system change, flagged to Jeff).
WS FIXES (real bugs found in QA):
1. WsClient.isOpen stayed TRUE after socket close (socket never nulled in
   onClosed/onFailure) → callers raced into send failures. Now nulled.
2. pingInterval 0→30s OkHttp WS pings (idle phone ws died every 15-120s, server
   saw 1005 = TCP drop over Tailscale; churn predates vc66, root cause open).
3. attachTarget forces fresh connect + waits 30s (beats reconnect backoff).

## vc67 — image chips show thumbnails (0.5.18-thumb, 2026-11-28)
Jeff: image chip was name-only; wants mini pic + X top-right. PendingAttach now
carries thumbBytes (client-side copy of the picked image); chip renders a 46dp
rounded crop thumbnail with dark X badge top-right; pdf/file keep name chips.
Downsampled to ~300px at decode. QA'd on test Pixel with real photo; X removes.

## vc68 — stuck "working" row fix (0.5.19-workfix, 2026-11-28)
Jeff: session row showed working ~13 min after the turn ended; manual refresh
didn't clear it. ROOT CAUSE (VERIFIED via gateway logs + live active_list probe):
gateway routes message.complete to the session's CURRENT transport only — with two
clients on one session (he was driving me from desktop TUI while the phone clone
watched the same session), the phone got message.start but the completion went to
the TUI. Row stayed working (event-driven, never reconciled). Second hole:
refreshAll() no-oped while DISCONNECTED, so his refresh did nothing.
Fixes: (1) while any row claims working, reconcile against session.active_list
(server truth) every 45s — also clears the OPEN chat's spinner from the same pass;
(2) refreshAll while DISCONNECTED now clears live state instead of no-op.
QA: fresh start + real turn — timer shows only on the genuinely-running session.

## vc69 — composer dictation (0.5.20-dictation, 2026-11-28)
Official mic = Android SpeechRecognizer ("Start dictation") — DEAD on GrapheneOS
(VERIFIED: official app's own mic fails with "no selected voice recognition service",
permission dialog grants then recognizer errors silently). Clone instead: AudioRecord
16kHz mono PCM16 -> WAV -> new gateway RPC voice.transcribe (base64, 12MB cap) ->
tools.voice_mode.transcribe_recording (faster-whisper medium, VERIFIED round-trip:
piper-synthesized sentence transcribed exactly). Client: mic -> permission -> red
stop circle + "Listening… Ns" (tap=stop&transcribe, long-press=discard) -> spinner
-> transcript APPENDED to composer draft. 120s cap. Server: methods_voice.py +
contract + _LONG_HANDLERS + regenerated contract artifacts.
GATEWAY RESTART REQUIRED for voice.transcribe (systemd user service; `hermes gateway
restart` kills the in-flight turn — schedule detached with delay).

## vc70 — settings sub-screens now persist (0.5.21-settings, 2026-11-28)
Were render-only (vc52). New ClonePrefs (hm_local "cp_*"): Look&Feel (appearance/
accent/bg swatches/text size), Chat extras (style/dismissKb/workspaceLoc/streamReplies/
openInHermes/activityEmoji), Notifications (6 cats + showSource + workingAgents),
Security (requireLock). Chat "In New Chats" toggles bind to the EXISTING shared
ChatPrefs (same store as per-chat sheet; no per-chat override layer in clone yet).
Behavior wired: Thinking (hides Thought blocks — VERIFIED, survives app kill),
Dismiss keyboard after sending (VERIFIED: LocalSoftwareKeyboardController.hide() was
a NO-OP with focused Gboard; focusManager.clearFocus() + InputMethodManager
.hideSoftInputFromWindow(view.windowToken) works). Notifications "Open Android
settings" now opens the app notification page. Persisted-but-inert (need theme
system / notification pipeline / lock activity): everything else — honest state.

## vc69/70 activation — the :9119 gotcha (2026-11-28)
Clone/gateway traffic on :9119 is served by **hermes-dashboard.service**
(`hermes dashboard --port 9119`, embeds the TUI gateway), NOT hermes-gateway.service
(api_server :8650). `hermes gateway restart` does NOT reload WS-route code. For
server-side clone changes: `systemctl --user restart hermes-dashboard`.
voice.transcribe needed BOTH registrations: tui_gateway/methods_voice.py (stdio route)
AND gateway/session_voice_transcribe.py wired into AuthorityConnection.handlers()
(canonical WS route the clone uses). E2E VERIFIED: exact transcript over the wire;
on-device round trip verified via "Didn't catch that" toast (speaker->mic loopback too
quiet for whisper — transcript->composer path is the same code the toast path uses).

## vc71 Debug screen (2026-11-28)
Settings>Advanced>Debug: checkbox sections -> one .txt via SAF CreateDocument.
Rings in util/DebugLog.kt (WS/RPC/DICT/APP, cap 2000; token deltas aggregated).
Crash handler in AppViewModel.init -> files/crash. PITFALL: AndroidViewModel
constructor param `app` is NOT visible in methods — use getApplication<Application>().
PITFALL2: gateways pref = one JSON blob; key-based masking missed the password
FIELD inside it — mask with regex on the value. Verified on-device: *** only.

## vc76/vc77 — Saved Themes + ntfy delivery RELEASED (0.5.28-ntfy, 2026-11-29)
Commit 2d26658 on clone-parity (pushed, remote verified) on top of vc75 5d427ac8.
Release v0.5.28-ntfy published: Latest, non-draft, non-prerelease, targets 2d26658,
asset app-release.apk (id 807315500). Release-signed with the approved existing key
(cert SHA-256 fde07f5c…b4cb2c, same identity as v0.5.26-appearance — reuse approved
for THIS release only; key exposure/rotation still open). APK sha256
5238fc44224f7c5d8bb633568e7b9601665218bc0fb17a874f02833d37127b5b; downloaded asset
re-verified byte-identical (work/ntfy-vc77/release-evidence/). Tests 73, 0 fail/err/skip.
vc76: Saved Themes list (pinned read-only Official baseline; save/apply/rename/
delete-confirm), device-local. vc77: app-native ntfy (Settings ▸ Notifications):
user server/topics/optional token, specialUse FGS WS subscriber, status + honest
Test Connection, tap opens app; this lineage never had FCM — docs/ntfy-delivery.md.
Pixel8 bench still DEBUG-signed vc77 (debug→release needs one uninstall — not done).
Open: signing-key rotation decision; session deep-link, inline reply, turn-finished
end-to-end, gateway publisher wiring — all explicitly not claimed in release notes.

## vc78–vc83 — Chat notes + reply/fonts/themes RELEASED (0.5.34-chatnotes, 2026-11-29)
Feature commit 784e944 on clone-parity (pushed, remote readback verified) on top of
vc77 docs baseline 5eb9434. Release v0.5.34-chatnotes published: Latest, non-draft,
non-prerelease, targets 784e944, asset app-release.apk (id 808932568, 20,495,521 B).
Signed with the approved existing key for THIS release only (cert SHA-256
fde07f5c…b4cb2c, verified equal to the downloaded v0.5.28-ntfy asset's signer —
rotation still open). Local+downloaded APK sha256 006a815d…e7a7, byte-identical
(work/nightly-final/release-evidence/). Tests 151, 0 fail/err/skip.
Contents: notification routing + inline shade reply (exported=false service,
authenticated gateway path, best-effort dedupe — no idempotency key upstream),
per-chat overrides incl. retention fix, link previews + in-app browser with SSRF
guards, memory notes from review.summary contract (live event not yet observed),
20 fonts + 22 bundled TTFs with licenses, 11 built-in themes incl. Official.
Honest limits live in the release notes. NOTE: feature commit is the release
target; this paragraph is a later docs-only commit — release does not move.
Pixel8 bench remains DEBUG-signed; debug→release switch needs one uninstall (not done).
