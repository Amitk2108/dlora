# Dlora privacy policy

_Last updated: 24 December 2026 (statistics, subtitles, Boost mode)_

Dlora is a free, open-source download manager made by Amit Kumar. It has no account, no ads, no analytics and no
tracking. This page lists everything Dlora sends over the network and everything it keeps on your phone.

## What Dlora sends, and to whom

- **The servers you download from.** Dlora connects to the links you add, with the request headers needed for them
  (cookies from the built-in browser or from a cookies.txt you imported, user agent, referer, and any headers you
  type). Nothing is sent anywhere else.
- **Websites you open in the built-in browser**, like any browser. With ad blocking on, Dlora downloads the block
  lists you chose (by default from GitHub and easylist.to).
- **Torrent peers and trackers** when you download a torrent. Your IP address is visible to them, as in every torrent
  app. Public trackers are added only if that setting is on, and never to private torrents.
- **GitHub, once a day, to check for a new version** (only in the build from GitHub releases; you can turn it off in
  Settings, and the F-Droid and Google Play builds don't have it). The request contains no personal data.
- **Your secure-DNS provider** if you turned on DNS over HTTPS, and **your proxy** (or Tor through Orbot, or I2P) if you set one.
- **Ad blocking in all apps** (optional, GitHub/F-Droid build only): a local VPN that sees only the website *names*
  apps look up (DNS). Blocked names get "no such domain"; all others are passed to your network's own DNS servers,
  or to Cloudflare (1.1.1.1) and Quad9 (9.9.9.9) if those do not answer. No other traffic goes through it, and
  nothing is logged or stored.
- **A tracker list address** you entered in the torrent settings, fetched once a day.
- **OpenSubtitles.com**, only when you choose *Find subtitles* for a downloaded video and have added your own
  OpenSubtitles API key. Dlora sends the video's file name, a fingerprint made from its first and last 64 KB, and
  your API key; the subtitle you pick is saved next to the video.
- **Boost mode** (off by default): on Wi-Fi, some parts of a download also come over mobile data. It never runs on
  roaming, a VPN, Data Saver or battery saver, or for downloads that need a login.

## What stays on your phone

- The download list, settings, browser history and bookmarks, in Dlora's private storage.
- Download statistics (how much was downloaded each day, by file type and network), kept for 120 days.
- Crash reports: if Dlora crashes, the report is saved on your phone and offered the next time you open Dlora.
  It is sent only if you tap Share and pick an app.
- Downloaded files, in the folder you chose.

Uninstalling Dlora removes everything except your downloaded files.

## Permissions

| Permission | Why |
|---|---|
| Internet, network state, Wi-Fi state | download, and follow the Wi-Fi-only and VPN-only rules |
| Notifications, foreground service | show progress and keep downloads running |
| Wake lock | keep downloading with the screen off |
| Run at startup, exact alarms | resume after a restart and start scheduled downloads on time |
| All files access (optional, not in the Play build) | save into any folder you pick |
| Install apps (not in the Play build) | open APK files you downloaded and update Dlora itself |
| Display over other apps (optional) | the floating progress bubble, only if you turn it on |
| Biometric | the app lock, only if you turn it on; Dlora never sees your fingerprint, face or PIN |
| Vibrate | the optional vibration when downloads start, fail or finish |
| VPN service (not in the Play build) | the optional "Block ads in all apps"; Android asks you first |

## Remote control page

If you turn it on, Dlora serves a small page on your home network so a computer can add links. It answers only
devices on local addresses, needs the PIN shown in Settings, and cannot read or send your files.

## Children

Dlora is a general tool and does not collect personal data from anyone, including children.

## Contact

Questions or problems: open an issue at https://github.com/Amitk2108/dlora/issues.
