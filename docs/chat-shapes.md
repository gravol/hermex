# Chat shapes & layout knobs (vc102, clean-by-default vc103)

The clean official (Nous) chat layout is now the **default**: assistant body in a subtle
card, no timestamps / header subtitle / thought row, single-row composer, capsule status
strip. The knobs below remain for later dialing; "March to Nous" only adds the mono
typeface. Surface: Settings ▸ Look & Feel ▸ **Shapes & layout**. See docs/chat-shapes.md
history for the vc102 knob mechanics.

## Defaults (vc103 = clean official layout)

| Knob | Default |
|---|---|
| `shape_bubble_radius` | 20 |
| `shape_spacing` | 16 (Compact) |
| `shape_composer_roomy` | false (single row) |
| `shape_composer_chip` | false |
| `shape_stamps` | false |
| `shape_header_sub` | false |
| `shape_strip_pill` | true |
| `shape_thought_row` | false |
| `shape_action_row` | true |
| `chat_style` | 1 (assistant card) |

## vc102 knob mechanics (unchanged)

## Knobs (pref key → effect)

| Key | Default | March-to-Nous | Wired at |
|---|---|---|---|
| `shape_bubble_radius` | 16 | 20 | assistant/user bubble clip (`ChatScreen.kt` MessageRow) |
| `shape_spacing` | 24 (Cozy) | 16 (Compact) | LazyColumn `spacedBy` |
| `shape_composer_roomy` | true | false | composer shell: stacked text+controls vs official single row |
| `shape_composer_chip` | true | false | model chip row inside composer |
| `shape_stamps` | true | false | per-message date lines (user + assistant) |
| `shape_header_sub` | true | false | workspace subtitle under chat title |
| `shape_strip_pill` | false | true | "Worked for…" fold row: capsule pill vs plain line + divider |
| `shape_thought_row` | true | false | reasoning disclosure row above replies |
| `shape_action_row` | true | true | Copy/React/Branch(/Regenerate) icon row |
| `typeface` (existing knob) | 0 Rounded | 3 Mono | official body text is monospace |

Stamps and action icons gate **independently** (a row renders if either is on).

## Presets

- **March to Nous** (`AppViewModel.marchToNous`) — writes all rows above; geometry measured
  from official-app screenshots of 2026-12-05.
- **Defaults** (`resetShapes`) — restores pre-knob geometry (knobs inert).

## Architecture

- Prefs: `ClonePrefs` fields + `cp_*` keys loaded/saved in `AppViewModel` (`setClonePref`).
- Distribution: `ChatShape` data class + `LocalChatShape` staticCompositionLocalOf in
  `Theme.kt`, provided alongside the palette/font locals; read via
  `LocalChatShape.current.<field>` at each wire point.
- Composer: field/attach/chip/right-circle are local @Composable functions inside the
  shell so the roomy (stacked) and compact (single-row) layouts share one implementation.

## Adding a new element knob

1. Field + `cp_` key + default in `ClonePrefs` / load / `setClonePref` branch.
2. Field in `ChatShape` (default = current hardcoded value).
3. Provide it from the theme wrapper; read at the wire point with an `if`.
4. Add a row in the Shapes & layout section + preset values in `marchToNous`/`resetShapes`.