# Signing: Play App Signing with an upload key

Google keeps the real app signing key (Play App Signing, the default for new apps). You sign each
upload with your own **upload key**. If the upload key is ever lost or leaked, Google can reset it;
the app signing key is never at risk.

**Never commit the upload key or its passwords.** `.gitignore` already excludes `*.jks`,
`release*.keystore`, `upload*.keystore` and `keystore.properties`.

## 1. Make the upload key (once)
On your computer (needs a JDK; Android Studio includes one):
```
keytool -genkeypair -v -keystore restbell-upload.jks -alias upload \
  -keyalg RSA -keysize 4096 -validity 9125
```
Choose a strong password. Store the `.jks` file and the password in your password manager, and
keep a second copy somewhere offline. Don't put it in the project folder.

## 2a. Build the signed bundle on your computer
Create `keystore.properties` in the project root (git-ignored):
```
storeFile=/full/path/to/restbell-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
Then run `./gradlew :androidApp:bundleRelease`. The bundle is at
`androidApp/build/outputs/bundle/release/androidApp-release.aab`.

## 2b. Or build it on GitHub Actions
Add four repository secrets (GitHub → Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `UPLOAD_KEYSTORE_BASE64` | output of `base64 -w0 restbell-upload.jks` (macOS: `base64 -i restbell-upload.jks`) |
| `UPLOAD_STORE_PASSWORD` | the keystore password |
| `UPLOAD_KEY_ALIAS` | `upload` |
| `UPLOAD_KEY_PASSWORD` | the key password |

Then Actions → **Release bundle** → Run workflow. It runs every test, then uploads
`restbell-release-aab` (the `.aab` plus R8's `mapping.txt`) as an artifact.

## 3. First upload
1. Play Console → Create app → name **Restbell**, app, free.
2. Testing → Internal testing → Create release. Play App Signing is offered on the first upload:
   accept Google-managed signing.
3. Upload the `.aab`. Upload `mapping.txt` too (App bundle explorer → Downloads → ReTrace
   mapping file), so crash reports are readable.
4. Install from the internal testing link on your own phone **before** the closed test.

## The debug build vs. the Play build
Your phone's debug build (`io.github.m3rcury02.liftlog.debug`, "Restbell debug") is a separate
app from the Play one (`io.github.m3rcury02.liftlog`). Move your log across once: in the debug
app, Settings → Export backup; in the Play app, Settings → Import backup. Then uninstall the
debug app if you like.
