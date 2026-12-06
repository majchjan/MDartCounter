<img src="docs/icon.png" alt="MDartCounter icon" width="96" align="right">

# 🎯 MDartCounter

**A free darts scoreboard that gives your old Android tablet a second life.**

Hang an old tablet next to your dartboard and keep score by tapping the board on the screen.
MDartCounter runs on **Android 4.0 and newer**, is tiny (about 40 KB) and needs no internet
connection, no account and no permissions.

<!-- Add a screenshot: adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png docs/screenshot.png -->
![MDartCounter screenshot](docs/screenshot.png)

## ✨ Features

- **Tap to score**: an on-screen dartboard with extra large bull, 25, double and treble
  fields. Hold your finger down to see which field you are on, then lift it to save the dart.
- **X01 games**: 101, 201, 301, 401, 501 or 701, with double out or any finish.
- **Legs and sets**: play first to 1–9 legs, or a set match up to 5 sets.
- **Player profiles**: create players once and pick two of them before each game.
- **Automatic player change**: 2 seconds after the third dart or a bust, or straight away
  when the next player taps the board.
- **Checkout hints**: e.g. `170 → T20 T20 Bull`.
- **Statistics**:
  - 3-dart average for the current leg and the whole match. The official average counts
    every dart; a second average leaves out the finish (turns started below 60).
  - Checkout percentage on doubles.
  - The last turn dart by dart, e.g. `20, T1, Bull (73)`, and a turn-by-turn history of the leg.
- **Unlimited undo**, even across legs.
- **Your game is saved** automatically and survives closing the app.
- **Wall-friendly**: the screen stays on while the app is open.
- **Official throw order**: the starting player alternates every leg, and each set is
  started by the player who did not start the previous one.
- **English and Polish**: tap the flag in the top bar to switch.

## 📥 Installation

1. Download the `.apk` file from the [latest release](../../releases/latest).
2. On the tablet, allow installing apps from outside the store:
   - **Android 4.0 – 7.x**: *Settings → Security → Unknown sources*.
   - **Android 8+**: you will be asked to allow your browser or file manager the first
     time you open an APK.
3. Open the downloaded file and tap **Install**.

Moving from an older version? Just install the new APK over the old one.

## 🎮 How to play

1. Tap **New game**, add players with **+ New player** and pick two of them.
   The first player picked throws first, and the starting player alternates every leg.
2. Choose the starting score, finish rule, sets and legs, then tap **Start**.
3. For every dart, tap the field it hit. Use **Miss (0)** for a dart that missed the board.
4. Tapped the wrong field? Use **Undo**.
5. After three darts the next player is up automatically.

To rename or delete a player, long-press them in the **New game** window.

## 💡 Tips for a wall-mounted tablet

- Enable *Settings → Developer options → Stay awake* so the screen never turns off
  while the tablet is charging.
- The layout is designed for landscape tablets (e.g. 1280×800) and scales to other screens.
- On Android 4.0 tablets the system bar cannot be hidden, so the app only dims it.

## 🛠️ Building from source

No Android Studio or Gradle needed: a JDK and the Android SDK command-line tools are enough.

**Requirements**

- JDK 17 or newer and `zip`
- [Android SDK command-line tools](https://developer.android.com/studio#command-line-tools-only)
  with these packages:
  ```bash
  sdkmanager "platform-tools" "build-tools;35.0.0" "platforms;android-35"
  ```
- These environment variables:
  ```bash
  export ANDROID_HOME=$HOME/Android/Sdk
  export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools
  ```

**Build, test, install**

```bash
scripts/test.sh          # game logic tests on your PC (JDK only)
scripts/build.sh         # -> build/MDartCounter.apk
scripts/install.sh       # install on a USB-connected device and start it
scripts/install.sh log   # same, plus the app's log
```

`install.sh` needs *Developer options → USB debugging* enabled on the device
(on Android 4.2+ you unlock Developer options by tapping *Build number* seven times).
You don't need it at all if you prefer to copy `build/MDartCounter.apk` to the tablet
(USB cable, SD card, download…) and install it from a file manager.

**Windows**

The scripts are written for Linux and macOS. On Windows, use
[WSL](https://learn.microsoft.com/windows/wsl/install) (Ubuntu) and follow the steps above
inside it. If USB access from WSL is a problem, build in WSL and then install the APK with
the Windows `adb.exe`, or copy the file to the tablet.

**Signing**

By default `build.sh` signs the APK with a debug key that it creates in `keystore/`
(ignored by git). To publish a release, sign it with your own key:

```bash
keytool -genkeypair -keystore ~/keys/mdart-release.jks -alias mdart \
        -keyalg RSA -keysize 2048 -validity 10000
KEYSTORE=~/keys/mdart-release.jks KEY_ALIAS=mdart KS_PASS=... scripts/build.sh
```

Keep the release key safe: an update installs over an existing app only when it is
signed with the same key.

Other SDK versions can be used via `BUILD_TOOLS_VERSION=34.0.0 PLATFORM=android-34 scripts/build.sh`.

**Releasing**

Releases are automatic. To publish a new version, bump both values in
`AndroidManifest.xml` and push to `main`:

```xml
android:versionCode="3"         <!-- +1 for every release -->
android:versionName="1.1.0"     <!-- becomes the tag v1.1.0 -->
```

GitHub Actions then runs the tests, builds the APK signed with the release key and
publishes it as `MDartCounter-v1.1.0.apk` on the Releases page. Pushes that don't change
`versionName` don't create a release. The release key is stored in repository secrets;
see the top of [.github/workflows/release.yml](.github/workflows/release.yml).

### Project structure

```
AndroidManifest.xml         minSdk 14, landscape, fullscreen
res/values/strings.xml      app name
src/pl/mdart/
  MainActivity.java         main screen (UI built in code)
  DartboardView.java        dartboard drawing and hit detection
  Game.java                 match logic (plain Java, unit tested)
  Checkout.java             checkout suggestions (plain Java, unit tested)
  NewGameDialog.java        "New game" window: players and rules
  PlayerStore.java          player list stored on the device
  I18n.java                 English / Polish texts
  FlagView.java             language switch button (flags drawn in code)
  Ui.java                   colours, fonts, scaling
res/drawable-*/ic_launcher.png   app icon (generated)
test/pl/mdart/GameTest.java logic tests
scripts/
  build.sh                  build and sign the APK
  install.sh                install on a USB-connected device
  test.sh                   run the logic tests
.github/workflows/release.yml   automatic releases
```

To add or change a translation, look for `t("English", "Polski")` calls in the code.

## 🤝 Contributing

Bug reports and ideas are welcome in [Issues](../../issues). Pull requests too: please
run `scripts/test.sh` before sending one.

## 📄 License

MDartCounter is free software, released under the
[GNU General Public License v3.0](LICENSE). You may use, study, share and modify it;
if you distribute a modified version, it must stay under the same license
and come with its source code.
