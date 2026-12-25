# Play Console declarations

Play Console → Policy → **App content**. Draft answers and the text to paste.

## Foreground service permissions (required: targets Android 14+)
The app declares two foreground service types (`AndroidManifest.xml`).

### `specialUse`: FallbackCountdownService
Used **only** when the user has not granted "Alarms & reminders": the service holds the rest
countdown and plays the end-of-rest alert. Paste into the declaration:

> Restbell is a gym rest timer. After the user logs a set, it counts down the rest they chose
> (10 s to 15 min) and alerts them with sound and vibration when the rest is over, even with the
> screen off. Normally this uses an exact alarm. If the user has not allowed exact alarms
> ("Alarms & reminders"), a foreground service with a visible countdown notification keeps the
> user-started timer running and alerts at zero. It stops as soon as the rest ends or the user
> skips it. No other foreground service type fits a user-started countdown timer of up to 15
> minutes: shortService is limited to about 3 minutes.

**Video** (Play asks for a link; an unlisted YouTube video is fine). Record on a phone with
Alarms & reminders **off** for Restbell:
1. Open Restbell, open a lift, type reps, tap **Done**.
2. Show the rest bar and the countdown notification (with −15 s / +15 s / Skip).
3. Lock the screen; show the countdown on the lock screen.
4. At zero, the "Rest over" alert rings and vibrates; tap **Stop**.

### `shortService`: RestAlertService
Plays the end-of-rest alert for at most 30 s after the exact alarm fires. If the form lists
shortService, describe it as:

> Plays the end-of-rest sound and vibration for up to 30 seconds when the user's rest timer ends,
> started by the exact alarm the user's own timer scheduled. It stops itself after 30 seconds or
> when the user taps Stop.

## Exact alarms: `SCHEDULE_EXACT_ALARM`
The app uses **SCHEDULE_EXACT_ALARM** (user-granted, off by default on Android 14+), **not**
USE_EXACT_ALARM, which is reserved for alarm-clock and calendar apps. There is no Play
declaration form for SCHEDULE_EXACT_ALARM. If a reviewer asks:

> Restbell schedules one exact alarm at a time for the end of a rest period the user has just
> started by logging a set. The alert must ring on time with the screen off; an inexact alarm
> can be delayed by minutes in Doze, which defeats the purpose of a rest timer. The app explains
> this on first launch and works (less reliably) without the permission.

## Other App content forms
- **Privacy policy**: the hosted URL of privacy-policy.md.
- **Ads**: No, the app contains no ads.
- **App access**: All functionality is available without special access. Signing in with Google is optional and
  only adds a backup.
- **Content rating**: complete the questionnaire. Category: Utility/Productivity or Health &
  Fitness reference; no violence, user-generated content shared with others, gambling or
  location sharing. Expect "Everyone" / PEGI 3.
- **Target audience**: 18+ (or 13+). Not designed for children.
- **Data safety**: see data-safety.md.
- **Health apps** (if Play shows this form): select **Activity and fitness** (workout tracking).
  The app does not use Health Connect or any health permissions.
- **Government app / financial features / news**: No.
