# Releases on GitHub (APK downloads)

Anyone can download Restbell from the repository's **Releases** page and install the APK
(DECISIONS P71). These are the release build (`io.github.m3rcury02.liftlog`, "Restbell": no
debug menu, none of the owner's data), signed with the **GitHub release key**: a key of its own,
not the debug key (that one is public, in the repo) and not the Play upload key.

## The key
- File `restbell-github.jks` (PKCS12), alias `restbell-github`, one password for store and key.
  Certificate SHA-256: `13:3F:12:C4:82:51:8B:E5:5F:72:DE:BE:6F:1A:CA:E6:FE:A1:86:46:67:4F:C8:0D:65:12:A1:1E:E9:2C:A0:28`.
- The owner keeps the file and the password in a password manager, with a second copy offline.
  **Never commit it** (`.gitignore` excludes `*.jks`).
- Every later APK on GitHub must be signed with this key, or it won't install over the earlier
  one: users would have to export a backup, uninstall and reinstall. If the key is lost, publish
  the next version as a new install and say so in its notes.

## Make a release
1. Bump `versionCode` (always up) and `versionName` in `androidApp/build.gradle.kts`.
2. `./gradlew check`, then build and sign with the key, without writing the password to a file:
   ```
   export UPLOAD_STORE_FILE=/path/to/restbell-github.jks UPLOAD_KEY_ALIAS=restbell-github
   read -s UPLOAD_STORE_PASSWORD; export UPLOAD_STORE_PASSWORD UPLOAD_KEY_PASSWORD="$UPLOAD_STORE_PASSWORD"
   ./gradlew :androidApp:assembleRelease
   ```
   The APK is `androidApp/build/outputs/apk/release/androidApp-release.apk`.
3. Check it: `apksigner verify --print-certs` shows the certificate above; `aapt2 dump badging`
   shows no `INTERNET` permission and no `application-debuggable`.
4. Install it on a phone (it sits next to "Restbell debug") and run the setup, the test ring and
   one logged set before publishing.
5. GitHub → Releases → **Draft a new release**: tag `vX.Y.Z` on `main`, title
   "Restbell X.Y.Z", the notes (what changed, how to install, the APK's SHA-256 and the
   certificate), attach the APK as `Restbell-X.Y.Z.apk`. Tick **Set as a pre-release** until it
   has run on a few phones.

## GitHub and Google Play
The Play version is signed by Google (Play App Signing), so it is a different install from the
GitHub APK with the same app id: Android refuses to update one with the other. Users move their
log with Settings → Export backup / Import backup. (Play can instead be set up with this key as
the app signing key, which would make them one app; decide before the first Play upload.)

Android developer verification ties a package name to the signing keys registered for it. Play
registers its own key for the Play app. If the GitHub APK is signed with a different key, add
that key to the same package in Play Console (Android developer verification page) before
publishing a GitHub release. Otherwise certified phones in regions where verification is enforced
may refuse to install it.
