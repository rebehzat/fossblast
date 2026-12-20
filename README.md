# FOSSBlast

An offline Android puzzle with two endless modes. Fit three pieces at a time onto an 8 × 8 board. There is no clock, level cap or move limit.

**New in 1.1** — Tap **Hyper** in the header to try smaller pieces, rainbow bursts and 2 × 2 clears. Tap **Classic** to return to the original rules. You can also switch from Pause or the end screen. Each mode keeps its own board, hand, streak and best score. Classic is the default and reads existing 1.0 saves.

Switching apps mid-drag now returns the piece to the tray. When you come back, start a new drag immediately. An explicit pause stays paused. Back cancels a drag or selection before opening the pause menu.

## Play

- Drag a piece from the tray. It floats above your finger. White edges show a legal drop, and any groups that would clear light up. Lift to place. Let go outside the board to cancel.
- You can also tap a piece and tap a marked dot. The dot locates the **top left of the shape’s bounding box**. For a T or an L that corner can be empty. Tap the piece again to deselect it.
- Pieces keep their orientation. Use them in any order. A dimmed piece has no space yet. Clearing a line can make room for it.
- Every full row and column clears in the same move. An intersection counts toward both lines and disappears once. Tiles stay put after a clear.
- After the third piece, play continues with three fresh pieces. A run ends only if **none of the offered, unused pieces fits anywhere** after all clears and any new deal.

### Scoring

Each tile placed earns 1 point in both modes. The streak multiplies the clear bonus only.

| | Classic | Hyper |
| --- | --- | --- |
| Clears | Full rows and columns | Full rows, columns and any filled 2 × 2 squares |
| Bonus before streak multiplier | 10 × lines² | 10 × lines² + 5 × squares |
| Streak resets after | One move without a clear | Two consecutive moves without a clear |

The first clearing move starts the streak at 1. Each further clearing move adds 1 until the streak resets. In Classic, a single tile completing both a row and a column scores 41 points on a first clear. In Hyper, completing two adjacent squares in one move adds 10 bonus points before the multiplier. Overlapping squares all count. The game removes their shared tiles once. The Hyper **Clears** counter combines lines and squares.

### Settings and saves

The question mark opens the current rules. Pause lets you resume, restart the current board with confirmation, or toggle sound, haptics and **Calm effects**. These preferences apply to both modes. Calm effects keeps the colors and score feedback while removing animated bursts and movement.

The game saves after each move and settings change, including the partially used hand and future draw position. Restart keeps your best and preferences. Android app data removal or uninstalling erases both saves.

Controls have English accessibility labels. Select a tray piece to expose legal positions as individual buttons with row, column and clear counts. With no selection, the board describes the occupied columns by row. Tile colors are decorative. Motion effects honor Android's disabled animator setting. Haptics use the system feedback preference.

## Deals and privacy

Each run starts with a locally generated seed. Classic uses a Fisher–Yates shuffle of all 36 fixed shapes. Hyper shuffles a 24-piece bag with three singles, six dominoes, six three-tile bars, four small corners, three squares and two four-tile bars. Each new bag derives a fresh sequence from the seed and bag number. Three pieces come off the sequence together. Both the upcoming shapes and their colors are independent of score, free space and previous moves. The deal can leave no legal move. There are no rerolls, forced rescues or difficulty adjustments.

All state lives in private Android SharedPreferences. The manifest requests **zero permissions**, disables platform backup and declares one launcher activity. There are no ads, trackers, accounts, purchases, servers, notification prompts or external game services.

## Android compatibility

FOSSBlast 1.1 is distributed here as source code under the MIT license. The app ID is `io.github.rebehzat.fossblast`. It targets Android 15 (API 35) and requires Android 8.0 (API 26) or newer. The build produces a standalone APK with no native libraries or secondary downloads. It runs on ARM64 devices and x86_64 emulators.

## Build from source

The build uses Git, Bash, JDK 17, Python 3 (standard library), Android SDK Platform 35 and Build Tools 35.0.1 on Linux. No Android Studio, Gradle, NDK, external runtime library or dependency resolution is needed. With Android command-line tools installed, these commands set up the SDK and build the app. Adjust the SDK directory to your installation.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager "platforms;android-35" "build-tools;35.0.1" "platform-tools"
git clone https://github.com/rebehzat/fossblast.git
cd fossblast
./build.sh test
./build.sh
```

With those tools present the build runs offline. It synthesizes five WAV cues, links the resources with AAPT2, compiles Java 8 source with JDK 17, converts classes to DEX with D8, aligns the archive, signs it and verifies it. The output is `build/FOSSBlast.apk`. Rebuilds reuse `build/local-test.p12` in the same working directory. The build generates a local test key and a random development password under `build/`. Keep both private. These are for local testing only.

## Install your build

Connect an authorized Android device or start an emulator, then run the following from the repository root.

```sh
adb install -r build/FOSSBlast.apk
```

Open **FOSSBlast** from the launcher. Android requires the same signing key to update an existing installation. A clean checkout generates a different key. Uninstalling an existing copy removes its saved game and best score.

## Verification

`./build.sh test` checks shape geometry, connectivity, shuffled bag fairness, a fixed draw sequence, edge and collision handling, simultaneous clears, streak scoring, restart, save corruption and game over. It also plays 500 seeded runs against an independent rules implementation, restoring state after each placement. A separate 332-move regression run checks continuation through ten shuffled bags. The tests also load a 1.0 save, verify the next Classic hand, check overlapping Hyper clears and compare both modes over 500 seeds each.

To run the on-device regression suite, first build the main APK. Use a disposable running Android emulator. **The device test replaces the game's local preferences on that emulator.** The instrumented checks are packaged separately and are absent from the game.

```sh
adb devices
ANDROID_SERIAL=emulator-5554 ./scripts/device-test.sh
```

Replace the example serial with your emulator’s. Keep it unlocked. The suite sends touch events through the game view and checks cancellation, multiple fingers, focus loss, Back, clears, refills, mode switching, settings, restart and game over. It opens Android Home while a drag is active in each mode, brings the game back and checks that the first new drag places exactly once. It then force-stops the app and compares both saves in a fresh process.

To inspect the package offline, run the following in the project directory.

```sh
bt="$ANDROID_HOME/build-tools/35.0.1"
"$bt/aapt2" dump permissions build/FOSSBlast.apk
"$bt/aapt2" dump badging build/FOSSBlast.apk
"$bt/apksigner" verify --verbose --print-certs build/FOSSBlast.apk
"$bt/zipalign" -c -P 16 4 build/FOSSBlast.apk
```

## Source map

| Location | Role |
| --- | --- |
| `src/io/github/rebehzat/fossblast/Game.java` | Rules, score, move preview, versioned save and integrity check |
| `Pieces.java` in the same package | Shape geometry and seeded draw order |
| `GameActivity.java`, `GameView.java` | Lifecycle, touch, accessible actions, layout, menus and animation |
| `Studio.java`, `res/` | Canvas artwork, adaptive launcher icon and theme |
| `Chimes.java`, `scripts/tones.py` | SoundPool playback and original synthesis |
| `test/`, `integration/` | JVM tests and Android instrumentation |

See [ASSETS.md](ASSETS.md) for authorship and [LICENSE](LICENSE) for the MIT license.
