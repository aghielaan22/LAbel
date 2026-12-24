&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;app/src/main/res/drawable-xxxhdpi/ic_label_launcher_foreground.png&quot; alt=&quot;LAbel logo&quot; width=&quot;210&quot;&gt;
&lt;/p&gt;

&lt;h1 align=&quot;center&quot;&gt;LAbel&lt;/h1&gt;

&lt;p align=&quot;center&quot;&gt;&lt;strong&gt;A music player that takes its colors from the song.&lt;/strong&gt;&lt;/p&gt;
&lt;p align=&quot;center&quot;&gt;An independent YouTube Music client for Android, built with Kotlin and Jetpack Compose.&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;a href=&quot;https://github.com/aghielaan22/LAbel/releases/latest&quot;&gt;&lt;img alt=&quot;Download the latest APK&quot; src=&quot;https://img.shields.io/badge/Download-Android_APK-7C4DFF?style=flat-square&quot;&gt;&lt;/a&gt;
  &lt;a href=&quot;https://github.com/aghielaan22/LAbel/releases/tag/v1.4.0&quot;&gt;&lt;img alt=&quot;Latest APK v1.4.0&quot; src=&quot;https://img.shields.io/badge/APK-v1.4.0-A78BFA?style=flat-square&quot;&gt;&lt;/a&gt;
  &lt;img alt=&quot;Android 8.0 and newer&quot; src=&quot;https://img.shields.io/badge/Android-8.0%2B-34A853?style=flat-square&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;a href=&quot;#features&quot;&gt;Features&lt;/a&gt; ·
  &lt;a href=&quot;#living-color--visuals&quot;&gt;Living Color&lt;/a&gt; ·
  &lt;a href=&quot;#label-pet&quot;&gt;LAbel Pet&lt;/a&gt; ·
  &lt;a href=&quot;#install&quot;&gt;Install&lt;/a&gt; ·
  &lt;a href=&quot;#build-from-source&quot;&gt;Build from source&lt;/a&gt; ·
  &lt;a href=&quot;#privacy--security&quot;&gt;Privacy &amp;amp; Security&lt;/a&gt; ·
  &lt;a href=&quot;#report-an-issue&quot;&gt;Report an issue&lt;/a&gt;
&lt;/p&gt;

## At a glance

| Home | Search | Now Playing | Lyrics |
| :---: | :---: | :---: | :---: |
| &lt;img src=&quot;docs/screenshots/home.png&quot; width=&quot;180&quot; alt=&quot;LAbel Home showing recently played songs and recommendations&quot;&gt; | &lt;img src=&quot;docs/screenshots/search.png&quot; width=&quot;180&quot; alt=&quot;LAbel Search showing a top match and song results&quot;&gt; | &lt;img src=&quot;docs/screenshots/player.png&quot; width=&quot;180&quot; alt=&quot;LAbel Now Playing with album artwork and a purple palette&quot;&gt; | &lt;img src=&quot;docs/screenshots/lyrics.png&quot; width=&quot;180&quot; alt=&quot;LAbel lyrics panel highlighting the current line&quot;&gt; |

*Screenshots from an earlier build.*

## Features

| | What you can do |
| --- | --- |
| **Discover** | Search songs, artists, albums, and videos with a clean pill search bar. Find playable mood mixes, a **Jump back in** 2×2 mosaic hero card, wider peeking **Recently played** / **Heavy rotation** shelves, and a dedicated Indie discovery shelf on Home. |
| **Listen** | Keep music playing in the background with improved stream-resolution retries and queue recovery. Manage and reorder your queue, swipe rows to queue or play next, set a sleep timer, save Song Moments, or tune sound with 16 EQ presets. |
| **Make it yours** | Choose from 7 artwork modes (**Cover**, **Vinyl**, **Sleeve**, **Vinyl 2.0**, **Sleeve 3D**, **Echo**, and **Halo**), **Graphite** monochrome theme, custom launcher icons, public-domain museum artwork backdrops, and Liquid Glass. |
| **Follow the lyrics** | Read cinematic timed lyrics with a soft top/bottom fade mask, spring-scaled active line, and distance-based dimming. Tap any line to seek, toggle Romanization for supported scripts, or share lyrics as a Living Color editorial PNG card. |
| **Watch** | Find music videos, video podcasts, and ASMR. Get Watch picks from your Music listening and continue native playback with the screen locked. |
| **Build your library** | Save likes and playlists with 2×2 mosaic collage covers (and deterministic generative art for missing slots), import YouTube or YouTube Music playlist links, and rediscover music in **Forgotten favorites** or **Heavy rotation**. |
| **Play from anywhere** | Use the notification, lock-screen controls, home-screen widget, or Quick Settings tile. Fully cached tracks can play again offline. |
| **Choose a lighter experience** | Turn on **Battery Saver** to pause ambient motion, simplify backdrops to calm tonal gradients, and pause next-track prefetching. |
| **Listen together** | Host or join a synced session and chat with text, emoji, stickers, and in-app banners using the [Studio relay](https://www.google.com/search?q=studio-relay%2FREADME.md). |
| **Share a Private Space** | Pair two accounts, save seven photos and five voice recordings, keep Our Mixtape, save private Studio sessions, alternate DJ picks, and exchange vocal replies. Builds configured for Firebase can notify you about incoming private Studio chat and listening invitations. |

## Living Color & Visuals

- **Living Color system**: extracts restrained palettes with capped background saturation (`≤ 0.36`) and dark lightness (`≤ 0.16`), crossfades across tracks over 650ms, and adds subtle anti-banding procedural grain with automatic tonal fallback on Battery Saver.
- **Graphite theme**: pure black/white monochrome calm available in **Settings → Appearance**.
- **Now Playing 3.0**: drag-handle pill, bold tight-tracked title, spring-pop like button, album-colored glow shadow under Play/Pause, and hairline album-colored progress bar in the floating Mini Player.
- **Generative covers & 2×2 mosaics**: deterministic FNV-1a cover art (8 palettes, 5 geometric patterns, optional monogram) replaces blank placeholders everywhere, and playlists render 2×2 mosaic collages automatically.
- **Editorial Album & Artist pages**: full-bleed blurred hero headers with scrims, floating artwork shadow, sticky translucent top bar fading in on scroll, pill **Play / Shuffle** buttons, and numbered track rows with a live animated equalizer indicator.

## LAbel Pet

Visit the **Pet** tab beside **Studio** for your 24×24 pixel companion (11 species × 4 moods):
- **Interactive gestures**: head pats, belly tickles, foot boops, double-taps, cuddles, and rubs with species-favorite reactions, tail-wag speed boost, and live contextual speech bubbles.
- **Daily care**: feed from the Daily Treat Bowl and earn XP and coins from listening.
- **Studio Jam Crew**: see friends' companion badges in Studio sessions, wave for mutual mood/XP/coin boosts, and earn co-listening bonuses.

## Watch mode

Use the mode switch at the far right of either header. Watch Home recommends music videos and podcasts using your recent songs, liked artists, and Watch activity. Follow artists and podcast creators from their videos or channels. The **ASMR** tab has its own follows, listening history signals, and recommendations. Search can narrow results by format and accepts public YouTube links. Watch checks the format before playback.

Press **Back** or swipe down the center of the player to minimize. Swipe up for fullscreen. Native playback continues with the screen off and supports Android media controls. Embedded fallback playback requires Watch to stay visible. The left and right edges adjust brightness and volume while the center is reserved for player gestures.

Open **Settings** from either mode for shared appearance, artwork, Liquid Glass, Battery Saver, and scrobbling accounts. The **Watch** tab in Settings contains video quality, gestures, effects, recommendations, SponsorBlock, cache, and Watch backups.

## Launcher icons

Keep the original or choose **Pixel Beat**, **Painted Night**, **Test Press**, **Cut & Paste**, **Acid Dial**, **After Hours**, **Risograph**, **Ghost Press**, or **Doodle Lab** in **Settings → Appearance → App icon**. Android launchers can take a moment to pick up a new icon. If a pinned Home shortcut stops opening after a switch, add LAbel to Home again from the app drawer.

## SHAMBO playback

In [SHAMBO](https://github.com/aghielaan22/shambo), add the built-in **LAbel** card using **Edit Home → Add widget**. Allow SHAMBO in Android’s **Notification access**, then start a playlist with at least two tracks in LAbel. The updated SHAMBO card uses the Media3 session for transport and shows only the actions the session reports as available. The separate **LAbel Now Playing** Android widget also works with hosts that support Android app widgets.

## Install

1. Open [GitHub Releases](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faghielaan22%2FLAbel%2Freleases%2Flatest) and download the APK under **Assets**. Download `LAbel-1.4.0.apk` from the **v1.4.0** release assets.
2. Open the APK on your phone. If Android prompts you, allow the browser or file manager you used to install apps from that source.
3. Open LAbel and search for a song.

**Requirements.** Android 8.0 or newer. Search and uncached streaming need an internet connection. Romanization requires Android 10 or newer and covers Hangul, Greek, Cyrillic, and Japanese kana on lines without kanji. Hardware-accelerated glass refraction is available on supported Android 13 and newer devices.

**Updating.** Check **Settings → Updates** or download the signed APK from GitHub Releases. Install it over an earlier build signed with the same key. Update downloads enforce HTTPS with per-hop redirect validation. If you’re switching from a differently signed build, export your library first from **Settings → Backup → Export library**.

## Build from source

Open the project in [Android Studio](https://www.google.com/search?q=https%3A%2F%2Fdeveloper.android.com%2Fstudio) with Android SDK Platform 37 installed. The CI workflow uses JDK 21 and Node 22 (for `studio-relay` tests). Gradle is supplied by the wrapper.

```bash
git clone https://github.com/aghielaan22/LAbel.git
cd LAbel
bash ./gradlew :app:fastCheck :app:lintDebug :app:assembleRelease
```

On Windows, run `.\gradlew.bat :app:fastCheck :app:lintDebug :app:assembleRelease` from the project root. To run the Studio relay tests:

```bash
node --test studio-relay/*.test.mjs
```

See [the publishing guide](https://www.google.com/search?q=docs%2Fpublishing.md) and [the v1.4.0 release notes](https://www.google.com/search?q=docs%2Freleases%2Fv1.4.0.md).

&lt;details&gt;
&lt;summary&gt;Project layout&lt;/summary&gt;

| Area | Responsibility |
| --- | --- |
| `PlaybackService` and `PlayerController` | Media3 playback, media session, queue recovery, and stream retries |
| `MusicRepository` and `LyricsRepository` | Catalog lookup, stream resolution, and lyric retrieval |
| `LivingColorPalette`, `LivingColorBackdrop`, `GenerativeCover`, `MosaicCover` | Restrained album-derived color math, animated backdrops, deterministic fallback covers, and 2×2 playlist mosaics |
| `pet/` (`ListenPetEngine`, `ListenPetSprites`, `PetScreen`, `StudioPetSync`) | Virtual companion state, 24×24 pixel sprites, touch gestures, and Studio social sync |
| `PlaybackAudioCache` | On-device audio cache |
| `SecretCipherStore`, `SafeJsonStore`, `WatchUrlPolicy`, `UpdateUrlPolicy` | Local secret encryption, crash-safe JSON persistence, and URL/redirect security policies |
| `StudioController` and `studio-relay/` | Session state, Cloudflare Worker relay, and Private Space lifecycle endpoints |

&lt;/details&gt;

## Privacy & Security

- **HTTPS-only transport**: `usesCleartextTraffic="false"` with a strict `network_security_config.xml`, plus Watch WebView and APK update per-hop URL validation.
- **Relay trust model**: Studio and Private Space relays are **not end-to-end encrypted**. A relay operator can read data routed through their Worker. Self-host your own `studio-relay` if you want full control.
- **Private Space lifecycle**: relay supports `POST /space/delete`, `POST /space/unpair`, `POST /space/rotate-key`, and rate limiting on `POST /space/join` (5 failed attempts / 10 min → `429`).

LAbel stores your library and listening history on your device. The app contacts these services when their features are used.

| Service | What it’s used for |
| --- | --- |
| YouTube and its image servers | Catalog searches, music streams, the embedded Watch player and thumbnails |
| LRCLIB | Lyrics lookup using the track title and artist |
| GitHub | Release checks, configurable in Settings |
| Your Studio relay | Room membership, playback synchronization, up to 24 hours of Studio chat history, pet badges/waves, and optional Private Space content including photos, playlist picks, shared artists, and recordings |
| ListenBrainz | Optional scrobbling when you connect an account |
| Art Institute of Chicago | Optional public-domain artwork browsing and backdrop images |
| Firebase Cloud Messaging | Optional device delivery for Private Space alerts. Push payloads contain an alert type and device identifier. |

Crash reports are saved locally. Review a report before sharing it publicly.

## Report an issue

Open a [GitHub issue](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faghielaan22%2FLAbel%2Fissues) with your LAbel version, phone model, Android version, and the steps that reproduce the problem. For search or playback problems, say which screen or operation failed.

LAbel is an independent project. YouTube, YouTube Music, and Google are trademarks of their respective owners. Catalog access may be affected by changes to YouTube.

## Credits

- [NewPipeExtractor](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2FTeamNewPipe%2FNewPipeExtractor) for catalog and stream extraction.
- [LRCLIB](https://www.google.com/search?q=https%3A%2F%2Flrclib.net%2F) for community-maintained lyrics.
- [Art Institute of Chicago](https://www.google.com/search?q=https%3A%2F%2Fapi.artic.edu%2Fdocs%2F) for the public-domain artwork gallery.
- [Jetpack Compose](https://www.google.com/search?q=https%3A%2F%2Fdeveloper.android.com%2Fdevelop%2Fui%2Fcompose), [Media3](https://www.google.com/search?q=https%3A%2F%2Fdeveloper.android.com%2Fmedia%2Fmedia3), [Coil](https://www.google.com/search?q=https%3A%2F%2Fcoil-kt.github.io%2Fcoil%2F), [OkHttp](https://www.google.com/search?q=https%3A%2F%2Fsquare.github.io%2Fokhttp%2F), [Palette](https://www.google.com/search?q=https%3A%2F%2Fdeveloper.android.com%2Fjetpack%2Fandroidx%2Freleases%2Fpalette), and [Haze](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fchrisbanes%2Fhaze).
- [BitChord](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fkushagrasinghx%2FBitChord) by kushagrasinghx for early design inspiration.
