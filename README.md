# HanaBoombox 1.21.11

ปลั๊กอิน Minecraft Boombox สำหรับ **Paper / Purpur 1.21.11** (Java 21)
รองรับระบบเสียง 3 มิติติดตัวผู้เล่น (3D Spatial Audio) ผ่าน **Simple Voice Chat** กำหนดระยะได้ยินสูงสุด 10 บล็อก ไม่รบกวนผู้เล่นอื่น และรองรับการดึงเพลงสดจาก YouTube, SoundCloud และ Spotify พร้อมระบบ Playlist เต็มรูปแบบ

---

## ✨ คุณสมบัติเด่น (Features)
- 🎧 **เสียง 3D ติดตัวผู้เล่น:** เสียงเพลงจะเล่นลอยตามตัวผู้เล่นแบบสมจริง เมื่อเดินไปไหนเพลงจะตามไปด้วย
- 🔊 **จำกัดระยะได้ยินสูงสุด 10 บล็อก:** กำหนดระยะไม่ให้เสียงกระจายรบกวนคนอื่น (ปรับแก้ได้ใน `config.yml`)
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
| `/play <url>` | - | เล่นเพลงทันที หรือเพิ่มเข้าคิว Playlist หากมีเพลงเล่นอยู่ |
| `/stopsong` | `/ss` | หยุดเล่นเพลงทันที และปิดลำโพงเสียง |
| `/pause` | `/pu` | สลับสถานะหยุดเพลงชั่วคราว / เล่นต่อ (Toggle Pause/Resume) |
| `/queue` | `/q` | ดูรายการเพลงในคิว Playlist และเวลาที่เหลือ |
| `/skip` | `/next` | ข้ามไปเพลงถัดไปในคิว |
| `/loop [off\|song\|all]` | `/lp` | ตั้งค่าการวนซ้ำ (ปิด / เพลงเดียว / ทั้งคิว) |
| `/volume <1-100>` | `/vol` | ปรับระดับความดังเสียงของ Boombox |
| `/boomboxinfo` | `/bbinfo`, `/info` | ดูข้อมูลผู้พัฒนา, แพลตฟอร์มที่รองรับ และรัศมีเสียง |

---

## 🚀 วิธีการติดตั้ง (Installation)
1. ติดตั้งปลั๊กอิน `voicechat-bukkit-*.jar` ลงในโฟลเดอร์ `plugins/` ของเซิร์ฟเวอร์
2. นำไฟล์ `HanaBoombox-1.0.0.jar` (จากโฟลเดอร์ `target/`) ไปวางในโฟลเดอร์ `plugins/`
3. สตาร์ตเซิร์ฟเวอร์ ปลั๊กอินจะสร้างไฟล์ `plugins/HanaBoombox/config.yml` อัตโนมัติ
4. เข้าเกมพร้อมเปิดม็อด Simple Voice Chat แล้วเพลิดเพลินกับเสียงเพลงได้ทันที!

---

## 🔨 วิธีการคอมไพล์โค้ด (Build)
รันคำสั่งผ่าน PowerShell:
```powershell
.\build.ps1
```
ผลลัพธ์จะอยู่ที่: `target/HanaBoombox-1.0.0.jar`
