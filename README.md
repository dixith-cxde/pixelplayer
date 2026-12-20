
<p align="center">
  <img src="assets/PixelPlayerOSS.svg" alt="App Icon" height="250"/>
</p>

<p align="center">
  <a href="https://github.com/dixith-cxde/pixelplayer/releases/latest">
    <img src="https://img.shields.io/github/v/release/dixith-cxde/pixelplayer?logo=github&style=for-the-badge&label=Latest%20Release" alt="Latest release">
  </a>
  <a href="https://github.com/PixelPlayerHQ/PixelPlayer">
    <img src="https://img.shields.io/badge/Fork%20of-PixelPlayerHQ%2FPixelPlayer-6750A4?style=for-the-badge&logo=github" alt="Fork of PixelPlayerHQ/PixelPlayer">
  </a>
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 11+">
  <img src="https://img.shields.io/badge/License-GPLv3-blue?style=for-the-badge" alt="GPLv3 license">
</p>

<p align="center">
  <img src="assets/screenshot1.jpeg" alt="PixelPlayer home screen" width="205"/>
  <img src="assets/screenshot2.jpeg" alt="PixelPlayer now playing screen" width="205"/>
  <img src="assets/screenshot3.jpeg" alt="PixelPlayer library screen" width="205"/>
  <img src="assets/screenshot4.jpeg" alt="PixelPlayer lyrics screen" width="205"/>
</p>

> **This is a fork.** It is based on [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer), created by [Theo Vilardo (@theovilardo)](https://github.com/theovilardo) and maintained by [@lostf1sh](https://github.com/lostf1sh). All credit for the original app goes to them and its contributors. This fork is maintained by [@dixith-cxde](https://github.com/dixith-cxde) and adds YouTube Music streaming plus a few player changes. Please report problems with this fork here, not to the original project.

## What It Is

PixelPlayer is an Android music player. It focuses on local playback, self-hosted music libraries, expressive Material 3 UI, and user-controlled online lookups. This fork adds streaming from YouTube Music alongside your local library.

### What this fork adds

- **YouTube Music:** search, home recommendations built from your own listens, radio, album and artist pages
- **Mixed library:** YouTube songs in playlists, likes, history, Your Mix and Daily Mix next to local songs
- **Fast starts:** stream links found ahead of time, a 0.5 s start buffer, and the next and previous songs downloaded in the background
- **Offline cache:** up to 2 GB of the songs you play most, kept on the phone
- **Player:** edge-to-edge artwork, a play button that morphs with playback, and a song menu in the player
- **Saved search history** shown while you search

The app works offline by default. Optional online services are disabled until you enable them in setup or settings.

Android application ID: `com.pixel.player`

## Android build

This fork builds the free, open-source edition of PixelPlayer. It does not require Google Play Services and does not include Play billing, Firebase, Cast or Wear OS.

## Features

| Area | Highlights |
| --- | --- |
| Playback | Media3 playback engine, FFmpeg support, gapless playback, crossfade, custom transitions, queue controls, shuffle, repeat, sleep timer, external file playback |
| Library | Local scanning for MP3, FLAC, AAC, OGG, WAV, M4A, albums, artists, genres, folders, favorites, playlists, stats, metadata editing |
| Streaming | YouTube Music search, recommendations, radio, albums and artists, with a 2 GB on-device cache (this fork) |
| Self-hosted | Navidrome/Subsonic and Jellyfin login, sync, streaming, artwork, and app-private offline downloads |
| Lyrics | Embedded lyrics, local `.lrc` files, lyrics import/editing, optional LRCLIB lookup |
| Artwork | Local artwork, album-art palette extraction, optional Deezer artist image lookup |
| Metadata | On-demand MusicBrainz matching for recording, release, and artist identifiers |
| UI | Jetpack Compose, Material 3, dynamic color, light/dark themes, Glance widgets, animated player surfaces |
| Backup | Preferences, playlists, favorites, lyrics, stats, and app state backup/restore |

## Online Services

PixelPlayer separates offline playback from network lookups.

| Service | Purpose | Default |
| --- | --- | --- |
| Navidrome/Subsonic | Self-hosted library sync, streaming, and offline downloads | User login required |
| Jellyfin | Self-hosted library sync, streaming, and offline downloads | User login required |
| MusicBrainz | On-demand metadata matching and identifier enrichment | Only when requested |
| LRCLIB | Search online lyrics when local or embedded lyrics are missing | Off |
| Deezer | Fetch missing artist artwork and cache it locally | Off |

LRCLIB and Deezer can be enabled during first-run setup or later from `Settings > Music Management > Optional online services`. MusicBrainz searches run only when you choose the lookup action for a track.

## Requirements

| Requirement | Version |
| --- | --- |
| Android | 11 or newer, API 30+ |
| JDK | 21 |
| Android SDK | compile/target 37 |

## Build From Source

Clone the repository:

```sh
git clone https://github.com/dixith-cxde/pixelplayer.git
cd PixelPlayer
```

Build the debug APK:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:assembleDebug
```

Build one universal debug APK for local installation:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:assembleDebug -Ppixelplayer.enableAbiSplits=false
```

Build an unsigned universal release APK for verification:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:assembleRelease -Ppixelplayer.enableAbiSplits=false -Ppixelplayer.disableReleaseSigning=true
```

Run unit tests:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:testDebugUnitTest
```

Generate the baseline profile with a connected device or emulator:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :baselineprofile:generateBaselineProfile
```

## Download

Use [this fork's releases](https://github.com/dixith-cxde/pixelplayer/releases). Choose `PixelPlayer-<version>-<code>-arm64-v8a.apk` for most devices or `armeabi-v7a` for older 32-bit devices. This fork is signed with its own key, so it can't update over the original PixelPlayer app; uninstall that first (export a backup in **Settings → Backup & Restore** to keep your data).

In Obtainium, add `https://github.com/dixith-cxde/pixelplayer` as a new source. **Settings → Updates** in the app checks this fork's releases.

## Support

If PixelPlayer is useful to you, please support the original project and its maintainer through [GitHub Sponsors](https://github.com/sponsors/lostf1sh).

## Project Structure

```text
app/src/main/java/com/lostf1sh/pixelplayeross/
- data/             Room, repositories, preferences, services, workers
- di/               Hilt modules and qualifiers
- presentation/     Compose screens, components, navigation, ViewModels
- ui/               Theme and Glance widgets
- utils/            Shared utilities

baselineprofile/      Macrobenchmark and baseline profile generation
```

## Tech Stack

| Area | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose |
| Design | Material 3 |
| Playback | AndroidX Media3, ExoPlayer, FFmpeg |
| Database | Room |
| Dependency Injection | Hilt |
| Preferences | DataStore |
| Background Work | WorkManager |
| Networking | Retrofit, OkHttp |
| Images | Coil |
| Metadata | TagLib |

## Contributing

Contributions to this fork are welcome. Open an issue or pull request on [dixith-cxde/pixelplayer](https://github.com/dixith-cxde/pixelplayer) with a focused change. Changes that aren't about this fork's additions are better sent to the [original project](https://github.com/PixelPlayerHQ/PixelPlayer).

Useful local checks:

```sh
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:compileDebugKotlin
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:lintDebug
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew :app:testDebugUnitTest
```

Releases: every push to `main` builds an APK. A commit whose message contains `[release]` publishes a new minor version, and `[release-major]` a new major version; see [.github/scripts/fork-version.sh](.github/scripts/fork-version.sh).

Privacy policy: [PRIVACY.md](PRIVACY.md)

Security policy: [SECURITY.md](SECURITY.md)

## License

The current PixelPlayer codebase is licensed under the [GNU General Public License v3.0](LICENSE) (`SPDX-License-Identifier: GPL-3.0-or-later`).

Versions published before the PixelPlayerOSS import retain their original licenses.

```
PixelPlayer
Copyright (C) 2026 Theo Vilardo
Modifications in this fork Copyright (C) 2026 dixith-cxde

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
```

Distributed APKs include third-party components under their own licenses. In particular, the optional FFmpeg decoder dependency `org.jellyfin.media3:media3-ffmpeg-decoder` is GPL-3.0; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

<p align="center">
  This fork is maintained by <a href="https://github.com/dixith-cxde">dixith-cxde</a>.<br/>
  Based on <a href="https://github.com/PixelPlayerHQ/PixelPlayer">PixelPlayer</a>, created by <a href="https://github.com/theovilardo">Theo Vilardo</a> and maintained by <a href="https://github.com/lostf1sh">lostf1sh</a>.
</p>
<p align="center">
  Logo designed by <a href="https://github.com/NPSummers">Aureal</a>.
</p>
