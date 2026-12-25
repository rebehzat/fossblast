# FOSSBlast

An offline Android puzzle with two endless modes. Fit three pieces at a time onto an 8 × 8 board. There is no clock, level cap or move limit.

**New in 1.8** — Hyper adds a shorter placement sound, layered chords for line clears and a new electro-house loop. Classic keeps its original sounds.

The six-stripe Pride flag passes in front of the entire game in 600 ms. In Hyper, clear two or more lines in one move, or clear a line at combo ×3 or higher, to see it. A grace move without a clear won’t trigger it.

Hyper also has a four-bar electro-house beat, moving rainbow accents, touch feedback and a single soft bloom along each cleared line. Play at your own pace. The beat has no effect on scoring, piece selection, placement timing or combos.

Tap **Hyper** to play with all 36 shapes and board-aware trays. In both modes, only full rows and columns clear. A filled 2 × 2 square stays on the board unless its tiles belong to a full line.

Classic is the default. Switch in the header, on Pause or on the end screen. Each mode keeps its own board, tray, streak and best score. Classic keeps its original rules, deal sequence and sounds.

Switching apps mid-drag now returns the piece to the tray. When you come back, start a new drag immediately. An explicit pause stays paused. Back cancels a drag or selection before opening the pause menu.

## Play

- Drag a piece from the tray. It floats above your finger. White edges show a legal drop, and any lines that would clear light up. Lift to place. Let go outside the board to cancel.
- You can also tap a piece and tap a marked dot. The dot locates the **top left of the shape’s bounding box**. For a T or an L that corner can be empty. In Hyper, a gold star marks a position that clears one or more lines. Tap the piece again to deselect it.
- Pieces keep their orientation. Use them in any order. A dimmed piece has no space yet. Clearing a line can make room for it.
- Every full row and column clears in the same move. An intersection counts toward both lines and disappears once. Tiles stay put after a clear.
- After the third piece, play continues with three fresh pieces. A run ends only if **none of the offered, unused pieces fits anywhere** after all clears and any new deal.

### Scoring

Each tile placed earns 1 point in both modes. The streak multiplies the clear bonus only.

| | Classic | Hyper |
| --- | --- | --- |
| Tray | Shuffled bag | Board-aware selection |
| Bonus before streak multiplier | 10 × lines² | 10 × lines² |
| Streak resets after | One move without a clear | Two consecutive moves without a clear |

The first clearing move starts the streak at 1. Each further clearing move adds 1 until the streak resets. A single tile completing both a row and a column scores 41 points on a first clear. In Hyper, the first move without a line uses a grace move. A line on the next move continues the combo. There is no time limit.

### Settings and saves

The question mark opens the rules. Pause lets you resume, restart the current board with confirmation, or adjust the following settings.

- **Sound** is the master switch for both modes. Turning it off mutes all game audio and preserves the mix you chose.
- **Music** controls the Hyper beat. **SFX** controls Hyper placement sounds, combo chords and clear flourishes. Both start enabled. To hear only the effects, leave Sound and SFX on and turn Music off. Classic always uses its original cues with no backing track.
- **Haptics** uses Android's system preference. Hyper gives feedback on pickup, the first valid snap, placement, a rejected drop and a line clear. A fast pickup can skip the snap tick. Moving around the board never repeats it.
- **Calm effects** keeps the static colors, legal move hints and score feedback. It stops the Pride sweep, moving rim, light ribbons, beat animation, trails and bursts. Disabling Android animators also suppresses motion.

The flag makes one downward pass across the app, clear of Android’s system bars and display cutouts. From top to bottom the stripes are red, orange, yellow, green, blue and violet. The solid colors span 30% of the available height, with a soft edge extending another 5% on each side. The flag briefly covers pieces, grid lines, controls and text. Taps and drags work as usual under it. The game paints the stripes on its own canvas and requests no overlay permission. Clears during the pass score normally without restarting it or queuing another pass. As soon as it ends, the next qualifying clear can start a new one. Pausing, switching modes or losing focus cancels it. Classic has no sweep.

Hyper requests audio focus while playing music. The loop pauses on a focus interruption, when another app comes forward or when a menu opens. A temporary interruption can resume on focus gain. After a permanent loss, resume play from Pause to request focus again. The loop is generated locally at 120 BPM with layered drums, syncopated bass, soft chord stabs and a sparse melodic motif. A quiet backing track leaves room for the four-chord combo progression.

The game saves after each move and settings change, including the partially used hand and future draw position. Restart keeps your best and preferences. Android app data removal or uninstalling erases both saves.

**Upgrading an existing install** requires the original application ID and signing key. Version 1.8 keeps both save formats from 1.2 through 1.7 and retains the mixer settings. The animation is temporary and does not enter the save. Classic also reads 1.0 and 1.1 saves unchanged. For a Hyper game from 1.1, the app reconstructs all three slots from the saved seed, old draw index and original small-piece shuffle. It retains used slots, colors, board, score, best and any active combo. Earlier square bonuses stay in the score. The counter now shows lines only. The new save stores all three shape IDs, so switching, pausing and relaunching cannot reroll the current tray. Only the next refill uses the new dealer. The public build uses the application ID below. A separately packaged installation with a different ID keeps separate app data.

Controls have English accessibility labels. Select a tray piece to expose legal positions as individual buttons with row, column and line counts. With no selection, the board describes the occupied columns by row. Tile colors are decorative. Motion effects honor Android's disabled animator setting. Haptics use the system feedback preference.

## Deals and privacy

Each run starts with a locally generated seed. Classic shuffles a bag of all 36 fixed shapes with Fisher–Yates, independent of the board.

Hyper runs the following steps only when it needs a fresh tray.

1. Shuffle all 36 shapes using the seed and draw position. Take the first twelve as four candidate trays of three.
2. Give each piece that fits 12 points plus one for each legal position, capped at five extra points. An available immediate line clear adds 16 to the tray.
3. Try the six play orders, taking the first clearing position for each piece when possible, otherwise the first legal position. Finding a way to place all three adds 25 points. This quick check can miss a solution.
4. Deal the highest-ranked tray, breaking ties in shuffled order. Stop after these four candidates, even when none fits. Only the actual tray and board determine game over.

These ranking points never affect the player's score. The dealer uses no information about time, previous sessions, player behavior or score. Colors are cosmetic.

All state lives in private Android SharedPreferences. The manifest requests **zero permissions**, disables platform backup and declares one launcher activity. There are no ads, trackers, accounts, purchases, servers, notification prompts or external game services.

## Android compatibility

FOSSBlast 1.8 is distributed here as source code under the MIT license. The app ID is `io.github.rebehzat.fossblast`. It targets Android 15 (API 35) and requires Android 8.0 (API 26) or newer. The build produces a standalone APK with no native libraries or secondary downloads. It runs on ARM64 devices and x86_64 emulators.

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

With those tools present the build runs offline. It synthesizes thirteen WAV cues and an eight-second PCM loop, links the resources with AAPT2, compiles Java 8 source with JDK 17, converts classes to DEX with D8, aligns the archive, signs it and verifies it. The output is `build/FOSSBlast.apk`. Rebuilds reuse `build/local-test.p12` in the same working directory. The build generates a local test key and a random development password under `build/`. Keep both private. These are for local testing only.

## Install your build

Connect an authorized Android device or start an emulator, then run the following from the repository root.

```sh
adb install -r build/FOSSBlast.apk
```

Open **FOSSBlast** from the launcher. Android requires the same signing key to update an existing installation. A clean checkout generates a different key. Uninstalling an existing copy removes its saved game and best score.

## Verification

`./build.sh test` checks shape geometry, connectivity, shuffled bag fairness, a fixed draw sequence, edge and collision handling, simultaneous clears, streak scoring, restart, save corruption and game over. It also plays 500 seeded runs against an independent rules implementation, restoring state after each placement. A separate 332-move regression run checks continuation through ten shuffled bags. The tests also restore 1.0 Classic and 1.1 Hyper fixtures, check ongoing trays and verify that squares stay. A second simulation covers 500 seeds per mode. It samples 900 positions reached at tray boundaries, 300 each with fewer than 20, 20–31 and at least 32 occupied cells. On each board it compares the ranked deal with the first unranked candidate. An independent exhaustive search checks whether all three pieces can be placed in any order. The test reports legal moves, clear opportunities, playable trays, blocked trays and large shapes. PrideSweepTest checks the exact trigger thresholds, one downward traversal at 101 screen positions, cancellation, ignored overlapping clears and immediate eligibility at 600 ms.

To run the on-device regression suite, first build the main APK. Use a disposable running Android SDK emulator (ranchu or goldfish). **The device test replaces the game's local preferences on that emulator.** The instrumented checks are packaged separately and are absent from the game.

```sh
adb devices
ANDROID_SERIAL=emulator-5554 ./scripts/device-test.sh
```

Replace the example serial with your emulator’s. Keep it unlocked. The suite sends touch events through the game view and checks cancellation, multiple fingers, focus loss, Back, clears, refills, mode switching, settings, restart and game over. It opens Android Home while a drag is active in each mode, brings the game back and checks that the first new drag places exactly once. It checks the advancing audio playback head, master mute, independent Music and SFX controls, simulated audio focus loss and gain, pause, Home and release on destruction. It also checks the single-rise, single-decay bloom and Calm setting. It then force-stops the app and compares both saves and preferences in a fresh process. Emulator checks cannot measure speaker quality or physical haptics.

The last two passes temporarily set the emulator’s animator duration scale to 1 and 0, then restore its previous value. They use the same two-line clear in Classic, Hyper, Calm and system reduced motion. The tests check the 600 ms cutoff and render the game view on Android at fixed timestamps. They check all six opaque colors over the header, pressed controls, score, board and tray. They also check both soft edges, unchanged system bar areas, a tap on a covered square and cancellation on pause. The Home test also checks that leaving the app cancels a moving flag. Look in `build/sweep/` for the PNG frames. They show the renderer at selected instants and do not measure display refresh or real-time performance.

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
| `Pieces.java`, `HyperDealer.java` | Shape geometry, seeded draw order, 1.1 mapping and bounded Hyper tray selection |
| `GameActivity.java`, `GameView.java` | Lifecycle, touch, accessible actions, layout, menus and animation |
| `PrideSweep.java` | Hyper clear threshold, travel and overlap prevention |
| `Studio.java`, `res/` | Canvas artwork, adaptive launcher icon and theme |
| `Chimes.java`, `scripts/tones.py` | SoundPool playback and original cue synthesis |
| `Beat.java`, `scripts/beat.py` | Audio focus, sample clock and synthesized looping rhythm |
| `test/`, `integration/` | JVM tests and Android instrumentation |

Run `python3 scripts/test_tones.py` to verify all 13 audio resources independently of the Android SDK. Hyper's refreshed placement cue is under 160 ms, with warmer layered clear sounds and a longer cascade flourish. Classic cues remain unchanged. The new Hyper beat retains the 8-second loop, 120 BPM clock and D-major progression. Run `python3 scripts/test_beat.py` to check its format, levels, seam and repeatability.

See [ASSETS.md](ASSETS.md) for authorship and [LICENSE](LICENSE) for the MIT license.
