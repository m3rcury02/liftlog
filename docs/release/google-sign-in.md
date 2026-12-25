# Setting up Google sign-in

Backup and sync (DECISIONS P87) uses the lifter's own Google Drive. Google answers only apps it knows,
so **until this is done once, "Sign in with Google" says it isn't ready**. It's free, takes about ten
minutes, and only the owner can do it. Nothing here is secret, and nothing goes into the code: Google
recognises the app by its package name and signing certificate.

Read 2026-12-25 from Google's own pages; the console moves things around, so the names may differ.

## 1. A Google Cloud project
1. Open [console.cloud.google.com](https://console.cloud.google.com) with the account that owns the Play
   listing. Make a **new project**, "Restbell". Don't reuse another app's: the project's name and state are shown
   to the people who sign in, and deleting one app's project would break the other.
2. APIs & Services → Library → **Google Drive API** → Enable.

## 2. What people see when they sign in (Google Auth Platform)
1. **Branding**: app name `Restbell`, your support email, and your email as developer contact. Home page
   `https://github.com/m3rcury02/liftlog`, privacy policy
   `https://github.com/m3rcury02/liftlog/blob/main/docs/release/privacy-policy.md`. **No logo**: a logo starts
   Google's verification.
2. **Audience**: External, then **Publish app** so it says *In production*. Left on *Testing*, only 100
   people you list can sign in, and everyone is signed out again after 7 days.
3. **Data access** → Add scopes → `https://www.googleapis.com/auth/drive.appdata`, and nothing else. Google
   lists it as non-sensitive: no review, no warning screen.

Google shows the app's *name* on that screen only after "Verify branding", which needs a home page on
a domain you own. Without it, sign-in works the same, but the name may be missing there.

## 3. Tell Google which apps are Restbell
Clients → Create client → **Android**, once for each row. Three rows have the same package name: Play signs
the app with three certificates (one for Android 16 and older, two for Android 17 and newer), and Google's
help says to register all three.

| Name | Package name | SHA-1 |
|---|---|---|
| Play, Android 16 and older | `io.github.m3rcury02.liftlog` | `45:67:A0:1A:BF:01:35:28:50:61:6F:57:9F:7E:80:88:EC:B3:01:35` |
| Play, Android 17 (classical) | `io.github.m3rcury02.liftlog` | `D8:B6:8E:AE:8F:08:AE:DC:8F:85:20:B7:D0:A5:AA:11:5D:6B:ED:04` |
| Play, Android 17 (post-quantum) | `io.github.m3rcury02.liftlog` | `25:AE:72:B7:99:E2:12:DC:A9:55:00:7E:0F:00:17:EF:08:85:0B:FB` |
| Debug builds | `io.github.m3rcury02.liftlog.debug` | `85:07:09:EE:F5:BD:23:7B:14:0C:0D:A6:03:CC:08:52:E2:EB:43:DA` |

The first three were read on 2026-12-25 from the app as Play delivers it (versionCode 3). Compare them with
Play Console → Protected with Play → Play app signing. An APK from GitHub is signed with its own key
(github-releases.md); for sign-in to work there, add a client with that key's SHA-1.

A new client can take from a few minutes to a few hours to work.

## 4. Play Console, before the first version with sign-in goes to testers
- **Data safety**: the new answers in data-safety.md. The old "No data collected" would be untrue.
- **App access**: stays "no special access": signing in is optional.
- **Store listing**: the new text and screenshot 7 (store-listing.md). The old ones say "no account" and
  "no internet permission".

## 5. Try it on a phone
1. Settings → Backup → Sign in with Google, choose the account, leave Drive ticked. It should say
   "Backed up to Google Drive".
2. On a second phone (or after clearing the app's storage, with an exported backup at hand): go through the
   setup and sign in on the last step. The plan and every set should come back.
3. Correct a set on one phone, leave the app for five minutes, open Restbell on the other.
4. Google account → Security → Third-party connections lists Restbell; removing it there signs it out.
