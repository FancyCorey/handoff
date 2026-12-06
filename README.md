<p align="center"><img src="docs/brand/handoff-logo-512.png" width="120" alt="Handoff logo"></p>

<h1 align="center">Handoff</h1>

<p align="center"><b>Your Bluetooth headphones, on whichever device you pick up.</b><br>
One tap moves your headphones between your Android phone, tablet and Windows PC.</p>

<p align="center">
  <a href="https://github.com/FancyCorey/handoff/releases/latest"><b>Download the latest version</b></a>
  &nbsp;·&nbsp;
  <a href="docs/GETTING_STARTED.md">Getting started</a>
  &nbsp;·&nbsp;
  <a href="#compatibility">Compatibility</a>
  &nbsp;·&nbsp;
  <a href="#qa">Q&amp;A</a>
</p>

<p align="center">
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Windows 10/11" src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4?logo=windows&logoColor=white">
  <img alt="Free and open source, MIT License" src="https://img.shields.io/badge/free%20%26%20open%20source-MIT-blue">
  <img alt="No account needed" src="https://img.shields.io/badge/account-not%20needed-555">
</p>

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/android-before.png" width="230" alt="The phone shows Aurora Buds on Studio PC, with a Move here button"></td>
    <td align="center"><img src="docs/screenshots/android-moving.png" width="230" alt="The card while the headphones move: Asking Studio PC to let go, with Cancel"></td>
    <td align="center"><img src="docs/screenshots/android-move.png" width="230" alt="The card says Moved here"></td>
  </tr>
  <tr>
    <td align="center"><sub>Your headphones are on the PC</sub></td>
    <td align="center"><sub>Tap <b>Move here</b> on your phone</sub></td>
    <td align="center"><sub>A few seconds later, they're on your phone</sub></td>
  </tr>
</table>

---

You're listening on your laptop, then pick up your phone to watch a video, and the sound stays on the laptop. Normally you'd open Bluetooth settings on the laptop, disconnect, then do the same on your phone. **With Handoff you tap Move here on the phone, and that's it.** The laptop lets go of the headphones and your phone connects to them. You don't even need to touch the laptop.

## What you can do

- **Move your headphones with one tap**, from a phone, a tablet or a PC, in any direction.
- **See where your headphones are** from any of your devices, along with their battery level.
- **Use it anywhere.** Link your devices once and they find each other on any Wi-Fi: at home, at work or on the road. No Wi-Fi? A hotspot from your phone or PC is enough.
- **Know what's happening.** Handoff checks that the headphones connect, tries again if the move needs it, and explains what to do next if it can't finish.
- **Stay in control.** Cancel a move at any time, and choose whether Handoff should run in the background.
- **Keep your headphones on your phone.** The phone that makes your calls can keep the headphones (and your car). Your tablet plays *through* it, mixed with the phone's own sound, with a slider for each device. A call in an app on the tablet borrows the headphones and gives them back when it ends.
- **Hear your phone on your PC** without moving the headphones: **Play there** sends the phone's sound to the PC.
- **Reach it quickly** from a Quick Settings tile or **Move here** right in the notification on Android, or the tray icon on Windows.
- **Fits your phone.** On Android 12 and newer, Handoff takes its colours from your wallpaper or theme.

## Get started

1. **Download** Handoff for each of your devices from the [latest release](https://github.com/FancyCorey/handoff/releases/latest):

   | Your device | File |
   |---|---|
   | Android phone or tablet | `Handoff-<version>.apk` |
   | Windows PC | `Handoff-<version>-setup.exe` |

2. **Pair your headphones** with each device as you normally would, in its Bluetooth settings.
3. **Link your devices.** One shows a code, the other scans it, and you confirm that both show the same number.
4. **Add your headphones** in Handoff on each device.

Then tap **Move here** whenever you want to listen on another device. The [getting started guide](docs/GETTING_STARTED.md) walks through every step.

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/android-link-code.png" width="230" alt="A link code shown on Android"></td>
    <td align="center"><img src="docs/screenshots/windows-link-approval.png" width="260" alt="Windows asking to link My Phone after checking the 6-digit number"></td>
    <td align="center"><img src="docs/screenshots/android-home.png" width="230" alt="The headphones on the phone at 80% battery, with Studio PC online"></td>
  </tr>
  <tr>
    <td align="center"><sub>Show a code on one device…</sub></td>
    <td align="center"><sub>…and confirm on the other</sub></td>
    <td align="center"><sub>Every device knows where your headphones are</sub></td>
  </tr>
</table>

## Editions

Handoff for Android comes in two editions with exactly the same features. Pick whichever suits you.

| | GitHub edition | Google Play edition |
|---|---|---|
| Price | Free | Free |
| Features | Everything | Everything |
| Where to get it | [GitHub Releases](https://github.com/FancyCorey/handoff/releases/latest) | Google Play (coming soon) |
| Updates | Built-in, signed update check | Google Play |
| Ads | None, and no advertising code | One small banner at the bottom of the home screen |
| Privacy | No analytics, no tracking | Handoff itself collects nothing; Google's ad SDK does (see the [privacy policy](PRIVACY.md#advertising-in-the-google-play-edition)) |

Both are built from this repository and are open source under the MIT License. The Windows app is on GitHub only and has no ads.

## Compatibility

| | Works with |
|---|---|
| **Android** | Android 12 or newer, on phones and tablets |
| **Windows** | Windows 10 or 11 (64-bit), on laptops and desktops with Bluetooth |
| **Headphones** | Bluetooth headphones, earbuds and headsets, including ones that connect to two devices at once |

Not available yet: Android 11 or older, Windows on ARM, macOS, Linux, iPhone and iPad. The full [compatibility list](docs/BLUETOOTH_COMPATIBILITY.md#compatibility) covers speakers, car audio and LE Audio headphones.

## Private and secure

- **No account, no cloud.** Handoff has no servers and never sends your data to anyone. Your devices only talk to each other, on your own network. The GitHub edition and the Windows app contain no advertising or analytics code at all; the Google Play edition's one ad comes from Google, as the [privacy policy](PRIVACY.md) explains.
- **Only your devices.** A device can only join after you approve it on screen, with a code that works once and expires after five minutes.
- **Encrypted.** Everything your devices say to each other is encrypted, and Handoff can't be reached from the internet.
- **Safe updates.** The GitHub edition and the Windows app only install updates signed by this project, so a tampered download is rejected. The Google Play edition is updated by Google Play.

The technical details are in the [security overview](docs/SECURITY.md), and what is stored and sent where is in the [privacy policy](PRIVACY.md).

<table align="center">
  <tr>
    <td align="center"><img src="docs/screenshots/android-settings.png" width="230" alt="Android settings, with Only while open chosen for when the phone is locked"></td>
    <td align="center"><img src="docs/screenshots/windows-no-shared-wifi.png" width="260" alt="Windows suggesting a hotspot when no other device is on the same network"></td>
  </tr>
  <tr>
    <td align="center"><sub>Running in the background is your choice</sub></td>
    <td align="center"><sub>No shared Wi-Fi? Handoff suggests a hotspot</sub></td>
  </tr>
</table>

## Q&A

**Which headphones work?**
Any Bluetooth headphones, earbuds or headset that you can pair with your devices. Headphones that can connect to two devices at once work too: **Move here** disconnects them from your other devices so their sounds can't interrupt you, or, if you turn on **Stay connected to other devices**, connects this device as well and leaves the others.

**Does my audio go through Handoff?**
Sound goes straight from your phone or PC to your headphones. Handoff coordinates the connection and can ask Android to use SBC if you choose that option. The one exception is when you choose it yourself: see the next question.

**Can I hear my phone on my PC without moving the headphones?**
Yes. In Handoff on the phone, under **Play this phone's sound on**, tap **Play there** next to your PC. Android asks first. The phone goes quiet, and its sound (music, videos, games; never calls) plays on the PC, through whatever the PC is using, until you tap **Stop** on either device. Both need Handoff 0.9.0 or later and the same network. There is a short delay, so videos may be a moment behind, and some apps don't allow their sound to be played elsewhere.

**My headphones are on my phone. Can my tablet play through them?**
Yes, from Handoff 0.9.2. The phone that makes your calls keeps the headphones (**Settings → Your headphones live on → This phone**, the default). On the tablet, tap **Play there** next to your phone: the tablet goes quiet and its sound plays in the headphones, mixed with the phone's. Set the balance under **In** *your headphones* on the phone. When a call starts in an app on the tablet (WhatsApp, Meet…), the headphones move to the tablet for the call and go back to the phone afterwards. Both devices need Handoff 0.9.2, and the headphones must be connected to the phone.

**What if audio cuts out while my headphones are connected?**
On supported devices running Android 13 or newer, open the headphones in Handoff and choose **Bluetooth audio → Prefer SBC**. Android asks you to allow access to that pair. While Handoff is running, it checks the codec when the headphones connect and waits for any playback to pause before requesting a change. Choose **Stay reachable** to let Handoff do this in the background. The setting is local to this phone or tablet. [Playback troubleshooting](docs/GETTING_STARTED.md#if-something-goes-wrong)

**Do I need an account or an internet connection?**
No. Your devices just need to be on the same Wi-Fi, or on a hotspot from one of them. The GitHub edition only uses the internet if you ask it to check for updates. The Google Play edition also uses it to load its ad.

**Will it work on my Android phone?**
If it runs Android 12 or newer, most likely. Android doesn't offer apps an official way to connect headphones, so Handoff uses features that some phone makers can restrict. The first time you open Handoff, it tells you whether your phone supports it. See [Compatibility](#compatibility).

**Does it need to stay open?**
On Windows, Handoff runs in the tray. On Android, it works while the app is open. Choose **Stay reachable** in Settings if you also want other devices to take the headphones while your phone is locked.

**Why does Windows warn me about the download?**
Handoff is new and not yet code-signed, so Windows may say "Windows protected your PC". Choose **More info → Run anyway**. On PCs with *Smart App Control* switched on, Windows doesn't offer this option yet.

**Is it free? Are there ads?**
Yes, it's free and open source under the [MIT License](LICENSE). The GitHub edition and the Windows app have no ads. The Google Play edition shows one small banner at the bottom of the home screen, never while you're moving your headphones, and it has all the same features. See [Editions](#editions).

**Something's not working.**
The [troubleshooting section](docs/GETTING_STARTED.md#if-something-goes-wrong) covers the common cases. You can also [open an issue](https://github.com/FancyCorey/handoff/issues).

## For developers

Handoff is written in Kotlin: an Android app, a Windows app built with Compose Multiplatform, and a shared core that handles linking, encryption and moving the headphones. There is no server: each device runs Handoff, and the copies talk to each other directly on the local network.

```mermaid
flowchart LR
    phone["Android app"] <-->|"encrypted, local network"| pc["Windows app"]
    phone <-->|"encrypted, local network"| tablet["Android app"]
    phone -. Bluetooth .- headset(("Headphones"))
    pc -. Bluetooth .- headset
    tablet -. Bluetooth .- headset
```

The [architecture notes](docs/ARCHITECTURE.md) show how a move works step by step, the transfer states, device discovery and updates, with diagrams.

```bash
./gradlew test :app:assembleGithubDebug               # tests and the Android app (GitHub edition)
./gradlew :app:assemblePlayDebug                      # the Google Play edition (Google's test ads)
./gradlew :desktop:packageExe :desktop:packageMsi     # Windows installers
```

You'll need JDK 17 or newer and an Android SDK with platform 36.

| | |
|---|---|
| [Contributing](CONTRIBUTING.md) | Building, tests, demo mode and releases |
| [Architecture](docs/ARCHITECTURE.md) | How the apps are put together |
| [Security](docs/SECURITY.md) | Threat model, linking and encryption |
| [Bluetooth compatibility](docs/BLUETOOTH_COMPATIBILITY.md) | How Handoff controls Bluetooth on Android and Windows |
| [Hardware test plan](docs/HARDWARE_TEST_PLAN.md) | Checking a phone, PC and headset combination |
| [Privacy policy](PRIVACY.md) | What is stored, what is sent, and the Play edition's ad |
| [Release process](docs/RELEASE_PROCESS.md) | Versions, signing, GitHub and Google Play releases |
| [Google Play edition](docs/PLAY_STORE.md) | Editions, ads and consent, Data safety, store listing |
| [Branding](docs/BRANDING.md) | The logo, where it's used, and the name |

*The screenshots use Handoff's demo mode, so "My Phone", "Studio PC" and "Aurora Buds" are example devices.*

## License and credits

Handoff is free and open source under the [MIT License](LICENSE).

Handoff is not affiliated with Apple, and doesn't work with Apple's Handoff feature.

Its approach to connecting and disconnecting Bluetooth headphones was adapted from **[PodSwitch](https://github.com/Felip6499/PodSwitch)** by Felip6499 (MIT License). Credits and the licenses of every open-source component Handoff uses are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), and in the apps under **Settings → Licenses**.
