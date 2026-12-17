# Boombox 1.21.11

[ไทย](README.md) · **English** · [Download](https://github.com/ltxq/boombox-plugin/releases) · [Changelog](CHANGELOG.md)

A music plugin for **Paper / Purpur 1.21.11** (Java 21; Folia support is experimental). Music follows the player as 3D audio through [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat). Messages are available in Thai, English and Japanese.

> [!NOTE]
> 1.0.0 is a pre-release. It builds and passes its unit tests, but the newest features have not been fully tested on a live server.

## Features
- YouTube, SoundCloud, Bandcamp playback; Spotify, Apple Music, Deezer, Bilibili and NicoNico links are matched to a playable source
- Automatic SoundCloud fallback when YouTube blocks the server's IP, plus optional OAuth unlock
- Queue, loop, shuffle, seek, clickable search, personal playlists
- Control GUI, now-playing boss bar, synced lyrics (LRCLIB), note particles
- Per-player range, private mode, and per-listener muting
- Permission-based limits, disabled worlds, WorldGuard flag, PlaceholderAPI

## Installation
1. Install Simple Voice Chat on the server and on players' clients.
2. Download the jar from [Releases](https://github.com/ltxq/boombox-plugin/releases) and put it in `plugins/`.
3. Restart the server. Configuration is created in `plugins/Boombox/`.

## Commands
| Command | Description |
| :--- | :--- |
| `/boombox` | Open the control menu (`/boombox help` lists commands) |
| `/play <song\|link>` | Play or queue a track |
| `/bsearch <query>` | Search and click a result |
| `/pause`, `/skip`, `/ss` | Pause, skip, stop |
| `/np`, `/seek <1:30\|+10\|-10>` | Current track, seek |
| `/queue`, `/shuffle`, `/loop` | Manage the queue |
| `/volume <1-100>`, `/ds <range\|private>` | Volume, hearing range |
| `/playlist [list\|save\|load\|delete]` | Personal playlists |
| `/bbmute <player\|all>` | Mute other players' music for yourself |
| `/lyrics` | Toggle lyrics |
| `/boombox lang <th\|en\|ja\|auto>` | Change your language |
| `/boombox status`, `reload`, `oauth` | Admin: status, reload, YouTube unlock |
| `/bblock [on\|off]` | Admin: enable or disable music for regular players |

## Permissions
| Permission | Default | Description |
| :--- | :--- | :--- |
| `hanaboombox.user` | everyone | All player commands |
| `hanaboombox.admin` | op | Admin commands |
| `hanaboombox.bypass.zones` | op | Play in disabled worlds / regions |
| `hanaboombox.bypass.cooldown` | op | Skip the `/play` cooldown |
| `hanaboombox.limit.radius.<blocks>` | - | Maximum hearing range |
| `hanaboombox.limit.queue.<tracks>` | - | Maximum queue size |
| `hanaboombox.limit.duration.<minutes>` | - | Maximum track length |

## Integrations
- **WorldGuard:** `/rg flag spawn boombox deny`
- **PlaceholderAPI:** `%boombox_title%`, `%boombox_artist%`, `%boombox_position%`, `%boombox_duration%`, `%boombox_progress%`, `%boombox_playing%`, `%boombox_paused%`, `%boombox_queue%`, `%boombox_radius%`, `%boombox_volume%`, `%boombox_loop%`, `%boombox_url%`, `%boombox_playing_total%`

## YouTube on rented hosts
Many hosting IPs are blocked by YouTube. The plugin falls back to SoundCloud automatically. To unlock YouTube, run `/boombox oauth` and sign in with a **spare** Google account. The refresh token is stored in `config.yml`; do not share that file.

## Privacy
The plugin sends search queries and links to the music sources you enable, and track titles to lrclib.net when lyrics are enabled (`display.lyrics`).

## Building
```sh
mvn clean package
```
The jar is written to `target/Boombox-<version>.jar`.

## License
[MIT](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Server owners are responsible for complying with each platform's terms and with copyright law. Not affiliated with Mojang, Microsoft, YouTube, SoundCloud or Spotify.
