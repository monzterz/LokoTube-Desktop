# Changelog

Releases are tagged `v*`; each one builds the Windows `.exe`/`.msi`, the macOS `.dmg` (arm64 + Intel) and
the Linux `.deb`/AppImage through the three GitHub workflows.

## 0.2.9 — Windows updates itself quietly

- **Windows updates itself quietly.** Downloading a new release from inside LokoTube is no longer
  the end of it: once the installer is on disk, the banner's and the dialog's button become
  **Update now** — LokoTube closes and the installer runs itself (msiexec in quiet mode), replacing
  the app without a wizard and without an administrator prompt (the MSI installs per user). If the
  launch cannot be arranged, the old behaviour returns: the folder with the installer opens and one
  double-click does the rest.

## 0.2.8 — the lyrics keep time, and Windows' media controls

- **The lyrics stopped lagging behind the song.** The list only started moving once a line had
  already begun, and the glide took over half a second to arrive, so the words drifted behind the
  song by half a second at every line. It now starts a moment *before* the line is sung and lands
  as the line does (as the phone app does). The sung line and the word-by-word fill also follow a
  clock that runs with the frames instead of the player's forty readings a second, so a line
  changes when it is sung, not at the next reading.
- **Lyric timing, per song**: under the lyrics, **−0.1 s / +0.1 s** (and Reset when set) moves them
  when a source timed them a little early or late. Kept per song, as on the phone, and carried in
  backups.
- Lyrics files that carry LRC's `[offset:…]` tag are moved by it. That tag used to be ignored, so
  every line of such a file came early or late.
- **Windows' media controls**: LokoTube now appears as a player in the media flyout, on the lock
  screen and in the **Now Playing widget**, with the song, artist and progress, and the widget's
  play/pause/next/previous and seek reach the player. (No artwork in the widget yet.)

## 0.2.7 — it carries on, and the equalizer remembers

- **Videos carry on where you left off.** Opening a video you didn't finish starts a few seconds
  before you stopped, with a "Resumed at 4:12" note. The position is written every few seconds and
  when you leave the video. Clips under a minute (Shorts) and anything watched past 95% are not
  remembered; **Settings → Storage → Watch progress** clears them all.
- **Equalizer**: a **Preamp** slider (−12…+12 dB). The loudest boost is still pulled back
  automatically, so a boost can't clip. **Your own curves** can be saved under a name, picked from
  the Preset menu next to the built-in ones, and deleted. Five presets join the eight: Bass
  reducer, Electronic, Hip-hop, Jazz, Classical.
- Recent searches have **Clear all**.
- Backups now carry the equalizer curves and the watch positions.

## 0.2.6 — the update says when it is ready

- Once the new AppImage is downloaded the Home banner switches to **"Restart to finish updating"**
  instead of still offering the download.

## 0.2.5 — check for updates

- **Settings → About** shows the version (it was hardcoded and had gone stale) and has a
  **Check for updates** button.
- **Home** shows a banner when a newer release exists: version, a short prompt, and a Download button.
  Opening it lists the release notes.
- The update is fetched from GitHub's release page. On a Linux AppImage it lands next to the running
  one and the stable `LokoTube.AppImage` symlink moves to it — restart to switch, and older downloads
  are cleaned up. Elsewhere the file is saved and its folder opened.

## 0.2.4 — shelf arrows

- The video home's shelves (Live / Trending / Recommended) are longer than the window but had no
  scrollbar and no mouse affordance. Each shelf now has a round glass arrow on the right (and on the
  left once you have scrolled): one press moves three cards. The button sits on a dark disc as well as
  the glass, so it stays readable over a bright thumbnail.

## 0.2.3 — subscription feed

- **Subscriptions** section in the sidebar: the newest videos from the channels the account follows
  (`FEsubscriptions`), with a refresh button. It is account data, so a signed-out app shows a
  "sign in" line instead of an empty screen.

## 0.2.2 — full description

- Third sidebar tab on the watch page: **Description**, with the view count and upload date above it.
  The whole text arrives with the watch page (YouTube's "…more" is a client-side collapse), so there
  is no extra request and nothing is truncated. The text is selectable, since a description is
  usually a list of links to copy.

## 0.2.1 — comments and subscribing

- **Watch-page strip**: title, channel · subscribers and a Subscribe pill that reflects the account
  (guests get "Sign in to subscribe" instead of a dead button).
- **Comments** tab beside the video: author, time, text, likes and reply counts, a page at a time with
  "Show more comments"; the count comes from YouTube itself.

## 0.2.0 — video, Shorts, saving videos

- **Video section**: search, a Live / Trending / Recommended home, an Up next sidebar, quality
  switching, full screen, and live broadcasts (HLS).
- **Shorts**: vertical snap pager with mouse wheel / drag / arrow keys, autoplay (muted), auto-advance
  and the next Short resolved in the background.
- **Save videos**: one click writes a single `.mp4`/`.webm` to `~/Videos/LokoTube`. Video and audio
  arrive as separate streams and are joined with a **stream copy** — no re-encode, no quality loss, no
  bundled ffmpeg. The Downloads page lists them with play and delete.
- **1080p by default**: measured on a normal desktop CPU, 1080p holds real time at about one core,
  while 1440p/4K fall behind — those stay an explicit choice in the quality menu.
- Titles decode the HTML entities YouTube embeds (emoji show as emoji).
- Music panels no longer squeeze the video and its sidebar in the video section.

## 0.1.0 — first release

Rebranded LokoTube desktop client (from Sonara/Metrolist): music playback with synced lyrics, library,
playlists, radio, downloads, equalizer, mini player, tray, media keys, SponsorBlock, channel blocking,
multi-channel switching, and installers for the three platforms.

---

## Where the video work lives

| Piece | File |
|---|---|
| Stream resolving (SABR + HLS) | `desktop/.../playback/StreamResolver.kt` |
| Player, prefetch, seek | `desktop/.../playback/VideoPlayer.kt`, `VideoRenderer.kt` |
| Saving videos (stream copy) | `desktop/.../playback/Muxer.kt`, `VideoDownloader.kt` |
| Watch page data (comments, description, subscribe) | `innertube/.../models/response/WatchNextResponse.kt` |
| Shorts feed | `innertube/.../models/response/ShortsSearchResponse.kt` |
| Screens | `desktop/.../ui/VideoScreen.kt`, `ShortsScreen.kt`, `VideoHomeScreen.kt` |

Tests that talk to YouTube live (everything under `com.lokotube.desktop.playback`) are opt-in:
`./gradlew -p desktop test -PliveTests`.

## Known limits

- A channel's bell preference (All / Personalized / None) is **not** implemented: it is a command
  mutation InnerTubeX does not expose.
- The subscriptions feed and subscribing need a signed-in account. The feed is verified against a real
  account (Linux, v0.2.3); the Subscribe **action** is not — it would change the account's
  subscriptions, so it stays a user-side check.
- 1440p and 4K playback fall behind the clock (software decode). mpv/hardware decoding was measured
  and deliberately not added: 1080p already holds real time.