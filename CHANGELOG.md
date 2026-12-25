# Changelog

## 0.2.5 (26 Dec 2026)
- Ad blocker: understands the full filter rules of the lists, not just whole ad domains. It blocks ad and tracker
  addresses by path (`site.com/ads/…`, `/banner.js` on any site), so a site's own ads are blocked too, and obeys rules
  for some request types, third-party requests or some sites only.
- The lists' own exceptions now work: the rules that keep sites working (uBlock's and Brave's "unbreak" lists),
  whole-page exceptions and "don't hide ad boxes here" rules. `$important` and `$badfilter` work too.
- New list, on by default: Brave's fixes for sites that ad blocking breaks. Also offered (off): Brave's list of sites'
  own ads.
- Fixed: a site the lists name only in a pop-up rule opened as a blank page (canyoublockit.com was one).
- Rules that need a working copy of a script pages call (like video-ad code) are skipped, so video players keep
  working.

## 0.2.4 (25 Dec 2026)
- Browser finds more videos: players inside frames from other sites, playlists hidden behind addresses like
  `/stream.txt` (found by the type the server sends), and a single `.ts` video without listing every piece of a
  stream. The same video reported twice (with `range=` or `bytes=` in its address) shows once.
- A page that plays protected (DRM) video now says so in Found media, since such video can't be saved.
- Downloads send what the page sent: its referer and the browser's identity. Hotlink-protected videos and files
  that check where you came from now download. Links opened in the browser send a referer again (sites that check
  it showed an error page).
- Password-protected sites: the login typed in the browser's sign-in box fills the add screen's login (kept for this
  run of the app only), so the download works too.
- Files a site sends in answer to a form (a POST "Download" button) are saved; they failed before.
- A link's own `download="name"` is kept. A file with no ending in its name (sent as "octet-stream") gets one from
  its first bytes, so a zip is saved as .zip, and an image saved from the page gets .gif, .png or .jpg.
- Long-press a link: Download is the first choice.
- Ad blocker: hides ad boxes with all of the lists' hiding rules (only the first 4,000 were used), also on the first
  page after the app starts. A blocked ad image is now blank instead of a broken-image icon.
- mailto:, tel: and app links open their app again (they did nothing with "Open links in apps" off). Mail links offer
  mail apps only. "Open in app" links open the site's web page when the app isn't installed.

## 0.2.3 (24 Dec 2026, first public release on GitHub)
- Dlora is open source: the code is on GitHub under the GPL-3.0.
- Settings → About: a link to the source code, and (GitHub build only) Donate with PayPal and Pay with UPI.
- Fixed: a link with a folder inside its name (archive.org's `Content%2Fvideo.mp4`) showed and saved as
  `Content%2F…` or `Content_…`; it now uses the file's own name.

## 0.2.2
- Browser menu: most used first. Tabs, New tab, History, Downloads, Bookmarks, Found media, Find and Private tab
  are two labelled rows at the top; every group below runs from most to least used.

## 0.2.1
- Fixed: the browser closed when a page opened a new tab or pop-up (a link with target=_blank, window.open, or a
  download link that opens in a new tab). Such links now open in the same tab, so Back returns to the page; pop-ups a
  page opens by itself still wait behind the "Pop-up blocked" bar.

## 0.2.0
- Browser: removes tracking tags (utm_source, fbclid…) from links, sends Global Privacy Control, tries https:// first
  and falls back to http://. Three switches in browser Privacy settings, all on.
- Browser: pop-ups a page opens without a tap wait behind a "Pop-up blocked" bar (open it, or always allow the site).
- Browser: smoother scrolling (the media finder no longer rescans changing pages constantly) and the screen's top
  refresh rate (90/120 Hz) while browsing.
- Browser: pages reach Dlora by web messages only (no JavaScript interface on web pages).
- Boost mode (off by default): on Wi-Fi, some parts also come over mobile data; daily mobile limit, off on roaming,
  VPN, Data Saver and battery saver, never for signed-in downloads.
- Statistics: downloaded per day, by file type and network, torrent upload; kept on the phone for 120 days.
- Torrent search merges the same torrent from several sources and filters by size; Add torrent has a file filter.
- A torrent whose files were moved or deleted stops and says so instead of downloading everything again.
- Find subtitles for downloaded videos (OpenSubtitles.com, with your own free key).
- Sharing a link: "Download it right away" (and Quick add) show an Undo / Open bar.
- Fixed: text on the first-start pages, lock screen and drawer was black in the dark and black themes.
- Fixed: the app name showed as "Lightning" on phones in Turkish, German, Russian and six other languages.
- Fixed: saving a file a web page made (blob) could close Dlora.
- Fixed: files downloaded from the browser were saved as .bin. The name now comes from the server's file name, the
  link and the file type, and a finished file with no ending gets one from its first bytes (zip, apk, pdf, mp4...).
- About, privacy policy and problem reports lead to the website and an email.

## 0.1.0 (8 Dec 2026, Google Play closed test)
First version.
- Download engine: up to 32 parts with dynamic splitting and take-over, server connection limits, crash-safe resume,
  ETag/Last-Modified checks, retries, speed limits, checksums, refresh and continue expired links.
- Video streams: HLS and DASH with quality, audio and subtitle choice, partial download, AES-128, MP4 join with Media3.
  Live HLS recording until you stop it or for a chosen length.
- Built-in player for finished and still-downloading files and for videos found in the browser.
- Torrents: magnet and .torrent, file selection, sequential download, DHT/LSD/PeX, public trackers, seeding, details.
- Browser: tabs, incognito profile, history, bookmarks, desktop mode, find, reader mode, translate, download catching,
  media finder, page grabber, ad blocking, userscripts.
- Rules: Wi-Fi only, charging only, VPN only, battery limit, scheduler, per-site parts and downloads at once, daily
  data cap, proxy and DNS over HTTPS.
- Capture from share/open-with/clipboard, batch links, Quick Settings tile, shortcuts, LAN remote control, an intent
  for automation apps, floating progress bubble.
- Rename and move finished files; edit parts, speed limit and headers of a download in the list.
- Backup/restore, link and cookies.txt import, unpack ZIP/7z/TAR after download, background-kill help, app lock,
  local crash reports, update check (GitHub build only).
- Separate Google Play build with fewer permissions.
- Material 3 Expressive design with light, dark and black themes.
- Many more options: Digest login, reserve space, always retry, wake/Wi-Fi lock
  switches, finish actions, diagnostics log, clipboard rules, time filter, bits per second, language picker, link
  handler switches, `dlora:` links, sounds and vibration, notification options, Tor/I2P, ad blocking in all apps
  (local DNS VPN), torrent port/PeX/trackers/limits, element hiding and picker, blob downloads, uploads, offline pages,
  print/PDF, page source, home-screen shortcuts, speed dial, more search engines, image search, incognito protection.
- New screens: welcome, download details with live speed graph and parts map; header speed line; finish animation;
  five app icon colours.
- Fixed: plain http:// links and pages were refused.
- New browser and download list: the browser start page with search box and shortcuts
  (it was blank), a share chooser (open in Dlora's browser or download), a "Dlora Browser" launcher icon, the full
  browser menu, full-screen video, picture-in-picture, background play, page resources, read aloud, saved pages,
  per-site settings, "Open in app?" for app links (they did nothing before), browser settings, tab and history
  screens, the + menu, category/page-title/hidden-file/user-agent/remembered-login options in the add screen, batch
  digits and link checks, Start now, Open folder, merge with audio, storage info, leftover part files, help, settings
  search.
- Engine: reconnects stalled or crawling connections, races the last piece, backs off on HTTP 509, and refuses a web
  page saved under a file's name.
- Fixed: a crash on Android 7 when counting the day's data use.
- More features: several queues with their own downloads at
  once and hours, FTP/FTPS downloads with resume, RSS feeds with filters and automatic downloads, a torrent watch
  folder, seeding ratio/time limits, torrent encryption, anonymous mode and IP blocklists, file name templates, QR
  codes (scan a link with the camera or from a picture, show a link as a code), a home-screen widget, and expired
  links found again on their page without the user.
