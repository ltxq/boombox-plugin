# HanaBoombox 1.21.11

ปลั๊กอิน Minecraft Boombox สำหรับ **Paper / Purpur 1.21.11** (Java 21)
รองรับระบบเสียง 3 มิติติดตัวผู้เล่น (3D Spatial Audio) ผ่าน **Simple Voice Chat** ผู้เล่นปรับระยะได้ยินของตัวเองได้ (ค่าเริ่มต้น 10 บล็อก สูงสุดตาม `max-radius` ใน config) และรองรับการดึงเพลงสดจาก YouTube, SoundCloud และ Spotify พร้อมระบบ Playlist เต็มรูปแบบ

---

## ✨ คุณสมบัติเด่น (Features)
- 🎧 **เสียง 3D ติดตัวผู้เล่น:** เสียงเพลงจะเล่นลอยตามตัวผู้เล่นแบบสมจริง เมื่อเดินไปไหนเพลงจะตามไปด้วย
- 🔊 **ปรับระยะได้ยินรายคน:** `/ds <ระยะ>` หรือ `/ds private` ฟังคนเดียว (ค่าเริ่มต้น/ต่ำสุด/สูงสุดตั้งใน `config.yml`)
- 🎙️ **พูดไมค์ไปพร้อมกับเปิดเพลงได้:** ระบบแยกช่องสัญญาณไมโครโฟนกับเสียงเพลงออกจากกัน คนรอบข้างได้ยินทั้ง 2 อย่างพร้อมกัน
- 📉 **ระบบ Audio Ducking:** ลดเสียงเพลงลงอัตโนมัติขณะที่เจ้าของกำลังพูดไมค์ เพื่อไม่ให้เสียงดนตรีกลบเสียงพูด
- 🌐 **รองรับหลายแพลตฟอร์มอย่างครอบคลุม:**
  - YouTube (เพลงเดี่ยว / Playlist)
  - SoundCloud (เพลงเดี่ยว / Sets และ Short Link `on.soundcloud.com`, `soundcloud.app.goo.gl`)
  - Spotify (Metadata Matching และ Short Link `spotify.link`)
  - **Apple Music:** `music.apple.com/...` (ถอด Metadata เพลงอัตโนมัติ)
  - **Bandcamp:** `<artist>.bandcamp.com/...` (สตรีมเพลงอินดี้และเกม OST ตรง)
  - **Deezer:** `deezer.com/track/...` (ดึงข้อมูลผ่าน Deezer API)
  - **Bilibili:** `bilibili.com/video/BV...` (เพลงอนิเมะและ VTuber Cover)
  - **NicoNico Douga:** `nicovideo.jp/watch/sm...` (เพลง Vocaloid และเพลงญี่ปุ่น)
- 📑 **ระบบ Playlist & Queue:** มีคิวเพลง, เล่นต่อเนื่องอัตโนมัติ, ข้ามเพลง, วนซ้ำ (Loop), สลับเพลง (Shuffle)

---

## 🛠️ ความต้องการของระบบ (Requirements)
1. **Server Software:** Paper 1.21.11 หรือ Purpur 1.21.11 (Java 21)
2. **Server Dependency Plugin:** [Simple Voice Chat (Paper)](https://modrinth.com/plugin/simple-voice-chat)
3. **Client:** ผู้เล่นต้องติดตั้งม็อด Simple Voice Chat (Fabric / NeoForge / Forge) ในตัวเกม

---

## 📋 คำสั่งและการใช้งาน (Commands)

| คำสั่ง | คำสั่งย่อ | คำอธิบาย |
| :--- | :--- | :--- |
| `/play <url หรือชื่อเพลง>` | `/p`, `/bp` | เล่นเพลงทันที หรือเพิ่มเข้าคิวหากมีเพลงเล่นอยู่ (พิมพ์ชื่อเพลงจะค้นหาให้อัตโนมัติ) |
| `/stopsong` | `/ss` | หยุดเพลงและล้างคิว |
| `/pause` | `/pu` | หยุดชั่วคราว / เล่นต่อ |
| `/queue` | `/q` | ดูคิวเพลงและโหมดวนซ้ำ |
| `/skip` | `/next` | ข้ามไปเพลงถัดไป (ใช้ได้แม้เปิดวนเพลงเดียว) |
| `/shuffle` | `/sh`, `/mix` | สลับลำดับเพลงในคิว |
| `/loop [off\|song\|all]` | `/lp` | ตั้งค่าการวนซ้ำ (ปิด / เพลงเดียว / ทั้งคิว) |
| `/volume <1-100>` | `/vol` | ปรับความดังเสียง |
| `/distancesong <ระยะ\|private>` | `/ds`, `/radius` | ปรับระยะได้ยินส่วนตัว (ปรับได้ตอนไม่มีเพลงเล่นอยู่) |
| `/boombox` | `/bbinfo`, `/bb` | ดูข้อมูลปลั๊กอิน และใช้คำสั่งย่อยแทนได้ เช่น `/boombox skip` |

**คำสั่งแอดมิน** (สิทธิ์ `hanaboombox.admin`)

| คำสั่ง | คำอธิบาย |
| :--- | :--- |
| `/boombox oauth` | ล็อกอิน YouTube ด้วยบัญชี Google สำรอง เพื่อปลดบล็อก YouTube บนโฮสต์เช่า |
| `/boombox reload` | โหลด `config.yml` ใหม่ (การตั้งค่า YouTube/แหล่งเพลงต้องรีสตาร์ทเซิร์ฟเวอร์) |
| `/bblock [on\|off\|toggle]` | เปิด/ปิดระบบเพลงสำหรับผู้เล่นทั่วไป (ปิดแล้วเฉพาะแอดมินเปิดเพลงได้) |

---

## ▶️ ทำให้ YouTube ใช้งานได้บนโฮสต์เช่า
YouTube บล็อก IP ของโฮสต์เช่า/datacenter จำนวนมาก (log จะขึ้น `Sign in to confirm you're not a bot` หรือ `This video requires login`)
ปัญหานี้อยู่ที่ IP ของเซิร์ฟเวอร์ ไม่ใช่ตัวปลั๊กอิน จึง **ไม่มีวิธีไหนรับประกันได้ 100%** แต่ทำตามลำดับนี้จะใช้ได้แทบทุกกรณี:

1. **OAuth (แนะนำ):** พิมพ์ `/boombox oauth` → เปิดลิงก์ → ใส่รหัส → ล็อกอินด้วย **บัญชี Google สำรอง** (อย่าใช้บัญชีหลัก) แล้วรีสตาร์ทเซิร์ฟเวอร์หนึ่งครั้ง
2. **poToken:** ใส่ `youtube.po-token` และ `youtube.visitor-data` ใน `config.yml`
3. **Proxy:** ใส่ `youtube.proxy: "http://user:pass@host:port"` (ควรเป็น residential proxy)
4. **Remote cipher:** ถ้า log แจ้งว่าถอดรหัสลายเซ็นไม่ได้ ให้รันเซิร์ฟเวอร์ yt-cipher แล้วใส่ `youtube.remote-cipher.url`

ถ้ายังโหลดไม่ได้ ระบบจะค้นหาเพลงเดิมใน SoundCloud ให้อัตโนมัติ (`youtube.auto-fallback`)

---

## 🚀 วิธีการติดตั้ง (Installation)
1. ติดตั้งปลั๊กอิน `voicechat-bukkit-*.jar` ลงในโฟลเดอร์ `plugins/` ของเซิร์ฟเวอร์
2. นำไฟล์ `HanaBoombox-1.0.0.jar` (จากโฟลเดอร์ `target/`) ไปวางในโฟลเดอร์ `plugins/`
3. สตาร์ตเซิร์ฟเวอร์ ปลั๊กอินจะสร้างไฟล์ `plugins/HanaBoombox/config.yml` อัตโนมัติ
4. เข้าเกมพร้อมเปิดม็อด Simple Voice Chat แล้วเพลิดเพลินกับเสียงเพลงได้ทันที!

---

## 🔨 วิธีการคอมไพล์โค้ด (Build)
ต้องมี JDK 21+ และ Apache Maven

```powershell
mvn clean package
```
หรือใช้สคริปต์ (`-SkipTests` เพื่อข้ามการรันเทสต์):
```powershell
.\build.ps1
```
ผลลัพธ์จะอยู่ที่: `target/HanaBoombox-1.0.0.jar`
