# Data safety form: answers

Play Console → Policy → App content → **Data safety**.

## Data collection and security
- **Does your app collect or share any of the required user data types?** → **No.**

  Why this is correct: Google defines "collect" as transmitting data off the device. Restbell has
  no INTERNET permission and no SDKs that send data. Workout logs (health and fitness data) are
  processed only on the device, which Google explicitly does not count as collection.
  User-initiated export to a file the user chooses is not collection by the developer either.
  Nor is handing a message to an AI app (its own button or Android's share menu), or opening a
  YouTube search for an exercise name (DECISIONS P66, P67, P77): the user starts each one, picks the app,
  and expects the data to go there, which Google's definition of "sharing" exempts. Restbell
  itself transmits nothing. Reading the clipboard for the AI's answer (P77) happens on the device
  only, after the user sent a message to an AI, so it isn't collection either.

With "No", Play skips the per-data-type questions, encryption-in-transit and deletion-request
questions, and the store listing shows **"No data collected"** and **"No data shared with third
parties"**.

## Before you submit, double-check
- [ ] The release build has no `android.permission.INTERNET`. CI checks the merged manifest via
      `tools:node="remove"`. To check a bundle yourself:
      `aapt2 dump badging app.apk | grep uses-permission`.
- [ ] No libraries were added since this was written that phone home (analytics, crash reporting,
      ads). The app currently uses only AndroidX, Compose, Room and kotlinx libraries.
- [ ] The privacy policy URL is filled in (privacy-policy.md, hosted).
