# Alfaaz

Time-synced lyrics for whatever is playing, on the phone and on Android Auto. It follows Spotify, YouTube
Music or any other active media session. Lyrics come from [LRCLIB](https://lrclib.net).

*Alfaaz* (الفاظ) is Urdu, from the Arabic *alfāẓ*, "words".

**Safety:** do not read lyrics while driving. The lyrics on the car screen are for passengers or a parked car.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="240" alt="Now Playing: the line being sung in large white text over the blurred album art, with the play controls below">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="240" alt="An Urdu song in Nastaliq, the flowing style of Urdu calligraphy">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="240" alt="The interface in Arabic, laid out right to left">
</p>

*Screenshots from a debug build's demo mode, which plays placeholder songs.*

## Install

Alfaaz is not on Google Play: its car card shows lyrics, which Google's rules for car apps don't allow (see
[Safety limits in the car](#safety-limits-in-the-car)). Signed APKs are published on
[GitHub Releases](https://github.com/MZainKh/alfaaz/releases) instead. It needs Android 8 or newer.

### Step by step

1. **Download the APK.** On the phone, open the
   [latest release](https://github.com/MZainKh/alfaaz/releases/latest), scroll to **Assets** and tap
   `alfaaz-<version>.apk` (not *Source code* or the `.sha256` file). If the browser warns that this type of
   file can be harmful, choose **Download anyway**: every APK gets that warning.
2. **Open the file.** Tap the finished download in the notification, or find it in the *Files* or *Downloads* app.
3. **Allow your browser to install apps, once.** If Android says your phone isn't allowed to install unknown
   apps from this source, tap **Settings**, turn on **Allow from this source**, press back and tap **Install**.
   - Samsung: *Auto Blocker* can block this. Turn it off in Settings → Security and privacy → Auto Blocker,
     and turn it back on afterwards.
   - If Play Protect shows a warning about an app it hasn't seen before, choose **More details → Install
     anyway**.
4. **Open Alfaaz** and tap **Open settings**. Switch **Alfaaz** on in the notification access list and confirm.
   Android only shows other apps' media sessions to apps with this access; Alfaaz never reads your
   notifications. If taps on Alfaaz's Settings screen do nothing, pause any screen filter or blue-light app
   (such as Twilight): Alfaaz ignores taps there while another app draws over it, mostly on Android 8 to 11.
5. **If the switch is greyed out or says *Restricted setting*** (Android 13 or newer, for apps installed from a
   file): go to Settings → Apps → Alfaaz, tap ⋮ at the top right, choose **Allow restricted settings**, and
   repeat step 4. The ⋮ entry appears only after you have tried the switch once.
6. **Play a song** in Spotify, YouTube Music or any other player, then open Alfaaz. The lyrics follow the song.
7. **For the car (optional):** in Android Auto's settings, tap **Version and permission info** 10 times, then in
   the ⋮ menu open **Developer settings** and turn on **Unknown sources**. Android Auto lists apps not installed
   from Google Play only with this on, and may turn it off again after its own updates. Then follow
   [Lyrics in the car](#lyrics-in-the-car).

If Android says **App not installed**, an app with the same name but a different signature is already there:
uninstall it and try again. **There was a problem parsing the package** means the download is incomplete, so
download it again.

### Updates

Android installs a new release over the old one and keeps your settings; repeat steps 1 to 3. To be told about
new releases, use [Obtainium](https://github.com/ImranR98/Obtainium) instead: install Obtainium, tap
[add Alfaaz](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MZainKh/alfaaz)
(or paste `https://github.com/MZainKh/alfaaz` into **Add app**), then tap **Install**. Pre-releases (tags ending
`-rc.1`) are skipped unless you ask for them.

### From a computer

With USB debugging on and the phone connected, after downloading the APK:

```bash
adb install alfaaz-<version>.apk
```

### Check the download (optional)

The APK's signing certificate has this SHA-256:

```text
BA:F4:4D:68:CE:FE:3A:40:18:23:3B:9C:40:6B:50:1A:BF:45:47:79:B3:B8:8F:2A:D7:DB:1D:C2:2C:30:6D:DC
```

On the phone, the [AppVerifier](https://github.com/soupslurpr/AppVerifier) app shows it before you install. On
a computer, compare the checksum file and read the certificate, then confirm that this repository's release
workflow built the APK from the tagged source:

```bash
sha256sum -c alfaaz-<version>.apk.sha256
apksigner verify --print-certs alfaaz-<version>.apk
gh attestation verify alfaaz-<version>.apk -R MZainKh/alfaaz
```

Registration with Google's [developer verification](https://developer.android.com/developer-verification) is
in progress. Google checks it on certified phones in Brazil, Indonesia, Singapore and Thailand since
September 2026, and everywhere from 2027. Until Alfaaz is registered, phones there install it only over
`adb install` or through Android's slower "advanced flow" for apps from unverified developers. Elsewhere it
installs normally. Registration covers releases already published, so nothing needs reinstalling.

## What it does

- Detects the current track and follows play, pause and seek without polling.
- Fetches synced lyrics, falls back to plain lyrics, and caches both. "Not found" is retried after a day.
- When a lookup fails, **Try again** asks once more. When no lyrics are found, or they belong to another song,
  **Search lyrics** (also in the ⋮ menu) searches LRCLIB with words you can edit. The result you pick stays
  with that song, marked "Picked by you": **Refresh** fetches the same LRCLIB entry again for any fixes, and only
  another pick changes it.
- Shows the album art, artist and album the player reports, and controls the player: previous, play or
  pause, next.
- Phone: large lyrics over the blurred album art, as in a music player's lyrics view.
  - The screen takes its colours from the album art. While music plays, the blurred art drifts slowly
    (a minute per cycle); it stands still when paused, in the background, or with "Remove animations" on.
  - Material 3 Expressive controls: the play button turns from round to square while playing, the
    progress bar waves gently while music plays, and a shape-morphing indicator shows while lyrics load.
  - Optional Nastaliq for Urdu songs (Settings): the flowing style of Urdu calligraphy, in the bundled
    [Noto Nastaliq Urdu](https://github.com/notofonts/nastaliq) font (SIL Open Font License 1.1). Each song
    is checked for Urdu's own letters, so Arabic and Persian songs, and English lines, keep their usual font.
  - Interface in English, Urdu and Arabic, laid out right to left for Urdu and Arabic; the car card's
    texts follow too. Android 13 or newer can pick the app's language separately (Settings → Language);
    older versions follow the phone's language.
  - Settings slides in from the side. On Android 14 or newer a back swipe previews the way back: Settings
    shrinks and follows the finger with Now Playing beneath; letting go returns, and a cancelled swipe
    springs back.
  - The current line is sharp near the top; the others dim with distance, and blur on Android 12 or newer.
    Each line starts from its own reading side. Dots fill during long pauses in the singing.
  - Tap a line to jump there (when the player allows seeking).
  - While synced lyrics play, the controls fade after a few seconds; tap to bring them back. They stay when
    playback is paused, when the lyrics are not synced and with TalkBack on.
  - With TalkBack, the current line is announced as such, long pauses are named, and the progress bar can be
    moved like a slider.
  - A per-song timing offset and a refresh are at hand. Turned sideways, or on a tablet, the cover and
    controls sit beside the lyrics.
- Car: lyrics on Android Auto's media card, beside the map or in its full *Now playing* view. The line being
  sung is drawn large over the middle of the album art, with the next one smaller and fainter below it, and
  repeated in the card's bright text with the song and artist underneath. The buttons control the real player.
  See [Lyrics in the car](#lyrics-in-the-car) and [Safety limits in the car](#safety-limits-in-the-car).

## Lyrics in the car

1. Install a release as in [Install](#install), including **Unknown sources** in Android Auto (step 7).
2. On the phone, open Alfaaz's **Settings** and turn on **Lyrics on media card** (off by default). A
   reminder that the car screen is for passengers appears each time you turn it on.
3. Start a song in Spotify or YouTube Music.
4. On the car screen, pick **Alfaaz** from the music apps.

Alfaaz publishes its own media session that mirrors the player. It plays no sound, takes no audio focus and
passes play, pause, skip and seek on to the real player. To switch between the card beside the map and the
full view, use Android Auto's own buttons. With the setting off, Alfaaz is not listed in the car.

Android Auto decides where the card's texts go, so Alfaaz draws the lyrics onto the album art, with a soft
dark fade behind them. Without synced lyrics the art stays clean and the card's text says why.

Android Auto sometimes shows the player's own card instead of Alfaaz's, especially after reconnecting. It
happened with YouTube Music, and picking Alfaaz again did not bring its card back. What worked each time in
the simulator was to reconnect the car and open Alfaaz before starting any music. That did not help once the
player had resumed by itself.

## Safety limits in the car

Google's quality guidelines for car media apps allow only a still album image (rule IU-1), no automatically
scrolling text (ST-1) and no animation (SA-1). Spotify and Apple keep lyrics off the driver's screen. Alfaaz's
card goes against IU-1 by design, so it is meant for passengers, and Alfaaz is published outside Google Play,
whose review would reject it. The card stays off until you turn it on, with a reminder each time.

Within that, the card follows Google's guidance for text in the car:

- At most three lines at once: the line being sung takes up to two, the next line one. A line that needs
  three is shown alone; a longer one ends in "…" (about 45 characters fit).
- Text no smaller than 30 px on the card's 512 px picture. The line being sung measures about 18:1 contrast
  and the next line about 7:1 in the full view; Google asks for at least 4.5:1.
- The card changes at most once every 2 seconds, so fast songs skip lines instead of flickering.
- Alfaaz draws no animation: each change is a new still picture, which Android Auto may fade in.

Beside the map Android Auto dims the album art to about a quarter, which no app can change, so the middle
lyrics measure only about 2.3:1 there. The bright title line below them is not dimmed.

## Permissions and privacy

| Permission | Why |
|---|---|
| Internet | Query LRCLIB. |
| Notification access (granted in system settings) | The only way Android lets an app see other apps' media sessions. Notifications are never read. |

With **Lyrics on media card** on, Alfaaz also runs a media browser service that other apps can see. It
answers only Android Auto and refuses everyone else.

For each new song the app sends the title, artist, album and length to `lrclib.net`, identifying itself by
app name and version. Lyrics for the 1,000 most recently fetched songs are cached on the phone, and songs
whose lyrics you picked are the last to go. Timing
adjustments are kept separately, for the 1,000 songs you adjusted most recently, so one outlasts its song's
cached lyrics. **Settings → Clear saved lyrics** deletes both. Neither is included in backups or
phone-to-phone transfers. There are no accounts and no analytics.

A search you type in **Search lyrics** is sent to `lrclib.net` as you typed it. Refreshing a song whose lyrics
you picked sends only the number of that LRCLIB entry.

Album art comes from the player. When the player offers only a web link to the image, the app downloads it
from that link, which is the player's own image server. The app also asks Android to see which installed
apps are media players, only to show the player's name and icon.

## Requirements

- macOS or Linux, JDK 17
- Android SDK: `platforms;android-37.1`, `build-tools;36.0.0`
- Android 8.0 (API 26) or newer phone; Android Auto for the car

## Build

On macOS with Homebrew:

```bash
brew install openjdk@17
brew install --cask android-commandlinetools android-platform-tools
```

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
sdkmanager --sdk_root="$ANDROID_HOME" --licenses
sdkmanager --sdk_root="$ANDROID_HOME" "platforms;android-37.1" "build-tools;36.0.0"
```

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Keep the project outside folders synced by iCloud Drive or similar services. They create copies such as
`Foo 2.class` in the build output, which breaks the build.

## Checks

Every pull request runs one GitHub check, `checks`: unit tests with two evals, lint, a debug build and the
shrunk (R8) release build. Changes reach `main` only through a pull request that passes it.

- **Lyrics matching.** About 45 titles, written the way players report them, are looked up against saved
  LRCLIB replies. Some are adverts, vlogs or long loops that should find nothing, so lyrics of the wrong song
  are counted too. Each outcome must match `app/src/test/resources/lyrics-eval/baseline.txt`. When a
  change in outcome is intended, replace that file with the text the failure prints. The saved replies hold
  titles, artists, albums and lengths, never lyrics.
- **Car card legibility.** The car card is drawn for sample covers and invented lines with Android's own
  graphics (Robolectric), and its contrast, text placement, right-to-left reading and glyphs are checked.
  The first run downloads Android runtime files of several hundred megabytes.
- **Live report.** Once a week GitHub asks the real LRCLIB for the same songs and reports the hit rate. It
  never blocks a change.

Two security scans also run on every pull request and on `main`: CodeQL looks for security problems in the
code, and zizmor audits the GitHub workflows. OpenSSF Scorecard rates the repository's security practices
each week and after every change to `main`. None of them blocks a merge; only `checks` does.

The tests run on JDK 17. To refresh the saved replies:

```bash
./gradlew testDebugUnitTest -PlyricsEval=record
```

`record` fetches only requests that have no saved reply, `record-all` fetches every reply again, and `live`
only reports, to `app/build/reports/lyrics-eval/`.

## Run your own build on a phone

Debug builds install as a separate app, *Alfaaz dev* (`io.github.mzainkh.alfaaz.debug`), beside the published
one; turn the car card on in only one of them.

1. Turn on USB debugging and connect the phone. On Samsung, turn off Auto Blocker if it blocks this.
2. Install:

   ```bash
   ./gradlew installDebug
   ```

3. Open Alfaaz. It starts on **Settings** until it has notification access: tap **Open settings** and allow
   it. If Android 13 or newer blocks the
   switch, open the app's *App info*, tap ⋮, choose **Allow restricted settings** and try again.

   If it stays blocked, grant the same access to your own development install from the computer (use
   `disallow_listener` to revoke it):

   ```bash
   adb shell cmd notification allow_listener io.github.mzainkh.alfaaz.debug/io.github.mzainkh.alfaaz.media.MediaSessionListenerService
   ```

4. Play a song.

## Test in the car simulator (Desktop Head Unit)

1. Install the head unit simulator:

   ```bash
   sdkmanager --sdk_root="$ANDROID_HOME" "extras;google;auto"
   ```

2. On the phone, open Android Auto settings and tap **Version and permission info** 10 times. In the ⋮ menu
   choose **Start head unit server**.
3. Connect over USB and run:

   ```bash
   adb forward tcp:5277 tcp:5277
   "$ANDROID_HOME/extras/google/auto/desktop-head-unit"
   ```

4. Turn on **Unknown sources** in Android Auto's developer settings, then follow
   [Lyrics in the car](#lyrics-in-the-car).

Useful head unit console commands: `restrict all` (simulate driving), `restrict none`, `night`, `day`.

Debug builds have a *Demo mode* switch under **Settings** (the gear icon): a pretend player with placeholder
songs and album art whose buttons work, no real player needed. `adb logcat -s Alfaaz` shows when Android Auto
connects to the card.

## Sign a release build yourself

Published releases are signed by the [release workflow](.github/workflows/release.yml). To sign a build with
your own key:

1. Create a keystore outside the repository:

   ```bash
   keytool -genkeypair -v -keystore "$HOME/alfaaz-own.jks" -alias alfaaz -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Create `keystore.properties` in the project root (it is gitignored):

   ```properties
   storeFile=/absolute/path/to/alfaaz-own.jks
   storePassword=
   keyAlias=alfaaz
   keyPassword=
   ```

3. Build `app/build/outputs/apk/release/app-release.apk`:

   ```bash
   ./gradlew assembleRelease
   ```

A build signed with another key can't update the published app; uninstall that first.

## Limitations

- Android Auto may show the real player's card instead of Alfaaz's; see [Lyrics in the car](#lyrics-in-the-car)
  for what helped.
- The card has been tried in the head unit simulator with YouTube Music. It has not been tried with Spotify
  or in a real car.
- Android Auto offers apps no lyrics slot beside the map. Using the media card this way is not documented by
  Google and may stop working.
- Android Auto lists one entry per app, so Alfaaz has no separate full-screen car app.
- The middle lyrics are part of a picture. Their size follows the card's artwork, and beside the map they
  look grey because Android Auto dims it. The line at the bottom stays bright. In the full view the current
  line shows twice.
- Apps that log listening history may record lyric lines as song names.
- Album art is whatever the player provides; Spotify's is sometimes low resolution.
- The card goes against Google's car quality guidelines (see [Safety limits in the car](#safety-limits-in-the-car)),
  and it is not a real music player. Expect a public car release to be rejected.
- Spotify ads and podcast episodes are skipped. Other players' ads may not be: a YouTube ad was seen
  keeping the video's title, so lyrics ran during it.
- The YouTube app without Premium stops playing when another app comes to the front, so opening Alfaaz
  stops the song. On a Galaxy A07 it kept playing with Alfaaz in split screen or a pop-up window.
- Lyrics are community-contributed and may be missing or mistimed.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to propose a change, and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
for how the code fits together. To report a song with missing or wrong lyrics, or to tell us how Alfaaz worked on
your phone or in a car, pick a form under [New issue](https://github.com/MZainKh/alfaaz/issues/new/choose). Plans
for the next releases are in the [roadmap](https://github.com/MZainKh/alfaaz/discussions/42).

## License

[Apache-2.0](LICENSE)
