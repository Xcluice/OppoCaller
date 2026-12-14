# Xcluice Phone

A custom Android phone app: it takes over as the default dialer, with its own call screen, recents, contacts and settings.

- **Package:** `com.xcluice.phone` &nbsp;·&nbsp; **Version:** 1.8 &nbsp;·&nbsp; **Android:** 8.0+ (API 26), targets Android 14
- **Language:** plain Java and native Android views, no Gradle, no libraries

## What it does

- Default phone app: incoming and outgoing call screen, answer and decline, mute, speaker and hold
- Recents grouped by number, with contacts and favourites
- Search from a button at the top right that swells into the search bar. It ignores accents and number formatting, takes words in any order, understands initials, forgives a typo, and understands words like "missed" or "outgoing". The dialpad matches names and numbers the same way.
- Confirm-before-calling sheet: the tapped contact's photo flies into it
- Contact photos with a WhatsApp-style crop editor: drag, pinch, double-tap to zoom, rotate, reset
- Problem report in Settings, showing why the call screen stopped if calls ever fall back to the system phone

## Build

The release APK is built with Ubuntu's Android packages, not Gradle:

```
sudo apt-get install aapt zipalign apksigner dalvik-exchange android-sdk-platform-23 openjdk-17-jdk-headless
KEYSTORE=/path/to/your.jks KEYPASS=your_password ./build.sh
```

The signed, non-debuggable APK is written to `build/`.

The signing key is **not** in this repo and must never be added to it. Updates only install over an existing copy when they are signed with the same key.

## Releases

Signed APKs are attached to the [Releases](../../releases) page.
