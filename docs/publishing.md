# Publishing LAbel v1.1.1

The public v1.1.0 APK uses Android version code 5 and app ID `com.aghielaan22.label`. Publish v1.1.1 as a separate stable release. Version 1.1.1 uses code 6 and the same app ID.

## Commit and push the source

Use PowerShell at the local repository root. Apply the v1.1.1 release patch after the Space Media, v1.1.0 release, and Liquid Glass patches. Check that your current branch is `master` and that `origin` is the LAbel repository.

```powershell
git status -sb
git remote -v
git fetch origin
```

Stage the project files and review the names. APKs go under GitHub Release Assets. Keep local keystores, passwords, and relay secrets off GitHub.

```powershell
git add -- .gitignore README.md app/build.gradle.kts app/src docs studio-relay
git diff --cached --name-only
git -c core.whitespace=cr-at-eol diff --cached --check
git commit -m "Release LAbel v1.1.1"
git merge origin/master
```

If the only conflict is `README.md`, inspect both versions and keep the v1.1.1 content while retaining any edits you made on GitHub. The app source did not change in the inspected remote README commit. After resolving the README, run `git add -- README.md` and `git commit --no-edit`. Once the merge is complete, run `git push -u origin master`. Verify that the pushed source includes version name `1.1.1` and version code `6`.

## Build and verify the APK

1. Build from the exact final commit you intend to tag. Run `.\gradlew.bat :app:fastCheck` on Windows or `./gradlew :app:fastCheck` elsewhere.
2. In Android Studio, choose **Build → Generate Signed Bundle / APK → APK → release**. Use the keystore and alias for the published v1.1.0 APK and name the result `LAbel-1.1.1.apk`.
3. Verify the APK's certificate with Android SDK Build Tools. Run `apksigner verify --print-certs` on both the public v1.1.0 APK and the new APK. Their certificate SHA-256 digests should match.
4. Install the signed APK over the public v1.1.0 build on a test device. Confirm the app reports 1.1.1 and keeps its library and settings. Keep another device on v1.1.0 for the GitHub update test.

## Create the GitHub release

1. Open [Draft a new release](https://github.com/aghielaan22/LAbel/releases/new). Create a new tag `v1.1.1` against the pushed commit used for the build. Select `v1.1.0` as the previous tag if the form offers it.
2. Title the release **LAbel v1.1.1**, paste [the release notes](releases/v1.1.1.md), and attach the signed `LAbel-1.1.1.apk`.
3. Leave **This is a pre-release** unchecked. Select **Set as latest release** and publish after the upload finishes.
4. On the device still running v1.1.0, use **Settings → Updates → Check for updates**. Choose the update, confirm installation in Android, and reopen LAbel to verify it reports 1.1.1.
