# Interface design

The rules every Handoff screen follows, on Android and Windows. They came out of repeated wireframe and critique rounds; change them the same way (wireframe, critique, fix) before changing the apps.

## The idea: a list you can act on

Handoff answers one question: *where are my headphones, and can they come here?* People open it for a few seconds, tap one button and leave, so Home is a plain list: every pair of headphones with its status and one button, then every linked device. Nothing has to be decoded. (A version built around a picture of the devices, 0.7.0, was tried and dropped after usability rounds: it repeated the status, hid devices in a sideways row and buried the button.)

Each card's status, line and button come from one description built in `:core` (`dev.handoff.core.stage.StageBuilder`), so both apps always agree; the states below are its unit tests.

## Headphones card

Every pair gets the same card: headphones icon → name (up to two lines) and, below it, a **status pill** and the battery → a chevron to the details. Then **the move picture**: each device as a tile with its icon, and the headphones as a yellow badge on the device that has them. The tile holding them is filled. A dashed circle on this device's tile marks where they can come. Under the picture, at most one of these, in this order:

The picture never replaces the words or the button: the status pill and the full-width button stay, so 0.7.0's problems (status repeated, button buried) don't come back.

**The move, as motion** (`ui/StageView.kt`): while the old device is asked to let go, the badge bobs on it; once it lets go, the badge flies along a dotted arc to this device and hovers there while they connect; when they're connected it settles, the tile fills and a ring pulses once. The badge always animates from where it was to where it is, so a move away from this device is shown the same way. Motion follows the system animation setting.

1. **Moving:** a four-part step bar (asking, let go, connecting, checking), the current step in words, **Cancel** (outline) and **Details**. The move happens in the card: tapping **Move here** never changes screen.
2. **Just moved:** "✓ Moved here" for four seconds.
3. **Last move failed** (for five minutes): the error title in red, one short reason, and one filled button that fixes it ("Try again", "Link again", "Turn on Bluetooth"…).
4. Otherwise: one optional line, then the button, full width at the bottom of the card.

| State | Status pill | Line | Button |
|---|---|---|---|
| On another device | "On Studio PC" (teal) | "Studio PC lets go, then they connect here." (first 3 moves only) | **Move here** (filled) |
| Here | "Here" (green) | none | none |
| Here and on another device | "Here and on Tab" (amber) | "Sounds on Tab can interrupt your audio." (amber) | **Use only here** (tonal) |
| On two other devices, *Stay connected* off | "On Studio PC and Tab" | "Both let go, then they connect here." (first 3 moves only) | **Move here** |
| On two other devices, *Stay connected* on | "On Studio PC and Tab" | "The others stay connected too." | **Connect here too** |
| Not sure where they are | "Last seen on Studio PC" (grey) | "Handoff asks Studio PC first." | **Move here** |
| Holder offline | "Studio PC is offline" (amber) | "If they're still on Studio PC, open Handoff there first." | **Move here** |
| Not connected anywhere | "Not connected" (grey) | none | **Move here** |
| Not added on this device | "Not added on this phone" (amber) | none | **Add here** |
| Bluetooth off | no pill: "Last seen on Studio PC" / "Last seen here" as plain text, no battery | none | none (one banner at the top says it) |

Pill colours mean one thing each: teal = elsewhere and can come here, green = here, amber = needs attention, grey = unknown or idle. Identity labels ("This phone") are never pills.

## Layout

- **Home:** the gradient header (mark, "Handoff", this device's name, Settings; Refresh too on Windows) → notices (Bluetooth off, an old copy installed, update available) → **Your headphones** with **+ Add** on the right → one card per pair, the Quick Settings (Android) or tray (Windows) headphones first → **Your devices** with **+ Link a device** on the right → one list of every device: this one first with "This phone" in grey, then each linked device with a pill (Online green, Nearby green when reached over Bluetooth instead of Wi-Fi, Offline grey, Other Wi-Fi amber) → the hotspot tip when no linked device is online.
- **Audio hub** (Android, on Home below **Your devices**, so the person scrolls to it instead of opening a rules screen): what this phone does with its own sound. The rules stay on this phone and are never sent to peers.
  - When Handoff isn't kept running, an amber banner says the rules only work while Handoff is open, with **Turn on Stay reachable**.
  - **Sound:** a live media volume slider with a marker at the limit; **Volume limit** (switch, then a *Loudest* slider); **Smooth volume changes** (fades over about a second).
  - **During calls:** *Music while you're on a call* as three chips (Turn down / Pause / Leave it); with Turn down, *Music level on a call* as a share of what it was; **Limit call volume**.
  - **Each device:** paired Bluetooth audio devices (cars, headphones, speakers), four shown then "Show N more". A row expands to *When it connects* (set the volume, start playing), *While it's connected* (its own limit) and *When it disconnects* (Pause / Move these headphones here / Nothing). The lowest limit that applies wins, and nothing starts playing during a call.
  - Volumes show a percentage and "about −N dB". Android moves in its own steps, so the decibels are always "about". The logic lives in `dev.handoff.core.audio` and is tested there.
- **Quick controls** (Android, outside the app): what people change in a hurry, without opening Handoff. Every one changes the real thing at once; nothing asks "are you sure".
  - **Two Quick Settings tiles.** The headphones tile (status, and **Move here** on tap) and **Sound**, which shows the volume limit ("Limit 80%", "No limit", or "On a call") and is on while a limit is set. Tapping Sound opens the quick sound sheet over whatever is on screen.
  - **The quick sound sheet** (also from **Sound** on the Staying reachable notification): *Sound on this phone* with **All rules** (Home, scrolled to the audio hub), the media volume with its limit, **Volume limit** on or off, *Music on calls* as the same three chips, and, for each pair of headphones connected here, **Automatic | SBC** with one line of status. SBC switches at once when Android already allowed it for that pair; otherwise it opens their details, where Android asks once.
  - **On a call**, the sheet's first block becomes the call: the music's level as a slider (what it was is in the heading), **Pause music**, and **Back to N%** once Handoff changed something. The call volume isn't there: the volume keys already set it during a call.
  - **Notifications carry the teal and act from the shade.** Each kind is its own group, so Android never folds them under "Staying reachable" and hides their buttons.
    - *Staying reachable* (silent, always there while it is on): **Sound** and **Turn off**. While your headphones are on another device it says so, "Aurora Buds are on Studio PC · Move here to use them on this phone.", and **Move here** comes first; it then runs like the tile (Moving… with **Cancel**). The pair is the Quick Settings tile's, or with none chosen the only pair set up here; with several pairs and none chosen, or when it isn't clear where they are, there is no button: it never guesses (`dev.handoff.core.overview.QuickMove`).
    - *Music during a call* (silent but not minimized, so it sits under the call): "Music turned down for your call · 7%, was 33%" with **Quieter**, **Pause music** and **Back to 33%**; "Music muted…" once Quieter reaches silence (each Quieter halves the level, and mutes from 10% down); "Music paused…" with **Back to normal**; "Music is playing during your call" when Handoff changed nothing. It goes away when the call ends, and the music is put back then.
    - *Moves started from the tile or a notification*: "Moving Aurora Buds here" with a progress bar and **Cancel**; nothing once they moved (the tile says so); "Aurora Buds didn't move · Studio PC didn't answer" with **Try again**, which opens their details when tapped.
  - **Turned down never means silent by accident.** Android's lowest step is often 7%: a rule asking for less than that gets the lowest step, never zero. Limits still round down.
  - **Music and a video together isn't offered.** Since Android 12 the system itself fades out and mutes a music app when another app takes over the sound; no app can override that, so Handoff doesn't pretend to.
- **Play this phone's sound on** (Android Sound section, only with a linked PC): one card per linked PC with its status, and **Play there** (tonal) when it is online; nothing to press when it is offline. The first card explains once: "The phone goes quiet and its sound plays from Studio PC. Calls stay on the phone. Android will ask first." While one plays, only that card shows, with "● Playing there" in green, **Stop** (filled) and "Videos may be a moment behind. Some apps don't allow their sound to be played elsewhere." A failure says why on the card ("Studio PC needs Handoff 0.9.0 or later.", "Studio PC didn't answer.") and in a notification.
  - The quick sound sheet has the same as one row under its title: **Play on Studio PC · Play there**, or **Playing on Studio PC · Stop**.
  - The notification while it plays (silent): "Playing on Studio PC · This phone is quiet until you stop." with **Stop**.
  - Android asks for its whole-screen consent (never the single-app picker: there is nothing to show, only sound).
  - On Windows, a card at the top of Home: "Sound from My Phone · ● Playing here" with **Stop**; a Windows notification when it starts; **Stop sound from My Phone** first in the tray menu.
- **The phone as the hub** (0.10): your headphones stay on the device that makes your calls, and your other devices play *through* it instead of taking the headphones.
  - **Which device is the hub:** the one that can make phone calls over the mobile network (Android's own answer, not the screen size), announced to the other devices. *Settings → Your headphones live on*: **This phone** ("It makes your calls. Your other devices play through it.", the default on a phone) or **Whichever device used them last** (moving, as before). With no phone linked, the hub is whichever device holds the headphones.
  - **On the other devices:** the hub is one more card in *Play this tablet's sound on*, next to any PC: "My Phone · Has Aurora Buds" with **Play there**, explained once: "Aurora Buds stay on My Phone and play this tablet's sound too. This tablet goes quiet. Android will ask first." While it plays: "● Playing in Aurora Buds", **Stop** (filled), "Videos may be a moment behind. Change the balance on My Phone."
  - **When something starts playing** on a device whose headphones are on the hub: "Aurora Buds are on My Phone · Play this tablet through them, or move them here." with **Play through phone** first and **Move here**. *Move here* as the automatic rule asks the same instead of moving, because Android must ask before a device's sound can be sent. The headphones only move when the hub can't be reached, or when the person taps **Move here**. Nothing is offered while this device's sound is already playing elsewhere.
  - **On the hub,** the Sound section starts with *In Aurora Buds* (the name of what is connected) while another device plays through it: **This phone**, which is the media volume the volume keys also set, then one row per device ("Tab") with its level compared with this phone's (100% is as loud; Android can't make one device louder than the phone's own volume, and can't tell which app another device plays) and **Stop Tab's sound**. Help: "Each device can be as loud as this phone or quieter. The volume keys set them all." Its notification: "Tab is playing in Aurora Buds · Mixed with this phone's sound." (or "2 devices are playing…") with **Balance** (the quick sound sheet, which shows the same rows with **Stop**) and **Stop**.
  - **The hub only takes sound while headphones, earbuds, hearing aids or a car are connected to it,** and stops every device's sound the moment they disconnect: nothing ever plays from the phone's speaker by surprise. A device that tries without them hears "My Phone needs Handoff 0.10.0 or later, with its headphones connected."
  - **Phone calls** stay on the hub. The other devices' sound follows the same *Music on calls* choice as the phone's own music: turned down with it ("Turned down for the call"), held ("Paused for the call") or left alone, and back when the call ends.
  - **Calls in apps on another device** (WhatsApp and the like) can't go through the hub: Android doesn't let apps capture call audio, and the headphones' microphone is on the hub. With *Calls in apps on this tablet → Borrow the headphones* (the default; the choice is *Leave them on your phone*), the headphones move to the tablet for the call, the hub pauses its own music, and they move back when the call ends. Tablet: "Aurora Buds are here for your call · They go back to My Phone when it ends." with **Keep them here**. Hub: "Aurora Buds are on Tab for a call · This phone's music is paused. They come back when the call ends." with **Bring them back now**. *Leave them on My Phone* never moves them.
  - **The car** is the hub's to hold, like headphones: other devices play through the phone into the car, and the car's rules still apply.
- **The tray menu** (Windows): **Stop sound from {phone}** while one plays here, **Move {name} here** for every pair that can come here, the preferred pair first, then **Sound settings** (Windows' own Sound page), **Open Handoff** and **Quit**. Volume and the output device stay Windows' own: its volume flyout already does them, so Handoff doesn't copy it. A move's result comes back as a Windows notification.
- **First run:** an "Add your headphones" card with **Add headphones** (filled), and a "Link your PC or tablet" row at the end of the device list.
- **Headphones' details:** a header card (icon, name, status pill, battery, the same button as on Home), then options (Quick Settings tile, *Stay connected to other devices*, **Choose different headphones**), then **Remove from this phone** in red.
  - On Android, **Bluetooth audio** lives below the existing options for headphones mapped here. Automatic is the default. Show full-width radio rows and one playback status. Bring the inline access explanation and actions into view when the person chooses Prefer SBC. Offer the Android prompt after they explicitly continue. Keep Automatic selected until Android approves access to that pair.
  - While waiting to connect, playing, checking, or unable to apply the choice, show the next useful action or expectation in the same card. Show **SBC is in use** only after readback. Returning to Automatic lets Android choose on the next connection.
- **Move details** (Android, from **Details** on a moving card or **What to do** on a failed one): the same move picture as the card, and every step listed in words. When the move ends, the result and its full explanation come first, the steps fold away under **Show the steps**, and **Help and diagnostics** sits under the fix button.
- **Tablets and landscape:** screen content is at most 720 dp wide, centred. The Home header's logo and actions, and every screen's top bar, sit in the same column, so their edges line up with the cards below. Only the header's gradient runs edge to edge.
- **Two columns from 840 dp:** Home splits into the headphones and devices (with any notices at the top) on the left and Sound on the right, each scrolling on its own, at most 1200 dp wide in all. The header widens to match. Below 840 dp it is the single 720 dp column.
- **One edge:** headings, section labels, notices, cards and the header's logo all start 16 dp in from the column edge.
- **Help and diagnostics** (from Settings, or under the fix button after a failed move): built by `dev.handoff.core.help.HelpBuilder` from data Handoff already has. Top to bottom:
  1. **What happened:** "Aurora Buds didn't move" and why in one sentence ("Galaxy S22 didn't answer, so they're probably still connected to it."), with the time. Nothing wrong: "✓ No problems found" and the last move.
  2. **What to do:** steps for this failure and the other device's platform (a phone: open Handoff, then the Stay reachable path; a PC: start Handoff, allow network access), numbered only when there are several, with a button on the steps this device can do itself (Turn on, Allow, Open) and **Try again** under them. Steps are actions; facts belong in the checks. A step only appears when the checks support it (the Wi-Fi step only after a different network was seen).
  3. **What Handoff checked:** problems first, each with its evidence ("Last answer: 2 hours ago, on a different Wi-Fi."); the passing checks fold into "4 other checks are fine" while there are problems.
  4. **Share a report**, saying what it includes, then **Technical details** folded away for developers.
  Show an Android codec snapshot by headset in Technical details, and refresh it when a report is shared. Keep playback and app actions by time in the Bluetooth log. Distinguish a current Android codec readback from the last codec broadcast.
  A tip unrelated to any failure (choose Stay reachable) appears only when nothing is wrong. Words are plain: "isn't answering" not "offline", "set up in Bluetooth" not "paired", "near the clock" not "tray".
- **Settings:** identity card at the top (tile, name, key), then grouped cards. **Appearance** comes first: three radio rows, *Same as this phone* (the default, with "Light now. Switches to dark when the phone does."), *Always light*, *Always dark*. It uses Android's per-app night mode, so the splash screen and system bars follow it and the screen redraws at once. **Colours** follows on Android 12 and later: *Match this phone* (the default, "Uses the colours from your wallpaper or theme") and *Handoff teal*. See "Colours" below. Choices with consequences are side-by-side options with one sentence: *When this phone is locked* (Only while open / Stay reachable) and *When something starts playing here* (Off / Ask me / Move here). **Help and diagnostics** lives in Settings.
- **Device label follows the platform:** "This phone", "This tablet", "This PC". Never "This device".

## Words

The full text of every message is in [COPY.md](COPY.md). It was agreed in wording rounds, the same way as the design; change it the same way.

- **One word per thing:** *headphones* (always "them"), *device*, *link*, *Move here*, *let go*. "Headset" only as a type label. The core verb is *move*, never *switch*.
- **No technical words outside Help and diagnostics:** no peer, key, profile, multipoint, service, address, A2DP.
- **Status: 2 to 4 words.** "On Studio PC", "Here and on Tab".
- **One line under the stage, at most about 12 words, and only when it adds something:** the first few moves, a warning, or a choice with consequences. Routine explanations disappear after three successful moves.
- **Errors:** a short title saying what happened, one short reason when it helps, and one button that fixes it. Anything longer goes behind **More**.
- **Settings:** one sentence per choice.
- **Buttons start with a verb and say what happens:** "Move here", "Use only here", "Choose different headphones". Confirmations name both choices ("Unlink" / "Keep"), never "OK".
- **Use the words people see elsewhere:** Android's permission is "Nearby devices", so Handoff says so.
- **Tone:** calm and plain. Errors say what to do next, never blame.
- **American English.**
- **Ready for translation:** sentences are never built from pieces; names are inserted with placeholders; short words leave room for languages that run about 30% longer.

## Buttons

- One filled button per card. Secondary actions are tonal (light teal fill) or outline.
- 48 dp tall, full width at the bottom of their card, pill-shaped. Text actions (**+ Add**, **Details**) still get a 48 dp touch area.
- The **Move here** icon is the logo's curved arrow, not a generic swap icon.
- "Add" is only for adding headphones to Handoff; joining headphones that stay connected elsewhere is **Connect here too**.

## Tokens

| Token | Light | Dark |
|---|---|---|
| Page background | `#EEF2F3` | `#0E1A1E` |
| Card / surface | `#FFFFFF` | `#16262B` |
| Device tile | `#E4ECEE`; filled with the accent when it holds the headphones | `#22363C` |
| Offline tile outline | `#8FA3A8` (dashed) | `#5E777E` |
| Headphones badge | `#F2B134` with `#3B2A00` icon, ringed in the card colour | same |
| Accent (teal) | `#1E4A57` on white | `#8CC6D4` on `#0B2830` |
| Accent soft (tonal) | `#D3E6EB` on `#12343E` text | `#1F3E47` on `#CFE7EE` text |
| Text / secondary | `#14262C` / `#4A5E64` | `#E3ECEE` / `#A6B8BD` |
| Warning text | `#8A5A00` | `#F2C46B` |
| Online | `#2F6B4D` | `#8FD3AE` |

Yellow means one thing: where the headphones are. Nothing else in the app uses it.

### Colours from the phone

On Android 12 and later Handoff takes the phone's own palette (its wallpaper colours, Samsung's Colour palette, or any theme that sets the system colours) unless the person chose *Handoff teal*. Older Android, the Windows app, the launcher icon and the logo stay teal. So does any device that doesn't really fill the palette: on Android 12 only the makers on Google's own list do (Android 13 requires it of every certified device), and a palette still at Android's stock values counts as unfilled. There the Colours choice isn't shown.

- What follows the phone: the page, cards, device tiles, the accent (filled buttons, outlines, the tile holding the headphones), the tonal accent, and the Home header's gradient (the accent's 600 tone into its 800 tone, white on top, the same depth as teal's).
- The layout stays Handoff's: cards one step lighter than the page (white in light mode), the accent as the outline colour.
- What keeps its meaning in every palette: the yellow headphones badge, Online green, the green *Here* pill and success ticks, and warnings (Android's *tertiary* is Handoff's warning colour, so it isn't taken from the phone).
- Screenshots and the debug stage gallery use teal, so they don't change with the machine that made them.

- Corner radius: 24 for cards, full pill for buttons, chips and segmented options, 20 for device tiles (64 dp).
- Outline buttons use the accent colour for their border (at least 3:1 against the card).
- Chip icons use the tile colour, so they stay visible in dark mode.

## Type

Headset name 17 sp bold; status 13 sp semibold; explanatory line and secondary text 12 sp; section labels 11 sp uppercase. All text scales with the system font size, and the stage reflows at 1.3×.

## Accessibility

- Status never relies on colour alone: every pill has words, and the step bar is announced as "Step 2 of 4" with the current step in words below it.
- The move picture is read as one sentence, e.g. "Aurora Buds. Moving here."; its motion stops when "Remove animations" is on.
- Touch targets are at least 48 dp; contrast follows the token table above (text at least 4.5:1, component edges at least 3:1).
