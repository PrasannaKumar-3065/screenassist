# ScreenAgent

ScreenAgent is a native Android accessibility assistant written in Java. It provides an on-screen assistant, voice interaction, document upload, and Gemini-powered chat and actions.

## Requirements

- Android SDK platform JAR for the compile target (Android API 34)
- Java Development Kit with `javac` and `keytool`
- Android build tools providing `aapt`, `zipalign`, and `apksigner`
- `dalvik-exchange` available on `PATH`
- Bash to run `build.sh`

## Build

Set `ANDROID_JAR` to the full path of your Android SDK platform JAR, then run:

```sh
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar" ./build.sh
```

The script writes intermediate APKs and `ScreenAgent.apk` in the project root. It creates a local `k.jks` signing key if one does not exist. Build outputs and signing keys are excluded by `.gitignore`; keep private signing keys out of source control. The built-in signing setup is for local development and should not be used to publish a production app.

## Setup on device

Install the generated APK, open ScreenAgent, and enter a Gemini API key in **Settings**. Enable the ScreenAgent accessibility service in Android settings to use on-screen actions. Microphone permission is requested when voice features are used.

The API key is stored in the app's private preferences on the device. Do not put API keys in source files or commit them.

## Project layout

```text
AndroidManifest.xml   App manifest
build.sh              Local Android build script
res/xml/a.xml         Accessibility service configuration
src/p/                Java application source
```

## Git setup

Initialize the repository with `git init`, review `git status`, then add and commit the source. Add a remote with `git remote add origin <repository-url>` before pushing. No remote is configured by this project.
