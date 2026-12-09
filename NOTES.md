# Break ka muna: notes

- Package: `ph.markdave.breakkamuna` (do not change; changing it means uninstalling the old app and losing its data)
- Signing: keystore in GitHub Secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (key password = store password). Mark keeps the .jks backup.
- Build: `.github/workflows/main.yml` on push to main → signed APK → release `v<versionName>` with asset `break-ka-muna.apk`
- Latest download / QR link: https://github.com/gnotesamsung7-hue/break-ka-muna/releases/latest/download/break-ka-muna.apk
- Version lives in two places: `app/build.gradle` (versionCode, versionName) and `const VER` in `app/src/main/assets/index.html`. Bump both.

## Files
- `app/src/main/assets/index.html`: the whole app (also published as a Claude artifact)
- `app/src/main/assets/buzz.html`: player buzzer page, served by the host phone
- `MainActivity.java`: WebView + `window.Android` bridge (vibrate, speak, copy, break alarm, buzzer host)
- `BreakAlarm.java`: break notification when the app is closed
- `BuzzServer.java`: plain-Java local HTTP server for Wi-Fi buzzers (port 8080–8090)

## Decisions
- v1.2.0: first APK. Break reminders use AlarmManager + notification; speech uses Android TextToSpeech.
- v1.3.0: Buttons tab. Quiz buzzers (one phone, 2–4 players; or Wi-Fi) and novelty buttons (panic, pandesal launch, do not press, self-destruct, boss switch, bahala na, soundboard).
- Wi-Fi buzzers: the host phone runs a tiny HTTP server; players scan a QR and buzz from any phone browser. Chosen over WebRTC QR pairing because players need no app and only one scan. Buzz order uses the host's receive time (fair enough for a party; Wi-Fi lag of a few tens of ms can matter in very close calls).
- QR for the join address is drawn by a small built-in encoder (`qrSvg`, byte mode, level L, versions 1–5), tested to decode.

## Tested / not tested
- Tested headless: all tabs, the Java buzzer server with three browser players, host QR decoding, novelty flows.
- Not tested on a real phone: Wi-Fi/hotspot play between devices, sounds, vibration, notifications.
