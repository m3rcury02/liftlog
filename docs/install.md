# Installing the debug build on your phone

Builds come from the cloud, not from a computer connected to your phone, so you install the APK
file directly. No USB cable needed.

## Get the APK
Either:
- **GitHub Actions**: open the repository on GitHub → **Actions** → the latest green run on your
  branch → **Artifacts** → `liftlog-debug-apk`. It downloads as a zip; open it on the phone and
  tap the `.apk` inside. Or:
- **From Claude Code**: ask for the debug APK and it will be sent to you in the chat. Download it
  on the phone.

## Install it (once per phone)
1. Tap the downloaded `androidApp-debug.apk`.
2. Android asks to allow the app you downloaded it with (Files, Chrome, or the Claude app) to
   install unknown apps: **Settings → allow from this source**, then go back and tap **Install**.
3. If Play Protect warns about an unknown developer, choose **Install anyway**. It's your own
   build, signed with the project's debug key.
4. The app appears as **Restbell debug**. It can sit next to the Play Store version later.

## Updating
Install each new APK over the old one the same way. Your data stays: every build is signed with
the same debug key (`androidApp/debug.keystore`). **Don't uninstall** the debug app unless you've
exported a backup first; uninstalling deletes its data.

## First launch
A short setup walks through it, one step per screen: allow **notifications** and **Alarms &
reminders** (or the timer falls back to a less reliable mode), then, on Xiaomi, Oppo, Vivo,
Realme, OnePlus and Samsung phones, set battery use for Restbell debug to **Unrestricted** /
**No restrictions** (otherwise swiping the app away may stop the timer). Then a 10-second test
ring: lock the phone and check it rings. Help → **Show the setup steps again** repeats it.

## Crash logs (only if something crashes)
This needs a computer once:
1. Phone: Settings → About phone → tap **Build number** 7 times → back → Developer options →
   **USB debugging** on.
2. Computer: install Android platform-tools, connect the phone, accept the prompt on the phone.
3. Run `adb logcat -d > liftlog-log.txt` right after the crash and paste the part around
   `AndroidRuntime` / `FATAL EXCEPTION` back to Claude Code.

## Building locally (optional)
With Android Studio or the SDK installed: `./gradlew :androidApp:installDebug` with the phone
connected over USB debugging.
