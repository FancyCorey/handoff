---
version: 1
slug: "ev-handoff-app-feature-home-homescreen-kt-58d11d9a"
primary_target: "app/src/main/kotlin/dev/handoff/app/feature/home/HomeScreen.kt"
related_targets: ["app/src/main/kotlin/dev/handoff/app/feature/settings/SettingsScreen.kt"]
---

Scope: Android Home (and the screens it leads to: move progress, Audio rules, rule editor), Operate mode. Windows follows the same world later.

Audience and job: one person, several of their own devices, one pair of Bluetooth headphones; they pick up a device and want the sound there. Primary action: Move here. Secondary: see where the headphones are; set up audio rules (call ducking, volume cap, fades, device connect/disconnect actions).

Constraints: Material 3 components and navigation, 48 dp targets, light and dark, large fonts. The 0.7.0 decorative stage picture was rejected; usability beats novelty. Name "Handoff" kept; new logo.

Unresolved: final logo; which rule presets ship first.

## Direction contract

THESIS: The headphones are a key tag that always hangs on exactly one hook; Handoff refuses the category's generic device-card-with-status-chip and makes "where are they" readable at a glance as one tag on one hook.

OWN-WORLD: Entryway wall teal shell (#1E4A57) over a cool pale ground (#EEF2F3), white surfaces, key-tag yellow (#F2B134) for the headphones' tag only, red and green only for state, brass (#B08A3E) for hooks and rings. Tag labels and section labels in a condensed grotesk; everything else Roboto.

STORY: The visitor sees which device holds the headphones before reading a word, taps Move here, watches the tag move to their hook, and finds calls, volume and car behaviour under one Audio rules row.

FIRST VIEWPORT: Teal top bar with Handoff, this device's name and Settings. Headphones card: name, yellow tag naming the holder, battery, a three-hook rail with the tag on the holder's hook, Move here full width at the card's foot. Your devices list below, then one Audio rules row.

FORM: Key Hooks, position 5 of 7 on the grounded list; seed:3b41a95ce2895ae1. Signature move: the tag swings from one hook to the next during a move.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
