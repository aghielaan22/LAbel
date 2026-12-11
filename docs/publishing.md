# Publishing LAbel v1.2.0

LAbel v1.2.0 uses Android version code **7** and package name `com.aghielaan22.label`. Version 1.1.1 used code 6. Use the original release signing key so Android can install the new APK over the published build.

## Verify and commit LAbel

Apply the 1.2.0 patch after both Our Mixtape patches, the follow-ups patch, and the recommendations compilation fix. Run these commands from your LAbel repository in PowerShell.

```powershell
git status -sb
git remote -v
git fetch origin
git add -- README.md app/build.gradle.kts app/src docs studio-relay
git diff --cached --name-status
git -c core.whitespace=cr-at-eol diff --cached --check
git commit -m "Release LAbel v1.2.0"
git merge origin/master
.\gradlew.bat :app:fastCheck
node --test studio-relay/private-spaces.test.mjs studio-relay/relay.test.mjs
```

Before committing, review the staged list and make sure it contains only the intended source and docs. Keep signing files, relay credentials, and generated APKs out of the commit. The APK and metadata already tracked under `app/release` are historical build outputs. Generate a fresh signed APK for this release.

If the merge reports conflicts, resolve and commit them before building.

## Verify the APK and SHAMBO

1. In Android Studio, use **Build → Generate Signed Bundle / APK → APK → release** with the existing signing key. Name the fresh output **LAbel-1.2.0.apk**. Run `apksigner verify --print-certs` on the new APK and the previous released APK and confirm the signing certificate SHA-256 digests match.
2. Install the signed APK over 1.1.1 on a test device. Confirm Settings shows v1.2.0 and that playlists, likes, and settings are still there.
3. Switch through the seven icons in **Settings → Appearance → App icon**, open LAbel from the launcher, and switch back to Original. Test while a track is playing and again after closing LAbel.
4. In a separate SHAMBO checkout, apply its companion patch and run `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`. Install the matching build, leave Edit Home, and test play, pause, next, and previous in the **built-in LAbel card** while a playlist with at least two tracks is active. Check the **LAbel Now Playing** Android widget separately. Test solo playback before testing a Studio host and guest.
5. If the SHAMBO checks pass, review its diff, stage `README.md`, `app/build.gradle.kts`, and `app/src`, commit the changes, merge the latest `origin/main` if needed, and push `main` in the SHAMBO repository.

## Push LAbel

After the build and device checks pass, push the tested commit from `master`:

```powershell
git push origin master
git rev-parse HEAD
```

Confirm the Android checks pass on GitHub. Use the recorded commit hash for the release tag.

## Deploy the Studio relay and publish

1. Deploy the updated relay to your existing Worker using `npx wrangler deploy --config ./studio-relay/wrangler.toml`. Verify Our Mixtape, Take Turns DJ, Blend for Two, and Duet Takes with two paired accounts.
2. Open [Draft a new release](https://github.com/aghielaan22/LAbel/releases/new). Create tag `v1.2.0` against the pushed commit used for the signed APK. Select `v1.1.1` as the previous tag if GitHub offers that option.
3. Title it **LAbel v1.2.0**, paste [the release notes](releases/v1.2.0.md), and attach **LAbel-1.2.0.apk**. Review the draft and uploaded asset, then mark it as the latest stable release and publish.
4. On a device still running 1.1.1, go to **Settings → Updates → Check for updates**, install the update, and confirm it opens as v1.2.0.
