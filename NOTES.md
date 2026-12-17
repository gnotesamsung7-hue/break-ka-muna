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
- `BuzzServer.java`: plain-Java local HTTP server for Wi-Fi buzzers (port 8080–8090); `joinUrl()` checks scanned/typed join addresses (local IPs only)
- `PlayerActivity.java`: opens the host's buzzer page inside the app for players who have the app
- `USER_GUIDE.md`: plain user guide (keep its version in step with the app)
- `qr-card.html`: printable A6 download card (QR → latest release)

## Decisions
- v1.2.0: first APK. Break reminders use AlarmManager + notification; speech uses Android TextToSpeech.
- v1.3.0: Buttons tab. Quiz buzzers (one phone, 2–4 players; or Wi-Fi) and novelty buttons (panic, pandesal launch, do not press, self-destruct, boss switch, bahala na, soundboard).
- Wi-Fi buzzers: the host phone runs a tiny HTTP server; players scan a QR and buzz from any phone browser. Chosen over WebRTC QR pairing because players need no app and only one scan. Buzz order uses the host's receive time (fair enough for a party; Wi-Fi lag of a few tens of ms can matter in very close calls).
- v1.4.0: players with the app can join from **Join a game**: **Scan to join** (Google code scanner, no camera permission; needs Google Play services, may download the scanner module once) or type the address. Players without the app still scan with the camera and buzz in the browser. `usesCleartextTraffic` is on because the host page is plain http on the local network.
- v1.4.0: light/dark toggle (sun/moon) + Settings (theme, Effects Full/Lite/Off, sound effects on/off + volume). Theme and FX saved in localStorage keys `bkm-theme`, `bkm-fx`, applied before first paint. Reduced motion defaults to Lite.
- v1.4.0: FX pack in the accent colour only: calm boot (full on first launch/update, 1 s after; tap skips), cursor reticle + lock-on bracket + trail (mouse), tap ripple + bracket (touch), soft UI sounds, CSS 3D hologram of the breath-ring logo on Calm (drag, pinch/scroll zoom; auto-rotate only in Full).
- v1.4.0: Fredoka + Nunito (OFL) bundled as base64 woff2, no Google Fonts link. Palette 60/30/10: light #e8e2ff / #ffffff / #5b3df5, dark #15122a / #221d3d / #a28cff.
- v1.5.0: **Neon Deck** tab = the NEON DECK soundboard (`assets/neondeck.html`, also delivered standalone as `soundboard.html`) in an iframe, loaded on first visit. `?embed=1&theme=&fx=` hides its own boot and theme/effects controls; the app posts `{type:'bkm-look',theme,fx}` on theme/FX change. Its data uses its own keys (`neondeck-meta`, `neondeck-ui`, IndexedDB `neondeck`). Deck sounds keep playing on other tabs (backing music during quizzes); Stop All / Esc stops them.
- v1.5.0: MainActivity now has a WebChromeClient with `onShowFileChooser` (ACTION_GET_CONTENT, `audio/*`) so `<input type=file>` works in the WebView; result via `onActivityResult`.
- Name kept as "Break ka muna" (existing app; not renamed).
- QR for the join address is drawn by a small built-in encoder (`qrSvg`, byte mode, level L, versions 1–5), tested to decode.

## Tested / not tested
- Tested headless: all tabs, the Java buzzer server with three browser players, host QR decoding, novelty flows.
- Not tested on a real phone: Wi-Fi/hotspot play between devices, Scan to join (Google scanner), sounds, vibration, notifications.
