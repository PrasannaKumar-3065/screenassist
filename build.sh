#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${ANDROID_JAR:-}" ]]; then
  echo "Set ANDROID_JAR to the Android SDK platform android.jar (API 34)." >&2
  exit 1
fi
if [[ ! -f "$ANDROID_JAR" ]]; then
  echo "ANDROID_JAR does not point to a file: $ANDROID_JAR" >&2
  exit 1
fi

rm -rf obj
mkdir -p obj
javac -nowarn -source 8 -target 8 -cp "$ANDROID_JAR" -d obj src/p/*.java
dalvik-exchange --dex --min-sdk-version=30 --output=classes.dex obj
aapt package -f -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -F u.apk
zip -q u.apk classes.dex
zipalign -f 4 u.apk al.apk
if [[ ! -f k.jks ]]; then
  keytool -genkeypair -keystore k.jks -storepass android -alias k -keyalg RSA -validity 9999 -dname CN=dev
fi
apksigner sign --ks k.jks --ks-pass pass:android --out ScreenAgent.apk al.apk
