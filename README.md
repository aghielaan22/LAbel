<p align="center">
  <img src="app/src/main/res/drawable-xxxhdpi/ic_label_launcher_foreground.png" alt="LAbel logo" width="210">
</p>

<h1 align="center">LAbel</h1>

<p align="center"><strong>A music player that takes its colors from the song.</strong></p>
<p align="center">An independent YouTube Music client for Android, built with Kotlin and Jetpack Compose.</p>

<p align="center">
  <a href="https://github.com/aghielaan22/LAbel/releases/latest"><img alt="Download the latest APK" src="https://img.shields.io/badge/Download-Android_APK-7C4DFF?style=flat-square"></a>
  <a href="https://github.com/aghielaan22/LAbel/releases/tag/v1.3.3"><img alt="Latest APK v1.3.3" src="https://img.shields.io/badge/APK-v1.3.3-A78BFA?style=flat-square"></a>
  <img alt="Android 8.0 and newer" src="https://img.shields.io/badge/Android-8.0%2B-34A853?style=flat-square">
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#install">Install</a> ·
  <a href="#build-from-source">Build from source</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#report-an-issue">Report an issue</a>
</p>

## At a glance

| Home | Search | Now Playing | Lyrics |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="180" alt="LAbel Home showing recently played songs and recommendations"> | <img src="docs/screenshots/search.png" width="180" alt="LAbel Search showing a top match and song results"> | <img src="docs/screenshots/player.png" width="180" alt="LAbel Now Playing with album artwork and a purple palette"> | <img src="docs/screenshots/lyrics.png" width="180" alt="LAbel lyrics panel highlighting the current line"> |

*Screenshots from an earlier build.*

## Features

| | What you can do |
| --- | --- |
| **Discover** | Search songs, artists, albums, and videos. Find playable mood mixes and a dedicated Indie discovery shelf on Home. Start a station from the full-width Home card. |
| **Listen** | Keep music playing in the background, manage and reorder your queue, set a sleep timer, save a timestamp and note with Song Moments, or tune the sound with 16 EQ presets. |
| **Make it yours** | Choose cover, vinyl, or sleeve artwork. Choose a new launcher icon in **Settings → Appearance → App icon**, browse public-domain museum artwork for your backdrop, or adjust album-art colors and Liquid Glass. |
| **Follow the lyrics** | Read timed lines, tap a line to jump to it, or show a Latin-letter reading for supported lyrics. Share a song, selected lyrics, or a Year in Review as an image. |
| **Watch** | Find music videos, video podcasts and ASMR. Get Watch picks from your Music listening and continue native playback with the screen locked. |
| **Build your library** | Save likes and playlists, import YouTube or YouTube Music playlist links, and rediscover music in **Forgotten favorites** or **Heavy rotation**. |
| **Play from anywhere on your phone** | Use the notification, lock-screen controls, home-screen widget, or Quick Settings tile. Fully cached tracks can play again offline. |
| **Choose a lighter experience** | Turn on **Battery Saver** to simplify visuals and pause next-track prefetching. |
| **Listen together** | Host or join a synced session and chat with text, emoji, stickers, and in-app banners using the [Studio relay](studio-relay/README.md). |
| **Share a Private Space** | Pair two accounts, save seven photos and five voice recordings, keep Our Mixtape, save private Studio sessions, alternate DJ picks, and exchange vocal replies. Builds configured for Firebase can notify you about incoming private Studio chat and listening invitations. |

## Watch mode

Use the mode switch at the far right of either header. Watch Home recommends music videos and podcasts using your recent songs, liked artists, and Watch activity. Follow artists and podcast creators from their videos or channels. The **ASMR** tab has its own follows, listening history signals and recommendations. Search can narrow results by format and accepts public YouTube links. Watch checks the format before playback.

Press **Back** or swipe down the center of the player to minimize. Swipe up for fullscreen. Native playback continues with the screen off and supports Android media controls. Embedded fallback playback requires Watch to stay visible. The left and right edges adjust brightness and volume while the center is reserved for player gestures.

Open **Settings** from either mode for shared appearance, artwork, Liquid Glass, Battery Saver and scrobbling accounts. The **Watch** tab in Settings contains video quality, gestures, effects, recommendations, SponsorBlock, cache and Watch backups. Legacy Watch Later items and playlists are still included in Watch exports.

## Launcher icons

Keep the original or choose **Pixel Beat**, **Painted Night**, **Test Press**, **Cut & Paste**, **Acid Dial**, **After Hours**, **Risograph**, **Ghost Press**, or **Doodle Lab** in **Settings → Appearance → App icon**. Android launchers can take a moment to pick up a new icon. If a pinned Home shortcut stops opening after a switch, add LAbel to Home again from the app drawer.

## SHAMBO playback

In [SHAMBO](https://github.com/aghielaan22/shambo), add the built-in **LAbel** card using **Edit Home → Add widget**. Allow SHAMBO in Android’s **Notification access**, then start a playlist with at least two tracks in LAbel. The updated SHAMBO card uses the Media3 session for transport and shows only the actions the session reports as available. The separate **LAbel Now Playing** Android widget also works with hosts that support Android app widgets.

## Install

1. Open [**GitHub Releases**](https://github.com/aghielaan22/LAbel/releases/latest) and download the APK under **Assets**. Download `LAbel-1.3.3.apk` from the **v1.3.3** release assets.
2. Open the APK on your phone. If Android prompts you, allow the browser or file manager you used to install apps from that source.
3. Open LAbel and search for a song.

**Requirements.** Android 8.0 or newer. Search and uncached streaming need an internet connection. Romanization requires Android 10 or newer and covers Hangul, Greek, Cyrillic, and Japanese kana on lines without kanji. Hardware-accelerated glass refraction is available on supported Android 13 and newer devices.

**Updating.** Check **Settings → Updates** or download the signed APK from GitHub Releases. Install it over an earlier build signed with the same key. For a refreshed APK under the same release tag, download and install the replacement APK manually. If you’re switching from a differently signed build, export your library first from **Settings → Backup → Export library**.

## Build from source

Open the project in [Android Studio](https://developer.android.com/studio) with Android SDK Platform 37 installed. The CI workflow uses JDK 21. Gradle is supplied by the wrapper.

```bash
git clone https://github.com/aghielaan22/LAbel.git
cd LAbel
bash ./gradlew :app:fastCheck
```

On Windows, run `.\gradlew.bat :app:fastCheck` from the project root. The task builds the debug APK and runs the local unit tests. To run the app, select a phone or emulator and click **Run**. To build a distributable APK, use **Build → Generate Signed Bundle / APK** with your signing key. See [the publishing guide](docs/publishing.md) and [the v1.3.3 release notes](docs/releases/v1.3.3.md).

<details>
<summary>Project layout</summary>

| Area | Responsibility |
| --- | --- |
| `PlaybackService` and `PlayerController` | Media3 playback, media session, and queue control |
| `MusicRepository` and `LyricsRepository` | Catalog lookup, stream resolution, and lyric retrieval |
| `PlaybackAudioCache` | On-device audio cache |
| Library, playlist, and history repositories | Likes, playlists, and listening activity |
| `StudioController` | Session state and synchronization through a configured relay |

</details>

## Privacy

LAbel stores your library and listening history on your device. The app contacts these services when their features are used.

| Service | What it’s used for |
| --- | --- |
| YouTube and its image servers | Catalog searches, music streams, the embedded Watch player and thumbnails |
| LRCLIB | Lyrics lookup using the track title and artist |
| GitHub | Release checks, configurable in Settings |
| Your Studio relay | Room membership, playback synchronization, up to 24 hours of Studio chat history, and optional Private Space content including photos, playlist picks, shared artists, and recordings |
| ListenBrainz | Optional scrobbling when you connect an account |
| Art Institute of Chicago | Optional public-domain artwork browsing and backdrop images |
| Firebase Cloud Messaging | Optional device delivery for Private Space alerts. Push payloads contain an alert type and device identifier. |

Crash reports are saved locally. Review a report before sharing it publicly.

## Report an issue

Open a [GitHub issue](https://github.com/aghielaan22/LAbel/issues) with your LAbel version, phone model, Android version, and the steps that reproduce the problem. For search or playback problems, say which screen or operation failed.

LAbel is an independent project. YouTube, YouTube Music, and Google are trademarks of their respective owners. Catalog access may be affected by changes to YouTube.

## Credits

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) for catalog and stream extraction.
- [LRCLIB](https://lrclib.net/) for community-maintained lyrics.
- [Art Institute of Chicago](https://api.artic.edu/docs/) for the public-domain artwork gallery.
- [Jetpack Compose](https://developer.android.com/develop/ui/compose), [Media3](https://developer.android.com/media/media3), [Coil](https://coil-kt.github.io/coil/), [OkHttp](https://square.github.io/okhttp/), [Palette](https://developer.android.com/jetpack/androidx/releases/palette), and [Haze](https://github.com/chrisbanes/haze).
- [BitChord](https://github.com/kushagrasinghx/BitChord) by kushagrasinghx for early design inspiration.


## Security, Privacy & Relay Lifecycle Notes

- **HTTPS enforced**: App-wide `network_security_config.xml` disallows cleartext HTTP traffic.
- **Private Space trust model**: Private Space is **not** end-to-end encrypted; the configured Cloudflare Worker relay operator can access stored space content.
- **Lifecycle controls in `studio-relay/`**: Authenticated endpoints support permanent deletion (`POST /space/delete`), partner unpairing/revocation (`POST /space/unpair`), recovery-key rotation (`POST /space/rotate-key`), and bounded rate limiting on failed `/space/join` attempts.
- **Local checks & CI**:
  - Android: `./gradlew :app:fastCheck :app:lintDebug :app:assembleRelease`
  - Studio Relay: `node --test studio-relay/*.test.mjs`
