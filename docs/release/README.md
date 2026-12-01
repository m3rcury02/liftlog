# Releasing Restbell on Google Play

Work through these in order. Everything here is a draft for you to check and adjust.

1. **signing.md**: make the upload key, keep it out of the repo, build the signed bundle.
2. **privacy-policy.md**: host it (GitHub Pages is free) and paste its URL into Play Console.
3. **data-safety.md**: answers for the Data safety form.
4. **play-declarations.md**: foreground service, exact alarm and other App content forms.
5. **store-listing.md**: title, descriptions, screenshots; `store/` holds the 512 px icon and the
   1024×500 feature graphic.
6. **closed-test.md**: the 12-tester, 14-day closed test new personal accounts need before
   production (SPEC 9).

Version numbers: `androidApp/build.gradle.kts` → `versionCode` (must go up with every upload)
and `versionName`.
