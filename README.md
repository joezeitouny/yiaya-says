# Yiayia Says

An offline English⇄Greek learning app for Android — translation, phrasebook,
alphabet, lessons, drills, and speech-to-text practice. 100% offline: the app
requests no internet permission and collects no data.

- **Developer:** Joe Zeitouny (joezeitouny@gmail.com)
- **Package:** `com.joe.yiayiasays`
- **Privacy policy:** https://joezeitouny.github.io/yiaya-says/

## Build from source

Building needs internet — the Gradle distribution, Maven dependencies, the model
weights, and the whisper.cpp source are all fetched on demand. The app itself
runs fully offline once installed.

### Prerequisites

- **Git**
- **A full JDK (17 or newer; the project is set up with JDK 25).** The Gradle
  build needs `javac`, so a JRE-only install won't work.
- **Android SDK** with platform-tools, build-tools, **Platform 37**
  (`compileSdk`), **NDK 28.2.13676358**, and **CMake 4.4.5** — the app compiles a
  native whisper.cpp speech library. Install through Android Studio's SDK Manager
  or the command-line tools, e.g.
  `sdkmanager "platforms;android-37" "ndk;28.2.13676358" "cmake;4.4.5"`.
- **Python 3** (standard library only — no pip packages) to fetch the model weights.

### Steps

1. **Clone**

   ```bash
   git clone https://github.com/joezeitouny/yiaya-says.git
   cd yiaya-says
   ```

2. **Point the build at your toolchain.** The Android SDK and JDK are vendored
   under `android-sdk/` and `tools/`, but both are gitignored (too large for git),
   so a fresh clone has to use its own:

   - Create `app-src/local.properties` containing `sdk.dir=/path/to/your/android-sdk`
     (or set `ANDROID_HOME` in your environment).
   - `app-src/gradle.properties` ships with `org.gradle.java.home` commented out.
     Either uncomment it and set it to your JDK path, or simply run Gradle with
     `JAVA_HOME` set to a full JDK.

3. **Fetch the native speech source** (whisper.cpp at a pinned commit):

   ```bash
   ml/setup_whisper_cpp.sh
   ```

4. **Fetch the model weights** (~608 MB, not stored in the repo) and lay them out:

   ```bash
   python3 ml/fetch_models.py     # downloads from HuggingFace into models/
   bash    ml/setup_app_assets.sh # copies weights into the app + asset pack
   ```

   The weights ship at install time via **Play Asset Delivery** (the `:models`
   module), which keeps the base APK small.

5. **Build.** Gradle 9.9.4 is downloaded automatically by the wrapper:

   ```bash
   cd app-src
   ./gradlew :app:assembleDebug
   ```

6. **Install on a device (with the models).** The plain debug APK excludes the
   asset-pack weights, so a device install that can actually translate needs the
   asset pack delivered too. Use the bundletool-based script — the same AAB path
   Google Play uses:

   ```bash
   tools/make_device_apks.sh              # build + install to the attached device
   # or: tools/make_device_apks.sh --no-install   # just produce dist/*.apks
   ```

## License

Released under the [MIT License](LICENSE) © 2026 Joe Zeitouny.