# Break ka muna

New here? Read the [user guide](USER_GUIDE.md). Printable download card: `qr-card.html`.

Anti-stress app: calm minute, grounding, body relaxation, breathing, mood check-ins and journal,
soothing sounds, fidget maker and break reminders.

- The whole app is `app/src/main/assets/index.html`.
- Every push to `main` builds a signed APK with GitHub Actions and publishes it as the latest release.
- Download link (used by the QR code):
  https://github.com/gnotesamsung7-hue/break-ka-muna/releases/latest/download/break-ka-muna.apk
- To release a new version, raise `versionCode` and `versionName` in `app/build.gradle`.

The signing key is NOT in this repo. It lives in the repo's GitHub Secrets
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`). Keep your own backup of the .jks file.
