# Publishing LAbel v1.3.1

LAbel v1.3.1 uses Android version code **11** and package name `com.aghielaan22.label`. Apply the Watch update to the v1.3.0 source tree.

## Optional Private Space push setup

1. In Firebase, create or select a project and add an Android app with package name `com.aghielaan22.label`. Download its **google-services.json** to `app/google-services.json` before building the APK. This file is ignored by Git. Builds without it still support the existing in-app chat banners.
2. Enable Firebase Cloud Messaging in the same project. Create a service-account key with the Firebase Cloud Messaging API Admin role, keep its JSON file outside the repo, and store the entire JSON in your existing Cloudflare Worker secret.
3. If you are setting up the relay for the first time, run these commands from the repository root in PowerShell. Replace the sample path with the path to your own service-account file.

```powershell
$labelFcmKeyFile = "C:\private\label-fcm-service-account.json"
Get-Content -Raw $labelFcmKeyFile | npx wrangler secret put LABEL_FCM_SERVICE_ACCOUNT --config ./studio-relay/wrangler.toml
npx wrangler deploy --config ./studio-relay/wrangler.toml
```

The two test phones need the Firebase-enabled APK, Google Play services, notification permission, and a paired Private Space signed in to this Worker. Test with the app in the background or closed normally. Android can suspend delivery after a manual force-stop.

## Build and test

```powershell
.\gradlew.bat :app:fastCheck :app:lintVitalRelease :app:assembleRelease
node --test studio-relay/private-spaces.test.mjs studio-relay/relay.test.mjs studio-relay/space-push.test.mjs
```

Use Android Studio to build a fresh signed **LAbel-1.3.1.apk** with the previous APK's signing key. Use `apksigner verify --print-certs` on both APKs and compare the signing certificate SHA-256 digests. Upgrade over 1.3.0 on a test phone and confirm that Settings shows 1.3.1, existing playlists open, and the old icon selection is still active.

### 1.2.0 regression checklist

| Feature | Device check |
| --- | --- |
| Queue and recommendations | Turn off Repeat, tap a song from Home or Search, then open **Queue → Up next**. That recording should appear only as Now Playing. Play a single song and check autoplay suggestions. |
| Home moods and stations | Switch between Relax, Energize, and Focus. Start **Make a Station**, move the discovery slider, then replace upcoming station tracks. |
| Song Moments | Save a note or lyric at a known timestamp from the song options menu. Leave the song, reopen the moment, and check the jump. |
| Themes and sound | Try a custom accent, album art or a gallery backdrop, and a new preset from the equalizer. |
| Private Space | Pair two phones. Save a song and note to Our Mixtape, alternate picks in Take Turns DJ, opt into Blend for Two from both phones, and record and preview a pair of Duet Takes. |
| SHAMBO and external playback | Install the previously patched SHAMBO build, grant Notification access, play a queue of at least two tracks, and test pause, resume, and Next in its built-in LAbel card and LAbel's Android Now Playing widget. |

### 1.2.1 acceptance checks

| Feature | Device check |
| --- | --- |
| ListenBrainz | Tap **Sign in to ListenBrainz**. Copy the UUID from **Get token**. Use **Paste token → Connect** and check the account name. Play a track far enough to scrobble, then check your ListenBrainz history. |
| Museum | Open Vincent van Gogh and try **The Bedroom**. Try an open-access print from Hokusai or Beardsley. Open a Picasso museum link. Set an image and verify full framing, optional **Fill screen**, and **Clear** on a narrow phone. |
| App icon | Switch through all ten choices under **Settings → Appearance → App icon**. Open LAbel from the launcher, including after a restart, then switch back. |
| Listening invitation | With the receiving phone on its launcher and LAbel in the background, start a new private Studio from the other phone. Tap its alert and check that Space opens. |
| Private messages | Leave the listening session connected. Send a message while the recipient is away from the chat and check for an alert. Open the chat on the recipient phone and send again after 12 seconds. The message should appear in chat without a new push. |
| Shared media caps | Upload seven photos and five voice recordings across two paired accounts. Confirm the next upload in either category is refused, then delete one item and try again. |

### 1.2.2 acceptance checks

| Feature | Device check |
| --- | --- |
| Mood discovery | Open Relax, Energize, and Focus. Play tracks from each mood, then switch rapidly between moods while results are loading. |
| Indie discovery | Confirm that it sits immediately under Made for you. Listen to or like songs from a few artists and refresh. Check that the shelf includes a variety of nearby artists and songs. |
| Station | Check the card on a narrow screen, then start a station from the suggested song. |
| Search | Search for a song with both song and artist matches while previously scrolled down. Confirm the next query opens from the top. Switch to Artists and back to All. |
| Museum gallery | Try an open-access artwork from Van Gogh, open several individual Picasso or Basquiat museum pages, and revisit a previously loaded artist on a poor connection. |
| Saved Studio | Use two paired accounts and the updated relay. Play two tracks, leave a third queued, and save the session. After ending Studio, check from both phones that only the played tracks appear in order. Save the same session twice before ending it and confirm it updates one entry. |

### 1.3.0 Watch checks

| Feature | Device check |
| --- | --- |
| Mode switch | Start music, enter **Watch** from Music Home, and open a public embeddable video. Check that music pauses when you open the video. Return to **Music** and resume its original queue. |
| Player | Open a public video and test seeking, rotating in fullscreen, quality and captions when offered. Return via Android Back. Open an embed-disabled video and try **Open in YouTube**. |
| Local library | Follow a channel, save a video to Watch Later, and save a public playlist. Play a video for at least ten seconds, close the app, and confirm the follow, saves, and progress remain after reopening. |
| Shared links | In YouTube or a browser, share a public video, playlist, and channel link to LAbel. |
| Battery Saver | Turn it on in Watch settings. Check that feeds refresh on request and that the dock uses the simpler surface. Turn it off and verify the glass treatment where supported. |

## Push and upload

Review your changes and confirm `origin` is the LAbel GitHub repository before committing on `master`. The tracked APK and metadata under `app/release` are historical. Keep them, the Firebase service-account JSON, the signing key, and local build output out of this commit.

```powershell
git status -sb
git remote -v
git fetch origin
git add -- .gitignore README.md app/build.gradle.kts app/src docs studio-relay
git diff --cached --name-status
git -c core.whitespace=cr-at-eol diff --cached --check
git commit -m "Release LAbel v1.3.1"
git merge origin/master
```

If the merge changes the source, rerun the checks and rebuild from the merged commit before signing and pushing. When the signed build passes the device tests, run `git push origin master`.

On GitHub, [draft a new release](https://github.com/aghielaan22/LAbel/releases/new) with tag `v1.3.1` targeting the tested commit. Attach **LAbel-1.3.1.apk** and include the Watch features in the release description.

### Native Watch checks

Play an ordinary public video from Home and confirm it starts on one tap. Try a quality change mid-video and check that it keeps its position. Test fullscreen, gestures, and all four video looks on a supported device. Turn on Battery Saver and verify that the player uses the simpler rendering path.

Type a query into Search, switch topics on Home, and try following a channel that publishes both videos and Shorts. Save and restore a Watch backup, reopen Watch after leaving the app, then play a file from On this device. Test SponsorBlock in both manual and automatic modes with a video that has tagged segments. For Last.fm, authorize with your own API credentials and check for a qualifying music scrobble.
