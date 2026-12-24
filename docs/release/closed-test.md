# Closed test checklist (12 testers × 14 days)

New personal developer accounts must run a closed test with **at least 12 testers opted in
for 14 days in a row** before they can apply for production (SPEC 9). Start it as soon as
there's a usable build: the clock only starts when testers opt in.

## Before inviting anyone
- [ ] Your own phone: install from **internal testing**, move your log across (signing.md, last
      section), do a real workout, run docs/timer-tests.md on the Play build.
- [ ] Data safety, privacy policy, content rating, target audience, ads and app access forms
      done (play-declarations.md). The closed track can't go live without them.
- [ ] Foreground service declaration with the video submitted.

## One person, one test
Someone who joined the **internal** test can't receive the closed test until they leave the internal one
(DECISIONS P86), and Google doesn't say that they count towards the 12. Keep only yourself on internal
testing. To move a tester:
- [ ] They open the internal test's link and tap "Leave the program", then open the closed test's link
      and tap "Become a tester".
- [ ] Then take them off the internal tester list (Testing → Internal testing → Testers).
- [ ] They must **not uninstall** Restbell, whatever Play's page suggests: that deletes their log. If they
      want to be safe, Settings → Export backup first.
- [ ] Anyone already opted in to the closed test stays opted in: leaving and coming back restarts
      their 14 days.

## Set up the closed track
- [ ] Testing → Closed testing → Create track (e.g. "Friends").
- [ ] Testers: a Google Group (easiest: people join themselves) or an email list. Add
      **15 or more**; some always drop out, and you need 12 *opted in* the whole time.
- [ ] Countries: where your testers are.
- [ ] Upload the release, roll it out to the track, wait for review (hours to a few days).
- [ ] Send testers the **opt-in link** and the Play Store link. Each must tap "Become a
      tester", then install from Play with the same Google account.

## What to ask testers (one message)
- Install, allow notifications and Alarms & reminders when asked.
- Import a plan or use the app for a workout or two. Above all: lock the phone during a rest
  and say whether it rang on time. Report phone model and Android version.
- **Stay opted in and keep the app installed for 14 days.**

## During the 14 days
- [ ] Every release goes to this track as well as to internal testing (DECISIONS P86).
- [ ] Check Play Console → Testing → Closed testing: opted-in tester count stays ≥ 12 every day.
      A tester only counts after 14 days in a row opted in. A replacement starts their own 14
      days, so someone leaving on day 10 can push your application back by up to 14 days.
      That's why you invite 15 or more at the start.
- [ ] The same people can test several of your apps at once: testers of another app of yours
      can join this closed test too (add them to this track's Google Group or email list).
- [ ] Watch Android vitals → Crashes & ANRs. Fix and ship updates as needed (updates don't reset
      the 14 days).
- [ ] Note what testers reported. Play's production application asks how you tested, what
      feedback you got and what you changed.

## Apply for production
- [ ] Dashboard → "Apply for production". Answer the questions about the test honestly: number
      of testers, how they used it, what you fixed.
- [ ] After approval: production release, staged rollout (e.g. 20 % → 100 %).
