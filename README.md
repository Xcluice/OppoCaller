# Phone (OPPO-Style Native Android Caller)

100% native Kotlin + Jetpack Compose Android Phone & Contacts app (zero HTML, JavaScript, or WebView), built for Android 8.0 Oreo+ (API 26–35).

## Highlights
- **Prominent Contact Picture Header**: Displays the picture you set for any contact right at the top of the Contact Detail screen (tap to pick or change from Gallery; saved locally and synced to Android Contacts) and on the full-screen incoming/ongoing call screen.
- **100% OPPO ColorOS Dark UI**:
  - **Calls**: Pure `#000000` AMOLED layout, VoLTE & HD badges, directional icons, circled `i` info buttons, slate-blue dialpad FAB, and T9 dialpad with DTMF tones and speed dial (keys 2–9).
  - **Contacts**: Search bar, `My profile` & `My groups`, Favorites (`★`), A–Z grouped list, interactive right-side A–Z fast-scroll index rail, and `+` FAB.
  - **Contact Detail**: Top contact picture, bold name, green `Call` / `Message` / `Video` buttons, `CALL LOGS` with `View all`, phone numbers with `Recent` pill, `Telegram` & `WhatsApp` quick actions, and `Save location`.
  - **Settings**: Identification of Unknown Numbers, Reject With SMS, Speed dial, Answer/End calls, Incoming call style (`Full screen` / `Banner`), Call recording, Block & filter, Advanced settings, and `SIM info & settings`.
- **Signed Release CI**: Includes `app/release.jks` and `.github/workflows/build.yml` to automatically build a signed, R8-shrunk release APK (<35 MB) and publish it to GitHub Releases.
- **Force Update Screen**: Checks GitHub Releases (`Xcluice/OppoCaller`) and displays a "What's new" changelog card when a newer version is published.
