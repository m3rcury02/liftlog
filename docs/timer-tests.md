# Rest timer: phone test protocol

SPEC 7.3. Run on a real phone with the debug build (milestone 1's "Rest timer test" screen, or
from milestone 5 on, by logging a set). For each test: start a **90 s** timer (test 5: **180 s**),
then **lock the screen immediately**. Note how late the alert was, from the end shown on the
screen when you started.

Before you start, on the test screen check: **Timer mode = Exact alarm**, Alarms & reminders =
Allowed, Notifications = Allowed. If the mode says "Fallback service", run the tests once in
that mode too and say so in the notes. That's the less reliable path.

Phone: ______________________  Android version: ______  Build/date: ______________

| # | Situation | Pass/Fail | How late | Sound? | Vibration? | Lock-screen countdown? | Notes |
|---|-----------|-----------|----------|--------|------------|------------------------|-------|
| 1 | Screen off, app in background | | | | | | |
| 2 | App swiped away from recents | | | | | | |
| 3 | Phone on silent / vibrate | | | | | | |
| 4 | Battery saver on | | | | | | |
| 5 | Phone in a pocket, 180 s timer | | | | | | |
| 6 | Do Not Disturb on (record what happens) | | | | | | |

Also worth one try each (no table needed, note anything odd):
- −15 s / +15 s / Skip from the lock-screen notification.
- Tap "Rest over": the app should open and the sound stop.
- Restart the phone during a 3 min timer: the countdown should come back and ring on time.
- "Ring in silent mode" off + phone on silent: no sound, no vibration, notification only.

## What "pass" means
The sound and vibration start within ~2 s of the end, repeat for up to 30 s, and stop when you
tap Stop or open the app. If a test fails, paste the row back to Claude Code along with what you
heard and saw.
