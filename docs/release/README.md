# Releasing Restbell on Google Play

Work through these in order. Everything here is a draft for you to check and adjust.

0. **Before the first upload**
   - Play Console → Manage account → Account details: identity verification must be complete.
     Since 30 September 2026 every Play app's package name must be registered to a verified
     developer (Android developer verification). Play registers new apps by itself; check the
     **Android developer verification** page after creating the app, and register by hand only
     if it asks.
   - Decide who holds the app signing key (github-releases.md, last section). This can't be
     changed freely after the first bundle is uploaded: only through Play's key upgrade, which
     has limits.
1. **signing.md**: make the upload key, keep it out of the repo, build the signed bundle.
2. **privacy-policy.md**: paste its URL into Play Console. The repository is public, so
   `https://github.com/m3rcury02/liftlog/blob/main/docs/release/privacy-policy.md` works without
   GitHub Pages. Making the repository private later breaks that link, and Play can remove an
   app whose privacy policy link is dead.
3. **data-safety.md**: answers for the Data safety form.
4. **play-declarations.md**: foreground service, exact alarm and other App content forms.
5. **store-listing.md**: title, descriptions, screenshots; `store/` holds the 512 px icon and the
   1024×500 feature graphic.
6. **google-sign-in.md**: one-time set-up at Google, without which signing in doesn't work.
7. **closed-test.md**: the 12-tester, 14-day closed test new personal accounts need before
   production (SPEC 9).

Each release goes to internal testing **and** the closed test in the same session (DECISIONS P86).
Production is yours alone.

Version numbers: `androidApp/build.gradle.kts` → `versionCode` (must go up with every upload)
and `versionName`.
