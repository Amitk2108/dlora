<div align="center">

<img src="docs/brand/dlora-icon-512.png" width="112" alt="Dlora icon" />

# Dlora

**A fast, free and fully open-source download manager for Android.**

No ads · no tracking · no account · every feature free

Multi-part downloads · pause and resume · video streams · torrents with search · a browser that blocks ads and finds
videos · 13 languages

[![GitHub stars](https://img.shields.io/github/stars/Amitk2108/dlora?style=flat&logo=github&label=stars&color=yellow)](https://github.com/Amitk2108/dlora/stargazers)
[![Downloads](https://img.shields.io/github/downloads/Amitk2108/dlora/total?label=downloads&color=brightgreen)](https://github.com/Amitk2108/dlora/releases)
[![Latest release](https://img.shields.io/github/v/release/Amitk2108/dlora?label=latest&color=blue)](https://github.com/Amitk2108/dlora/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-blue.svg)](LICENSE)
![No ads, no tracking](https://img.shields.io/badge/ads%20%26%20tracking-none-success.svg)
![Min Android 7.0](https://img.shields.io/badge/Android-7.0%2B-informational.svg)
[![Made by Amit Kumar](https://img.shields.io/badge/made%20by-Amit%20Kumar-ff69b4.svg)](https://github.com/Amitk2108)
[![Follow @Amitk2108 on GitHub](https://img.shields.io/github/followers/Amitk2108?label=follow%20%40Amitk2108&style=social)](https://github.com/Amitk2108)

If Dlora is useful to you, **[give it a ⭐ on GitHub](https://github.com/Amitk2108/dlora)**: it helps others find it.

[![Watch Dlora in 60 seconds](docs/video/dlora-launch.jpg)](https://github.com/Amitk2108/dlora/releases/download/v0.2.3/Dlora-launch-video.mp4)

**▶ [Watch Dlora in 60 seconds](https://github.com/Amitk2108/dlora/releases/download/v0.2.3/Dlora-launch-video.mp4)**

[Website](https://amitk2108.github.io/dlora/) · [Download](#-download) · [Why Dlora](#-why-dlora) · [Screenshots](#-screenshots) · [Compared](#-dlora-compared) · [Features](#-features) · [Build](#-building-from-source) · [Community](#-community) · [Support](#-support-dlora) · [Contributing](CONTRIBUTING.md)

</div>

---

## 💡 Why Dlora

- **🔓 Fully open source.** Every line is here on GitHub under the GPL-3.0. Read it, build it yourself, improve it.
- **🚫 No ads, ever, and no premium tier.** Every feature is free for everyone. Nothing is locked behind a payment.
- **🕵️ No tracking.** No analytics, no account, no Google Play services, no Firebase. Your downloads, history and
  settings stay on your phone; a crash report leaves it only if you share it. See [PRIVACY.md](PRIVACY.md).
- **⚡ Fast.** Up to 32 parts per file and 30 downloads at once, with automatic retries and resume.
- **🌐 A browser that helps.** Blocks ads and trackers, and a download button beside the address bar lists every
  video and file on the page.
- **🧲 Torrents with search.** Magnet links and .torrent files, and a search of the Internet Archive's free films,
  books, music and software.

## 📸 Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01-downloads.png" alt="Download list"><br><sub><b>Downloads</b>: live progress, sorted by type</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02-add.png" alt="Add a download"><br><sub><b>Add a download</b>: name and type apart, size, folder, parts</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/07-details.png" alt="Download details with parts map"><br><sub><b>Details</b>: live speed graph and every part filling in</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/03-browser-start.png" alt="Browser start page"><br><sub><b>Browser</b>: search and your shortcuts</sub></td>
    <td align="center"><img src="docs/screenshots/04-browser-menu.png" alt="Browser menu"><br><sub><b>Browser menu</b>: the most used actions on top</sub></td>
    <td align="center"><img src="docs/screenshots/05-browser-media.png" alt="Videos found on a page"><br><sub><b>Found media</b>: every video on the page, ready to download</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/06-torrent-search.png" alt="Torrent search"><br><sub><b>Torrent search</b>: the Internet Archive, with size filters</sub></td>
    <td align="center"><img src="docs/screenshots/08-statistics.png" alt="Statistics"><br><sub><b>Statistics</b>: per day, by type and network, kept on your phone</sub></td>
    <td align="center"><img src="docs/screenshots/09-settings.png" alt="Settings"><br><sub><b>Settings</b>: every option, grouped</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/11-share-choice.png" alt="A shared link"><br><sub><b>Share a link</b> from any app: download it or open it in Dlora's browser</sub></td>
    <td align="center"><img src="docs/screenshots/12-welcome.png" alt="Welcome screen"><br><sub><b>First start</b>: three short pages</sub></td>
    <td align="center"><img src="docs/screenshots/10-about.png" alt="About"><br><sub><b>About</b>: source code, donations, privacy</sub></td>
  </tr>
</table>

## 📊 Dlora compared

How Dlora compares with 1DM, a popular closed-source download manager (a free version with ads and a paid
version, 1DM+), and with two open-source download apps, Gopeed and Seal.

| | **Dlora** | 1DM (free) | 1DM+ (paid) | Gopeed | Seal |
|---|---|---|---|---|---|
| Price | **Free** | Free | Paid | Free | Free |
| Ads | **None** | Yes | None | None | None |
| Open source | **Yes (GPL-3.0)** | No | No | Yes (GPL-3.0) | Yes (GPL-3.0) |
| Parts per download | **Up to 32** | Up to 16 | Up to 32 | Yes | Not listed |
| Downloads at once | **Up to 30** | Several | Up to 30 | Not listed | Not listed |
| Scheduler | **Yes** | 1DM+ only | Yes | Not listed | Not listed |
| Torrents | **Yes** | Yes | Yes | Yes | No |
| Torrent search | **Yes (Internet Archive)** | Not listed | Not listed | Not listed | No |
| HLS (m3u8) and DASH video | **Yes** | Yes | HLS | Not listed | Yes (yt-dlp) |
| Built-in browser | **Yes** | Yes | Yes | No | No |
| Ad and tracker blocking | **Yes, 34 lists, auto-updated** | Yes | Not listed | No | No |
| Finds videos on pages | **Yes** | Yes | Yes | No | From a page link (yt-dlp) |
| Queues and per-site settings | **Yes** | Not listed | Not listed | Not listed | Not listed |
| Account needed | **No** | No | No | No | No |
| Languages | 13 | Many | 22 | Many | Many |

<sub>"Not listed" means the feature is not mentioned in that app's Google Play description or project page. Based on
1DM's and 1DM+'s Google Play descriptions and Gopeed's and Seal's GitHub pages, December 2026. Something wrong?
[Open an issue](https://github.com/Amitk2108/dlora/issues). 1DM, Gopeed and Seal are their owners' products;
Dlora is independent and not affiliated with any of them.</sub>

## 📥 Download

**[⬇ Download the latest release](https://github.com/Amitk2108/dlora/releases/latest)** (APK, Android 7.0 or newer).
Pick `arm64-v8a` for almost every phone from the last eight years, `armeabi-v7a` for older 32-bit phones, or
`universal` if unsure. The GitHub build checks GitHub once a day for a new version (you can turn that off).

Every release is signed with this certificate (SHA-256), so you can check an APK is genuine:

```
99:6F:C7:94:B7:9F:FD:82:09:9A:F5:D0:A7:CA:06:D4:B7:F7:76:EA:C7:D8:6B:05:F7:32:F7:A6:67:99:65:BD
```

**Google Play (testing):** join the [testers group](https://groups.google.com/g/couchwave-testers) (anyone can),
then open [Dlora's test page](https://play.google.com/apps/testing/com.amitdevstudio.dlora) and tap *Become a
tester*. The Play version follows Google Play's rules: no torrent sources of your own, no YouTube, no donations.

## ✨ Features

**Fast, reliable downloads**
- Up to 32 parts per file. When a part finishes early, Dlora cuts the biggest remaining part in half and starts
  another connection; a connection that reaches the end of its part carries on into the next one.
- Respects servers that limit connections (HTTP 429/503/509) instead of hammering them.
- A connection that stalls or crawls while the others run is reconnected, and the last piece of a file is raced on a
  second connection, so one slow connection never holds the whole file up.
- A login or error page where a file was expected is reported instead of being saved under the file's name.
- Pause and resume any time, even after a restart. Progress is saved only after the data is on disk, so a crash never
  corrupts a file. A changed file on the server is noticed (ETag/Last-Modified) and started fresh.
- Expired link? Dlora opens the page the file came from out of sight, finds the same file and carries on. You can
  also paste a new link or open the page in Dlora's browser: it continues where it stopped.
- Adding a fresh link to a file you already half-downloaded offers to continue it.
- Retries with back-off, `Retry-After`, a fallback identity for servers that block fake browsers.
- Change the parts, speed limit or headers of a download that is already in the list; rename or move finished files;
  "Start now" skips the queue; open the file's folder; merge a video with a separate audio file into one MP4.
- The **+ menu** adds a link, the copied link, every link in a .txt file, a .torrent file, a **QR code** (camera or a
  picture), or opens the browser. Any download's link or browser page can be shown as a QR code for another phone.
- The add screen picks the category folder, offers the page title as the name, hidden files, user-agent presets, and
  remembers a site's login (encrypted with a key that never leaves the phone).
- **Details screen**: a live speed graph and an IDM-style **parts map** that shows every connection's piece filling in.
- Logins with Basic or Digest authentication; optional "reserve space first", "always retry" and wake/Wi-Fi lock switches.
- Plain `http://` links work as well as `https://`, and **FTP/FTPS** links (with login and resume).
- File name templates such as `{site}_{name}_{date}`.

**Video streams (HLS / DASH)**
- Pick the quality (with estimated size), audio track and subtitles; download only part of a video (from/to time).
- AES-128 encrypted streams, parallel segments, resume by segment.
- Joins into a normal MP4 with Media3 (no re-encoding, no quality loss), including separate audio + video. DRM is not
  supported, and the Google Play version does not download from YouTube.
- **Live streams**: records a live HLS stream from now until you stop it, or for a length you choose.
- Type the AES key by hand when a stream's key link stops working; keep the many small pieces in phone storage.

**Built-in player**
- Plays finished videos and music, files that are still downloading (as far as they have arrived), and videos found
  in the browser, with the page's login.

**Torrents**
- Magnet links and .torrent files, file selection, download in order (play while downloading), DHT, LSD, peer
  exchange, optional public trackers (never for private torrents), seeding, upload limit.
- Details screen with files, live peers and trackers; copy magnet link or info hash; check again; ask trackers.
- Per-torrent speed limits, add trackers, save the .torrent file; port, PeX, all-trackers, tracker list from a link,
  HTTPS tracker checks and client name in Settings; the same torrent added twice merges its trackers.
- Stop seeding at a ratio or after a time; encryption (prefer/force/off), anonymous mode, IP blocklists (P2P, eMule
  .dat, CIDR); a **watch folder** whose new .torrent files start by themselves.
- **RSS feeds** (RSS and Atom, with the torrent fields trackers add): filters with words or a regex, and new matching
  items download by themselves.

**Built-in browser**
- Tabs, incognito tabs with their own cookie profile, history (search, by day), bookmarks, desktop mode, find in
  page, reader mode, read page aloud, translate.
- A full menu with the most used actions on top: quick buttons, switches (block ads, capture audio/video, JavaScript, images, dark pages,
  background play) and every page, tab, video and browser action.
- Full-screen video, picture-in-picture, "force full screen" that plays the page's video in Dlora's player.
- **Shared links ask first**: open in Dlora's browser (and let it catch the download) or download straight away.
- Page resources (every file a page loaded, by type), saved pages list, clone tab, open the clipboard's links,
  remember tabs on exit, clear browsing data.
- Per-site settings (JavaScript, images, desktop, open links in apps) and "Open in app?" for app links such as
  `intent:`, `mailto:` and store links.
- Browser settings: homepage, text size, third-party cookies, clear on exit, and a separate "Dlora Browser" icon.
- Catches downloads with the page's cookies, user agent and referer, so protected links keep working.
- Finds the videos and audio a page plays and lists them for download; long-press any link or image to download it.
- "Find all files" lists every file a page links to (optionally two or three pages deep) for batch download.
- Ad and tracker blocking (hosts files and AdBlock rules, including element hiding), **tap to hide any element**,
  per-site allow list, userscripts (Greasemonkey style), and your phone's password manager through Android Autofill.
- Files a page builds itself (`blob:` and `data:` downloads) are saved too; file uploads work.
- Save pages offline, print or save as PDF, page source, add a page to the home screen, search with an image,
  a speed-dial start page, nine search engines plus your own, and incognito tabs that block screenshots.
- **Block ads in all apps** (GitHub/F-Droid build): a local VPN that only checks website names against the block
  lists; nothing leaves the phone through it.

**Your rules**
- Downloads at the same time, parts per file, global and per-file speed limits, fewer parts for chosen sites.
- Wi-Fi only, only while charging, only through a VPN, pause below a battery level, scheduler with start/stop times.
- **Several queues**, each with its own number of downloads at once and its own hours (for example a night queue).
- Proxy (HTTP, SOCKS4/5, Tor through Orbot, I2P) and secure DNS (DNS over HTTPS) for downloads and the browser;
  WebRTC is switched off in the browser while a proxy is on.
- At most N downloads at once from one site, and a daily data cap.
- Sort into Video, Music, Documents, Programs, Compressed, Images and Other folders; unpack ZIP, 7z and TAR (gz, xz,
  bz2) archives when done.

**Catch links from anywhere**
- Share to Dlora or pick it in "Open with" (videos, archives, APKs, documents, magnet and .torrent): the add screen
  opens on top of the app you were in. Copied links are offered when you open Dlora. Batch links with `*` ranges.
- A **home-screen widget** with what is downloading, its progress and speed, and add/pause buttons.
- Quick Settings tile, home-screen shortcuts, and an opt-in **remote control page** for a computer on the same Wi-Fi
  (PIN protected, local network only).
- An intent for automation apps such as Tasker ([details](#-for-automation-apps)).
- An opt-in floating bubble with the overall progress (and speed), shown over other apps while downloading.
- `dlora:https://…` links on web pages open the add screen; switches to stop Dlora handling web or download links.
- Clipboard rules: skip file types, or offer only links that look like files.
- When a download finishes: move it to a folder, remove it from the list, close Dlora when all are done; sounds and
  vibration per event; pop-up messages; detailed summary notification; hide downloads on the lock screen.

**Organised and good-looking**
- Material 3 Expressive design, light/dark/black themes, colours from your wallpaper, live summary, sections,
  swipe to pause or delete, search, sort, multi-select, properties with MD5/SHA-256.
- Backup and restore (settings, list, bookmarks), import links or cookies.txt, export all links to a file.
- Main menu extras: remove leftover part files, storage info, clear old notifications, help and questions; search
  in Settings.
- If your phone stops Dlora in the background, it tells you once how to fix it for your phone's make.
- Optional app lock with your fingerprint, face or screen lock (recent-apps preview hidden while it is on).
- A short welcome on first start, a live speed line in the header, a small celebration when a download finishes,
  five app icon colours, a time filter, bits-per-second speeds, and a private diagnostics log for support.
- In 13 languages (12 machine-translated, please help review), with right-to-left layout for Arabic.

## 🤖 For automation apps

Tasker, Automate, MacroDroid and similar apps can add downloads with an activity intent:

| | |
|---|---|
| Action | `com.amitdevstudio.dlora.action.DOWNLOAD` |
| Package | `com.amitdevstudio.dlora` |
| `url` (string, or the intent's data) | the link: http(s), `magnet:`, `.m3u8` or `.mpd` |
| `name` (string, optional) | file name |
| `folder` (string, optional) | full path of the folder to save in |
| `headers` (string, optional) | extra request headers, one `Name: value` per line |
| `start` (boolean, optional) | `false` adds it paused; default `true` |

It opens no screen. Started for a result, it returns `RESULT_OK` with the new download's `id` (long), or
`RESULT_CANCELED` for a missing or invalid link. From a computer with adb:

```bash
adb shell am start -a com.amitdevstudio.dlora.action.DOWNLOAD -p com.amitdevstudio.dlora \
    --es url "https://example.com/file.zip" --es name "file.zip"
```

## 🔧 Building from source

Requirements: JDK 17 and the Android SDK (platform 37.1). Gradle 9.4 and AGP 9.2 are fetched by the wrapper.

```bash
./gradlew :engine:test          # download engine tests (no device needed)
./gradlew :app:assembleFullDebug                      # debug APKs in app/build/outputs/apk/full/debug/
./gradlew :app:assembleFullRelease -Pfdroid           # release without the in-app update check
./gradlew :app:bundlePlayRelease                      # Google Play bundle (fewer permissions, no self-update)
```

Release signing reads `keystore.properties` (not in git); without it the release build is unsigned.

Project layout:

```
engine/   plain Kotlin engine + tests: HTTP multi-part downloads, HLS/DASH parsers and segment downloader
app/      Android app
  └─ com.amitdevstudio.dlora
       browser/   media sniffer, grabber, ad blocker, userscripts
       capture/   links shared or opened from other apps
       data/      settings, Room database, backup, cookies
       download/  queue manager, service, notifications, scheduler, network (proxy/DoH), LAN remote, tile, bubble
       player/    built-in Media3 player
       stream/    HLS/DASH runner, live recording, quality picker, Media3 muxer
       torrent/   libtorrent session, add-screen options, details screen
       ui/        main list, add sheet, settings, app lock, theme
       util/      file types, formatting, open/share helpers
       web/       the browser's Dlora side: menu, downloads, pop-ups
browser/  the built-in browser, based on Lightning Browser (MPL-2.0)
docs/     screenshots and brand images
fastlane/ store listing (F-Droid)
```

## 💬 Community

Questions, help and feature ideas: use **[GitHub Discussions](https://github.com/Amitk2108/dlora/discussions)**.
Found a bug? Open a [GitHub issue](https://github.com/Amitk2108/dlora/issues/new/choose). Please don't share private
links, cookies or logins in either place.

## ☕ Support Dlora

Dlora is free, with every feature, and stays that way: no ads, no premium tier. If it saves you time, you can
support its development (also in the app: *Settings → About*, GitHub version):

- **PayPal**: [paypal.me/amitoo7](https://paypal.me/amitoo7)
- **UPI** (India): `amitk2108@ptyes`, or scan the code with any UPI app

<img src="docs/img/upi-qr.png" width="160" alt="UPI QR code for amitk2108@ptyes">

A ⭐ on GitHub and telling a friend help just as much. Thank you!

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-00457C?logo=paypal&logoColor=white)](https://paypal.me/amitoo7)

## 🤝 Contributing

Bug reports, ideas, translations and pull requests are welcome: see **[CONTRIBUTING.md](CONTRIBUTING.md)**. The 12
machine-translated languages especially need native speakers.

## 👥 Maintainer and contributors

- **[Amit Kumar](https://github.com/Amitk2108)** (@Amitk2108): creator and maintainer

[![Contributors](https://contrib.rocks/image?repo=Amitk2108/dlora)](https://github.com/Amitk2108/dlora/graphs/contributors)

## 🔒 Privacy

No ads, no analytics, no account and no tracking. Dlora talks to the servers you download from, the websites you
open, torrent peers when you download a torrent, and, once a day, GitHub to check for a new version (GitHub build
only; you can turn it off). If Dlora crashes, the report stays on your phone until you choose to share it. Full
details: [PRIVACY.md](PRIVACY.md).

## ⚖️ Legal

- **General-purpose tool.** Dlora is a download manager. It does not host, index or link to any content. You are
  responsible for what you download and must respect copyright and each website's terms. DRM is not supported.
- **Independent work.** Dlora is an independent open-source project, **not affiliated with or endorsed by 1DM,
  ADM, IDM, Gopeed, Seal or any other app.** It contains no code, images or text from 1DM, ADM, IDM or any other
  proprietary download manager. Features common to download managers (parts, queues, a browser…) are general
  ideas, not anyone's property.
- **Built on open source.** The built-in browser is based on [Lightning Browser](https://github.com/anthonycr/Lightning-Browser)
  by Anthony Restaino (MPL-2.0). All third-party components and their licences are listed in [NOTICE](NOTICE).
- **Trademarks.** Names of other apps and services are trademarks of their owners and are used only to describe
  compatibility or comparison.
- **No warranty.** Dlora is provided "as is", without warranty of any kind (see sections 15–16 of the GPL).
- **Takedown or rights questions:** please open an issue on this repository.

## 📄 Licence

Copyright © 2026 **Amit Kumar** ([@Amitk2108](https://github.com/Amitk2108)).

Dlora is free software under the **GNU General Public License v3.0**: see [LICENSE](LICENSE). Third-party
components and their licences are listed in [NOTICE](NOTICE).
