# Data safety form: answers

Play Console → Policy → App content → **Data safety**. For versions with Google sign-in (DECISIONS P87).
Versions up to 1.2.0 had no internet permission and answered "No" to the first question.

## Data collection and security
- **Does your app collect or share any of the required user data types?** → **Yes.**

  Why: Google counts data as collected when the app sends it off the phone, whoever receives it. With sign-in,
  the log goes to the user's own Google Drive. That we never see it doesn't change the answer.
- **Is all of the user data collected by your app encrypted in transit?** → **Yes** (HTTPS only).
- **Which methods of account creation does your app support?** → *My app does not allow users to create an
  account.* If it then asks about signing in with an account made elsewhere: **Yes**, a Google account, optional.
- **Do you provide a way for users to request that their data is deleted?** → **Yes**: in the app, Settings →
  Backup → Delete the copy in Google Drive.

## Data types
Tick these two, nothing else:

| Type | Why |
|---|---|
| Health and fitness → **Fitness info** | plans, sets, weights, reps |
| Health and fitness → **Health info** | a plan's notes can name an injury, for example "easy on the left knee" |

For both: **Collected** (not shared), **not** processed ephemerally, **users can choose** whether it's collected
(optional), purpose **App functionality** only.

*Not shared:* the user signs in to have it put in their own Drive, and Google's definition of sharing leaves
out what a user starts and expects. The same goes for handing a message to an AI app or opening a YouTube
search (DECISIONS P66, P67, P77).

*Not ticked, on purpose:* the email address. Google tells it to the app, which shows it in Settings and keeps it
on the phone; the app doesn't send it anywhere. Reading the clipboard for an AI's answer (P77) stays on the
phone too.

## Before you submit, double-check
- [ ] No libraries were added since this was written that phone home (analytics, crash reporting, ads). The app
      uses AndroidX, Compose, Room, kotlinx libraries and Google Play services' sign-in library.
- [ ] The privacy policy URL is filled in and shows the version that describes Google sign-in.
