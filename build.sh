#!/bin/bash
# Fast release build (non-debuggable, signed).
# Works with pre-installed Android SDK ($ANDROID_HOME) or Ubuntu apt packages (/usr/lib/android-sdk).
# Usage: KEYSTORE=path KEYPASS=password ./build.sh
set -euo pipefail
cd "$(dirname "$0")"

if [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/platforms" ]; then
  PLATFORM_DIR=$(ls -d "$ANDROID_HOME"/platforms/android-* | sort -V | tail -n 1)
  BT_DIR=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)
  JAR="$PLATFORM_DIR/android.jar"
  AAPT="$BT_DIR/aapt"
  D8="$BT_DIR/d8"
  ZIPALIGN="$BT_DIR/zipalign"
  APKSIGNER="$BT_DIR/apksigner"
else
  JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
  AAPT=aapt
  D8=dalvik-exchange
  ZIPALIGN=zipalign
  APKSIGNER=apksigner
fi

VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
OUT="build/XcluicePhone-$VERSION-release.apk"

rm -rf build && mkdir -p build/classes build/gen
"$AAPT" package -f -M AndroidManifest.xml -S res -I "$JAR" -J build/gen -F build/unsigned.apk
javac -encoding UTF-8 -nowarn -Xlint:-options -source 1.8 -target 1.8 -bootclasspath "$JAR" -d build/classes $(find src build/gen -name '*.java')

if [[ "$D8" == *"dalvik-exchange" ]]; then
  "$D8" --dex --min-sdk-version=26 --output=build/classes.dex build/classes
else
  "$D8" --release --min-api 26 --lib "$JAR" --output build $(find build/classes -name '*.class')
fi

(cd build && "$AAPT" add unsigned.apk classes.dex >/dev/null)
"$ZIPALIGN" -f 4 build/unsigned.apk build/aligned.apk
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --out "$OUT" build/aligned.apk
echo "Built: $OUT"
