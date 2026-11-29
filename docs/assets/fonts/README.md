# Bundled font assets — vc82

16 new real font families are bundled in `app/src/main/res/font/` (plus the
pre-existing Nunito variable font). Fonts are applied through the central
Material typography **and** standalone `BasicTextField`s; code blocks stay on
the platform monospace by design. No runtime font fetching, no new network
permission.

## Families and provenance

Every family was verified from the TTF `name` table (not filenames) before
bundling; full metadata dump in
`~/HermesMobileClone/work/fonts-themes-vc82/FONT-METADATA.md`.

| Family (verified nameID 16/1) | Kind | Source (official upstream) | License file here |
|---|---|---|---|
| Inter (variable wght 100–900) | sans | google/fonts `ofl/inter` | google-inter-OFL.txt |
| Roboto (variable wght 100–900) | sans | google/fonts `ofl/roboto` (moved from apache/ — upstream relicensed to OFL) | google-roboto-OFL.txt |
| Open Sans (variable) | sans | google/fonts `ofl/opensans` | google-opensans-OFL.txt |
| Lato Regular/Bold | sans | google/fonts `ofl/lato` | google-lato-OFL.txt |
| Source Sans 3 (variable 200–900) | sans | google/fonts `ofl/sourcesans3` | google-sourcesans3-OFL.txt |
| Atkinson Hyperlegible Reg/Bold | sans | google/fonts `ofl/atkinsonhyperlegible` | google-atkinsonhyperlegible-OFL.txt |
| IBM Plex Sans (variable) | sans | google/fonts `ofl/ibmplexsans` | google-ibmplexsans-OFL.txt |
| Fira Sans Reg/Bold | sans | google/fonts `ofl/firasans` | google-firasans-OFL.txt |
| Quicksand (variable 300–700) | rounded | google/fonts `ofl/quicksand` | google-quicksand-OFL.txt |
| Varela Round | rounded | google/fonts `ofl/varelaround` | google-varelaround-OFL.txt |
| IBM Plex Serif Reg/Bold | serif | google/fonts `ofl/ibmplexserif` | google-ibmplexserif-OFL.txt |
| Source Serif 4 (variable) | serif | google/fonts `ofl/sourceserif4` | google-sourceserif4-OFL.txt |
| Lora (variable 400–700) | serif | google/fonts `ofl/lora` | google-lora-OFL.txt |
| IBM Plex Mono Reg/Bold | mono | google/fonts `ofl/ibmplexmono` | google-ibmplexmono-OFL.txt |
| Fira Code (variable 300–700) | mono | google/fonts `ofl/firacode` | google-firacode-OFL.txt |
| JetBrainsMono Nerd Font Reg/Bold 3.5.1 | mono | copied read-only from a local Arch/Omarchy system `/usr/share/fonts/TTF/` (Omarchy default; Arch `ttf-jetbrains-mono-nerd-basic` 3.5.1-2) | jetbrains-mono-OFL.txt (font), nerd-fonts-LICENSE.txt (Nerd Fonts patches, MIT) |

All Google Fonts families are SIL OFL 1.1. JetBrains Mono is OFL 1.1; the Nerd
Font patched build adds MIT-licensed glyph patches. OFL requires attribution
and preserving the license text; both are satisfied by this README plus the
license files above shipped in the repo.

## Variable-weight rule (do not regress)

Several variable fonts default to a non-400 `wght` (Source Sans 3 defaults to
200, Fira Code and Quicksand to 300 — same class as the old Nunito-200
regression). `ui/AppFonts.kt` therefore declares each weight with explicit
`FontVariation.Settings(FontVariation.weight(w))`; never add a variable font
without this.

## Built-in themes

`model/BuiltInThemes.kt` ships 10 curated read-only presets (7 dark, 3 light)
beside the pinned Official baseline. They reuse the existing role-override
palette machinery, are never serialized or decoded, and cannot be renamed or
deleted. Names reference well-known public palettes (Nord, Dracula, Gruvbox,
Catppuccin, Solarized); they are coherent approximations in this app's role
model, not claims of exact upstream theme parity.
