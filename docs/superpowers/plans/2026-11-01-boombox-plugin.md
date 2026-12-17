# Boombox 1.21.11 Plugin Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** สร้างปลั๊กอิน Paper 1.21.11 สำหรับระบบเสียง Boombox พกพาติดตัวผู้เล่น รองรับคำสั่ง `/play`, `/stopsong` (`/ss`), `/pause` (`/pu`), `/info` พร้อมระบบควบคุมระยะการได้ยิน (Proximity Radius ไม่เกิน 10 บล็อก หรือปรับใน config)

**Architecture:** เนื่องจากไคลเอนต์ Minecraft ดั้งเดิม (Vanilla Client) ไม่มี Audio Codec สำหรับสตรีม URL สดจากเว็บ (YouTube/SoundCloud/Spotify) ระบบจะออกแบบสถาปัตยกรรมเป็นปลั๊กอิน Paper (Java 21) ทำงานร่วมกับ **Simple Voice Chat API** (เป็น Core Proximity Audio Engine ในเกม 100%) หรือ fallback ไปยัง **OpenAudioMC** พร้อมใช้ **Lavalink / Lavaplayer (dev.arbjerg)** ในการดึงและแปลงสตรีมเสียงเป็น Opus Audio Packets ติดตามตำแหน่งของผู้เล่นแบบ Real-time (Locational/Entity Audio Stream)

**Tech Stack:** 
- Java 21 / PaperMC API 1.21.11-R0.1-SNAPSHOT
- Simple Voice Chat Bukkit API (de.maxhenkel.voicechat:voicechat-api:2.5.x)
- Lavaplayer / Lavalink Audio Engine (dev.arbjerg:lavaplayer)
- Spotify Web API Java (se.michaelthelin.spotify:spotify-web-api-java) สำหรับแกะ Metadata เพลง Spotify ก่อนสตรีมผ่าน YouTube/SoundCloud
- Maven Build System

**Spec:** Requirement ตามที่ผู้ใช้ระบุ:
- รองรับ Minecraft 1.21.11 (Paper/Purpur)
- เสียงติดตัวผู้เล่นเวลาเดิน และได้ยินเฉพาะคนรอบข้างตามระยะบล็อกที่กำหนด (ค่าเริ่มต้น/จำกัดสูงสุด 10 บล็อก)
- คำสั่ง:
  - `/play <url>` (YouTube, SoundCloud, Spotify)
  - `/stopsong` / `/ss` (หยุดเพลง)
  - `/pause` / `/pu` (สลับหยุดชั่วคราว / เล่นต่อ)
  - `/info` (ดูรายชื่อแพลตฟอร์มที่รองรับ และข้อมูลผู้พัฒนา)

## Global Constraints
- Target Runtime: Java 21, Paper 1.21.11 (`1.21.11-R0.1-SNAPSHOT`)
- Audio Proximity Limit: ค่าเริ่มต้นรัศมี 10 บล็อก ไม่เกิน `max-radius` ใน `config.yml`
- Spotify Streaming: Spotify มีระบบ DRM จึงใช้วิธีดึง Metadata (Track Title + Artist) จาก Spotify แล้ว Match สตรีมเสียงผ่าน YouTube/SoundCloud อัตโนมัติ
- Dependency Requirement: จำเป็นต้องมีปลั๊กอิน **Simple Voice Chat** (สำหรับเสียง Spatial 3D ภายในเกม) หรือเชื่อมต่อผ่าน **OpenAudioMC**

## Review Focus
- URL ผิดประเภท / ไม่สามารถโหลดเสียงได้: ต้องแจ้งเตือนผู้เล่นอย่างชัดเจน ไม่ทำให้เซิร์ฟเวอร์ค้าง
- ผู้เล่นขยับตำแหน่ง: พิกัดเสียงใน Voice Chat ต้องอัปเดตตามตัวผู้เล่นทุก tick/วินาที อย่างราบรื่น
- ผู้เล่น Disconnect หรือตาย: ต้องหยุดสตรีมเสียงและคืนทรัพยากรทันที
- การจำกัดระยะ 10 บล็อก: ผู้เล่นที่อยู่นอกรัศมี 10 บล็อกต้องไม่ได้ยินเสียง เพื่อไม่ให้รบกวนผู้อื่น
- สิทธิ์การใช้งาน (Permissions): จัดการให้เฉพาะผู้มีสิทธิ์ใช้งาน หรือเปิดให้ทุกคนใช้ตามการตั้งค่า

---

### Task 1: Project Scaffolding & Dependencies (Maven Setup)

**Files:**
- Create: `pom.xml`
- Create: `src/main/resources/plugin.yml`
- Create: `src/main/resources/config.yml`

**Interfaces:**
- Consumes: Paper API 1.21.11-R0.1-SNAPSHOT, Simple Voice Chat API, Lavaplayer
- Produces: Base plugin descriptor and default configuration

- [x] **Step 1: Create `pom.xml` with dependencies**
  - Add Paper API 1.21.11-R0.1-SNAPSHOT
  - Add Voicechat API (`de.maxhenkel.voicechat:voicechat-api`)
  - Add Lavaplayer (`dev.arbjerg:lavaplayer`)
  - Add Maven Shade Plugin to bundle audio libraries

- [x] **Step 2: Create `plugin.yml`**
  - Define name `HanaBoombox`, version `1.0.0`, api-version `1.21`
  - Register softdepend: `voicechat`
  - Register commands: `play`, `stopsong` (aliases: `ss`), `pause` (aliases: `pu`), `boomboxinfo` (aliases: `info`, `bbinfo`)

- [x] **Step 3: Create `config.yml`**
  - Set `audio.default-radius: 10.0`
  - Set `audio.max-radius: 10.0`
  - Set `audio.volume: 0.8`
  - Add Spotify API credentials placeholders (client_id, client_secret)
  - Add customizable message strings (Thai language)

---

### Task 2: Core Configuration & Voice Chat Hook

**Files:**
- Create: `src/main/java/com/hana/boombox/HanaBoombox.java`
- Create: `src/main/java/com/hana/boombox/config/BoomboxConfig.java`
- Create: `src/main/java/com/hana/boombox/voice/VoiceChatIntegration.java`

**Interfaces:**
- Consumes: `Bukkit.getPluginManager()`, VoicechatPlugin API
- Produces: `VoiceChatIntegration.isAvailable()`, `VoiceChatIntegration.getServerApi()`

- [x] **Step 1: Implement `BoomboxConfig`**
  - Load and validate `max-radius` (enforce 10.0 cap if configured), `default-radius`, and localized messages

- [x] **Step 2: Implement `VoiceChatIntegration` plugin listener**
  - Register as `VoicechatPlugin` to receive `VoicechatServerApi`
  - Hook into server lifecycle and verify Simple Voice Chat status

- [x] **Step 3: Implement main class `HanaBoombox`**
  - Handle `onEnable` and `onDisable`
  - Register integration and cleanup active audio channels on disable

---

### Task 3: Audio Engine & Track Resolvers (Lavaplayer + Spotify)

**Files:**
- Create: `src/main/java/com/hana/boombox/audio/AudioManager.java`
- Create: `src/main/java/com/hana/boombox/audio/TrackScheduler.java`
- Create: `src/main/java/com/hana/boombox/audio/resolvers/SpotifyResolver.java`
- Create: `src/main/java/com/hana/boombox/audio/PlayerBoomboxSession.java`

**Interfaces:**
- Consumes: `AudioPlayerManager`, `AudioPlayer`, `LocationalAudioPlayer` (Voicechat API)
- Produces: `play(Player player, String query)`, `pause(Player player)`, `stop(Player player)`

- [x] **Step 1: Implement `SpotifyResolver`**
  - Detect Spotify URLs (`open.spotify.com/track/...`)
  - Extract metadata (Title + Artist) using Spotify Web API or oEmbed
  - Convert to search query: `ytsearch:<Title> <Artist>`

- [x] **Step 2: Implement `PlayerBoomboxSession`**
  - Track player UUID, current `LocationalAudioPlayer`, and playback state
  - Bind audio position to player coordinates (updating position every tick or as player moves)
  - Enforce max hearing distance (10 blocks) via `LocationalAudioPlayer.setDistance(radius)`

- [x] **Step 3: Implement `AudioManager`**
  - Manage active sessions per player
  - Handle stream decoding from Lavaplayer into Opus frames for Voicechat
  - Implement pause/resume toggle logic

---

### Task 4: Command Handlers & Tab Completion

**Files:**
- Create: `src/main/java/com/hana/boombox/commands/PlayCommand.java`
- Create: `src/main/java/com/hana/boombox/commands/StopSongCommand.java`
- Create: `src/main/java/com/hana/boombox/commands/PauseCommand.java`
- Create: `src/main/java/com/hana/boombox/commands/InfoCommand.java`

**Interfaces:**
- Consumes: `AudioManager`, `BoomboxConfig`
- Produces: Command execution handlers registered in `plugin.yml`

- [x] **Step 1: Implement `PlayCommand` (`/play <url>`)**
  - Validate player sender and URL argument
  - Check if player already has an active boombox; replace track or queue
  - Display loading message and start playback within 10-block radius

- [x] **Step 2: Implement `StopSongCommand` (`/stopsong`, `/ss`)**
  - Stop active session for player, close audio player, release voice channel

- [x] **Step 3: Implement `PauseCommand` (`/pause`, `/pu`)**
  - Toggle between pause and resume states; notify player in chat

- [x] **Step 4: Implement `InfoCommand` (`/info`, `/bbinfo`)**
  - Display formatted info:
    - Supported platforms: YouTube, SoundCloud, Spotify
    - Hearing range: 10 blocks (ติดตัวผู้เล่น ไม่รบกวนคนอื่น)
    - Plugin Developer & Version info

---

### Task 5: Event Listeners & Resource Cleanup

**Files:**
- Create: `src/main/java/com/hana/boombox/listeners/PlayerConnectionListener.java`

**Interfaces:**
- Consumes: `PlayerQuitEvent`, `PlayerDeathEvent`, `PlayerTeleportEvent`
- Produces: Automatic cleanup of audio sessions

- [x] **Step 1: Implement `PlayerConnectionListener`**
  - On `PlayerQuitEvent`: Destroy player's active session and free memory
  - On `PlayerDeathEvent`: Optionally pause or stop playback (configurable)
  - On `PlayerTeleportEvent`: Immediately update audio player coordinates

---

### Task 6: Verification & Packaging

- [x] **Step 1: Maven Build test**
  - Run `mvn clean package` and confirm shaded `.jar` compiles without errors
- [x] **Step 2: Verify command registration and aliases**
  - Verify `/ss`, `/pu`, `/info`, `/play` trigger expected logic
- [x] **Step 3: Document Setup & Third-Party Requirements**
  - Provide instructions for server administrators on installing Simple Voice Chat (or alternative OpenAudioMC)
