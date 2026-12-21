# Architecture

How Alfaaz is put together, for anyone about to change it. The [README](../README.md) covers what the app does
and how to build it; [CONTRIBUTING](../CONTRIBUTING.md) covers how a change reaches `main`.

## From the player to the lyrics

Alfaaz plays no sound. It follows another app's media session, works out the current line and shows it in two
places: the phone screen and, when turned on, Android Auto's media card.

```mermaid
flowchart TD
    player["Music player<br/>(Spotify, YouTube Music, ...)"]
    listener["MediaSessionListenerService<br/>picks the session to follow"]
    hub["NowPlayingRepository<br/>track, position, art source"]
    controller["RealLyricsController<br/>one LyricsUiState"]
    lyrics["LyricsRepository"]
    db[("Room database<br/>lyrics cache, offsets")]
    lrclib["LRCLIB"]
    art["ArtworkRepository<br/>image, backdrop, colour"]
    phone["NowPlayingScreen<br/>(phone)"]
    card["LyricsCardService<br/>(Android Auto)"]

    player -->|media session| listener
    listener --> hub
    hub --> controller
    hub --> art
    controller <--> lyrics
    lyrics <--> db
    lyrics <--> lrclib
    controller --> phone
    controller --> card
    art --> phone
    art --> card
    phone -.->|play, pause, skip, seek| hub
    card -.->|play, pause, skip, seek| hub
    hub -.-> listener
    listener -.->|commands| player
```

Solid arrows carry data, dotted arrows carry commands. Both screens also read the playback state straight from
`NowPlayingRepository`; those arrows are left out to keep the picture readable.

- **Notification access** is the only way Android lets an app see other apps' media sessions. Notifications are
  never read.
- **One state for both screens.** The phone and the car read the same `LyricsController.state`.
- **Nothing polls.** The player reports changes through callbacks, and `lyricsTicker` sleeps until the next line
  is due.
- **Lyrics and artwork are only prepared while something observes them.** The card service starts mirroring
  the player only after Android Auto connects.
- **Only Android Auto may connect to the card.** `CallerValidator` checks the package name, that the caller's
  uid owns it, and Android Auto's signing certificate.
- **Art links come from the player, so they are treated with care.** `ArtAccess` lets Alfaaz open a
  `content://` or `android.resource://` image only if the player could open it itself, and download an https
  link only if the player has the internet permission. `artworkClient` then reaches public addresses only,
  follows no redirects and uses no proxy.

## Finding lyrics

```mermaid
flowchart TD
    song["New song"] --> memory{"In memory?"}
    memory -->|yes| show["Show it"]
    memory -->|no| cached{"Usable in<br/>the database?"}
    cached -->|yes| show
    cached -->|no| settle["Show loading,<br/>wait 300 ms"]
    refresh["Refresh tapped"] --> loading["Show loading"]
    settle --> ask["Ask LRCLIB:<br/>exact match, then search"]
    loading --> ask
    ask -->|found| save["Save and show"]
    ask -->|nothing found| old{"Older lyrics<br/>saved?"}
    ask -->|request failed| kept{"Older lyrics<br/>saved?"}
    old -->|yes| show
    old -->|no| miss["Save and show<br/>'not found'"]
    kept -->|yes| show
    kept -->|no| failed["Show 'failed',<br/>offer Try again"]
    miss -.-> byhand["Search lyrics"]
```

- **Search lyrics** (`ui/LyricsSearch.kt`) searches LRCLIB with the user's own words, and the picked result is
  saved for that song and marked as picked. Refresh then fetches the same LRCLIB record again by its id instead
  of matching anew, and both headers say "Picked by you". A pick for a song that has since changed is dropped.
- In the database, "not found" counts as usable for a day. After that it no longer stops a new request.
- The short wait is there because players publish a new song's details in stages.
- `QueryNormalizer` cleans up titles and artists first and cuts them to 300 characters. If nothing matches, the
  search is repeated without featured artists. A title split with `|`, as labels and shows write them, is then
  searched part by part.
- A result needs about the same length (3 seconds either way) and the same title. A title that only contains the
  other also needs the same artist, and a part of a split title needs its artist or album named in the rest of the
  title or by the channel (`NamesIn`). Nothing is asked about videos over an hour, the longest song LRCLIB accepts.
- LRCLIB asks clients to send one request at a time, so `LyricsRepository` queues them. Replies over 2 MB are
  refused.
- Saving keeps the 1,000 most recently fetched songs, and picked songs are the last to go. Timing offsets live
  in their own table, so dropping a song's lyrics never loses its offset. That table keeps at most 1,000
  offsets too, dropping the ones changed longest ago.
- **Settings → Clear saved lyrics** deletes both tables. A save that started before the clear is dropped, so
  it cannot bring a song back.

## Where things live

Paths are under `app/src/main/java/io/github/mzainkh/alfaaz/`.

| Path | What it holds |
|---|---|
| `AlfaazApp.kt` | `AppGraph`, which creates the shared objects and connects them by hand |
| `media/` | Following and controlling the player, artwork, the car card and who may connect to it |
| `lyrics/` | LRCLIB client, title clean-up, LRC parsing, the database |
| `state/` | `LyricsController`: song, lyrics and timing offset combined |
| `ui/` | Compose screens, theme, motion, the Nastaliq font |

`app/src/debug/` holds the demo player. `app/src/release/` has an empty twin, so releases ship no demo data.
Room's schema for each database version is exported to `app/schemas/`.

The packages group code by topic and are not strict layers: `state/` uses `media/`, and the card service in
`media/` uses `state/`.

## Where to start

| To change | Start at |
|---|---|
| Which player is followed | `media/SessionSelector.kt` |
| Which lyrics are matched | `lyrics/QueryNormalizer.kt`, `lyrics/LrclibClient.kt` |
| When a line becomes active | `media/LyricsTicker.kt`, `media/PlaybackClock.kt` |
| Searching for lyrics by hand | `ui/LyricsSearch.kt` |
| The car card's text | `media/CardModel.kt` |
| The car card's picture | `media/CardArt.kt` |
| Who may connect to the car card | `media/CallerValidator.kt` |
| Which art links are opened or downloaded | `media/ArtAccess.kt`, `media/ArtworkNetwork.kt` |
| What is saved on the phone | `lyrics/LyricsDatabase.kt`, `lyrics/LyricsRepository.kt` |
| The phone screen | `ui/NowPlayingScreen.kt`, `ui/LyricsList.kt` |

A matching change is checked against saved LRCLIB replies; see [Checks](../README.md#checks). A change to the
database needs a new version, a `Migration` and the exported schema; `LyricsDatabaseMigrationTest` shows how
to test one.
