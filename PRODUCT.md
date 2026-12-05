# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

(A Windows desktop app, built with Compose Desktop, shares the same product and design rules. Android is the primary platform for design decisions.)

## Users

People with one pair of Bluetooth headphones and several devices of their own (an Android phone, an Android tablet, a Windows PC) who want the headphones on whichever device they pick up, without opening Bluetooth settings on two devices. They are everyday users, not audio enthusiasts. A common extra situation is the car: calls through the car's Bluetooth and music volume that should behave sensibly when a call starts or the car turns off.

## Product Purpose

Handoff moves Bluetooth headphones between a person's own devices with one tap: the device holding them lets go and the device in hand connects. Success means the move works the first time, the person always knows where their headphones are, and when something goes wrong Handoff says why and what to do in plain words.

Audio rules (in progress) extend this: call ducking, volume caps, gradual fades and per-device connect/disconnect actions (for example "when the car connects, set media to 60%"), kept in one place and secondary to moving headphones.

## Positioning

Coordinated hand-over between devices the person owns: the other device is asked to let go, verified, and the new one connects, over the local network (or Bluetooth when devices are near each other), with no account, no cloud and no servers. Bluetooth's own pairing settings and single-device volume apps can't move a one-device-at-a-time headset across devices like this.

## Operating Context

- Devices are linked once with a QR code; after that they find each other on any shared Wi-Fi or hotspot, or over Bluetooth nearby (Android to Android).
- Moves start from the app's Home ("Move here"), a Quick Settings tile (Android), the tray icon (Windows), or automatically when something starts playing (optional).
- Android can run "Only while open" or "Stay reachable" (a foreground service with a notification).
- Help and diagnostics explains failed moves and can share a report.
- Two editions on Android: GitHub (no ads, self-updates) and Google Play (one banner ad on Home).

## Capabilities and Constraints

- Android 12+ and Windows 10/11. Android uses non-public Bluetooth APIs for connect/disconnect; some phone makers restrict them, and the app reports compatibility honestly.
- One-device-at-a-time ("single-point") headsets are the main case; multipoint headsets join rather than move.
- Per-headset codec preference (SBC) exists from 0.8.2, using a Companion Device association.
- Audio rules feasibility: call start/end detection, media/call volume changes, fades and volume caps (in volume steps, with approximate dB) are possible; choosing separate devices for calls and music is uncertain; streaming one device's audio to another is a later, separate project.
- Terminology: "Move here", "Your headphones", "Your devices", "Link a device", "Stay reachable", "Help and diagnostics", "Nearby". Android calls the Bluetooth permission "Nearby devices".

## Brand Commitments

- The name "Handoff" stays.
- The logo will be redesigned from scratch (the current curved-arrow mark is not binding).
- Voice: plain, friendly, specific; say what happened and what to do; no jargon (see docs/COPY.md).
- Past lesson: a decorative 0.7.0 "stage" redesign was rejected as overdone; the plainer list layout won. Usability beats novelty.

## Evidence on Hand

- Real screenshots with demo data: docs/screenshots/ (android-home, android-before, android-moving, android-move, android-settings, windows-*).
- Current brand files: docs/brand/ (logo SVG/PNG, Play icon).
- Design and copy rules of the current app: docs/DESIGN.md, docs/COPY.md.
- No testimonials, user counts, reviews or press exist; never invent them.

## Product Principles

1. Moving headphones is the main job; everything else stays out of its way.
2. Always show where the headphones are and what's happening, in plain words.
3. Honest about limits: say when Android or a phone maker blocks something, never pretend.
4. One place per concern: rules in one area, help in one area.
5. Private by default: no account, no cloud, only the person's own devices.

## Accessibility & Inclusion

Status never relies on colour alone, touch targets are at least 48 dp, and every state is announced in words (see docs/DESIGN.md). Works in light and dark themes and with large font sizes.
