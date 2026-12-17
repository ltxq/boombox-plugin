# Boombox 1.21.11

[![Build](https://github.com/ltxq/boombox-plugin/actions/workflows/build.yml/badge.svg)](https://github.com/ltxq/boombox-plugin/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**ไทย** · [English](README.en.md) · [ดาวน์โหลด](https://github.com/ltxq/boombox-plugin/releases) · [Changelog](CHANGELOG.md)

> [!NOTE]
> เวอร์ชัน 1.0.0 เป็น pre-release: ผ่าน build และ unit test แล้ว แต่ฟีเจอร์ชุดล่าสุดยังไม่ได้ทดสอบครบบนเซิร์ฟเวอร์จริง และการรองรับ Folia ยังเป็นขั้นทดลอง

ปลั๊กอินเล่นเพลงสำหรับ **Paper / Purpur / Folia 1.21.11** (Java 21) เสียงเพลงเป็นเสียง 3 มิติติดตัวผู้เล่นผ่าน **Simple Voice Chat**
รองรับ YouTube, SoundCloud, Spotify, Apple Music, Bandcamp, Deezer, Bilibili และ NicoNico พร้อมข้อความ 3 ภาษา (ไทย / English / 日本語)

---

## ✨ คุณสมบัติ

**การเล่นเพลง**
- 🎧 เสียง 3 มิติติดตัวผู้เล่น ปรับระยะได้ยินรายคน หรือโหมดส่วนตัว (`/ds private`)
- 📑 คิว, เล่นต่อเนื่อง, ข้าม, วนซ้ำ, สลับลำดับ, เลื่อนตำแหน่ง (`/seek`)
- 🔎 ค้นหาแล้วคลิกเลือกเพลงจากผลลัพธ์ 5 อันดับ (`/bsearch`)
- 💾 บันทึกและเรียกเพลย์ลิสต์ส่วนตัว (`/playlist`)

**การแสดงผล**
- 🎛️ เมนูควบคุม (`/boombox`) ปรับเพลง เสียง ระยะ และค่าส่วนตัวได้ในที่เดียว
- 📊 แถบ BossBar แสดงชื่อเพลงและความคืบหน้า
- 🎤 เนื้อเพลงแบบซิงก์เวลา (LRCLIB ไม่ต้องใช้ API key) แสดงบน action bar ให้ผู้ฟังรอบตัว
- 🎵 อนุภาคโน้ตเพลงเต้นตามความดังของเพลง และชื่อเพลงลอยเหนือหัว

**ลดปัญหาเสียงรบกวน**
- 🔇 ผู้ฟังปิดเสียงเพลงของผู้เล่นอื่นได้เฉพาะตัวเอง (`/bbmute <ผู้เล่น|all>`)
- 🎚️ หมวดเสียง "Boombox" ในเมนู Simple Voice Chat ให้ผู้ฟังปรับความดังเพลงทั้งหมดได้เอง
- 🏷️ จำกัดระยะ / ความยาวคิว / ความยาวเพลงตามแรงก์ด้วย permission
- 🗺️ ห้ามเปิดเพลงในบางโลก หรือในบาง region ด้วย flag ของ WorldGuard
- ⏱️ คูลดาวน์คำสั่ง `/play`

**ผู้ดูแลระบบ**
- 🩺 `/boombox status` ดูสถานะ YouTube, Voice Chat, จำนวนผู้เล่นที่เปิดเพลง และการเชื่อมต่อปลั๊กอินอื่น
- 🌐 ข้อความทั้งหมดแก้ไขได้ใน `lang/th.yml`, `lang/en.yml`, `lang/ja.yml` (รูปแบบ MiniMessage)
- 🧩 รองรับ Folia, PlaceholderAPI และ WorldGuard (ไม่บังคับติดตั้ง)
- 🛡️ กันเผลอพิมพ์ `/stop` แล้วปิดเซิร์ฟเวอร์

---

## 🛠️ ความต้องการของระบบ
1. **เซิร์ฟเวอร์:** Paper, Purpur หรือ Folia 1.21.11 (Java 21)
2. **ปลั๊กอินที่ต้องมี:** [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat)
3. **ผู้เล่น:** ติดตั้งม็อด Simple Voice Chat ในตัวเกม
4. **ไม่บังคับ:** PlaceholderAPI, WorldGuard

---

## 📋 คำสั่ง

| คำสั่ง | คำสั่งย่อ | คำอธิบาย |
| :--- | :--- | :--- |
| `/boombox` | `/bb` | เปิดเมนูควบคุม (`/boombox help` ดูคำสั่งทั้งหมด) |
| `/play <ชื่อเพลง\|ลิงก์>` | `/p` | เล่นเพลง หรือเพิ่มเข้าคิวถ้ามีเพลงเล่นอยู่ |
| `/bsearch <คำค้น>` | `/ssearch` | ค้นหาและคลิกเลือกเพลง |
| `/stopsong` | `/ss` | หยุดเพลงและล้างคิว |
| `/pause` | `/pu` | หยุดชั่วคราว / เล่นต่อ |
| `/skip` | `/next` | ข้ามไปเพลงถัดไป |
| `/nowplaying` | `/np` | ดูเพลงที่กำลังเล่น |
| `/seek <เวลา>` | | ไปที่เวลาที่กำหนด เช่น `1:30`, `+10`, `-10` |
| `/queue` | `/q` | ดูคิวเพลง |
| `/shuffle` | `/sh` | สลับลำดับคิว |
| `/loop [off\|track\|queue]` | `/lp` | โหมดวนซ้ำ |
| `/volume <1-100>` | `/vol` | ระดับเสียง (จำไว้ข้ามการเข้าเกม) |
| `/distancesong <ระยะ\|private>` | `/ds` | ระยะได้ยิน (ปรับได้เมื่อไม่มีเพลงเล่นอยู่) |
| `/playlist [list\|save\|load\|delete] [ชื่อ]` | `/pl` | เพลย์ลิสต์ส่วนตัว |
| `/bbmute [ผู้เล่น\|all]` | | ปิด/เปิดเสียงเพลงของผู้เล่นอื่น เฉพาะที่ตัวเองได้ยิน |
| `/lyrics` | `/ly` | เปิด/ปิดเนื้อเพลง |
| `/boombox lang <th\|en\|ja\|auto>` | | เปลี่ยนภาษาของตัวเอง |

**คำสั่งผู้ดูแล** (สิทธิ์ `hanaboombox.admin`)

| คำสั่ง | คำอธิบาย |
| :--- | :--- |
| `/boombox status` | สถานะระบบ |
| `/boombox reload` | โหลด `config.yml` และไฟล์ภาษาใหม่ (การตั้งค่าแหล่งเพลง/YouTube ต้องรีสตาร์ท) |
| `/boombox oauth` | ปลดล็อก YouTube ด้วยบัญชี Google สำรอง |
| `/bblock [on\|off]` | เปิด/ปิดระบบเพลงสำหรับผู้เล่นทั่วไป |

---

## 🔐 Permission

| Permission | ค่าเริ่มต้น | คำอธิบาย |
| :--- | :--- | :--- |
| `hanaboombox.user` | ทุกคน | คำสั่งผู้เล่นทั้งหมด (แยกย่อยได้ เช่น `hanaboombox.play`, `hanaboombox.search`, `hanaboombox.mute`, `hanaboombox.gui`) |
| `hanaboombox.admin` | OP | คำสั่งผู้ดูแล |
| `hanaboombox.bypass.zones` | OP | เปิดเพลงในโลก/region ที่ห้ามได้ |
| `hanaboombox.bypass.cooldown` | OP | ไม่ติดคูลดาวน์ `/play` |
| `hanaboombox.limit.radius.<บล็อก>` | - | ระยะได้ยินสูงสุด (ไม่เกิน `audio.max-radius`) |
| `hanaboombox.limit.queue.<จำนวน>` | - | จำนวนเพลงในคิวสูงสุด |
| `hanaboombox.limit.duration.<นาที>` | - | ความยาวเพลงสูงสุด |

ค่า `limit` ใช้ค่ามากที่สุดที่ผู้เล่นมี และใส่ `unlimited` แทนตัวเลขได้ เช่น ให้ VIP ใช้ระยะ 50 บล็อกด้วย `hanaboombox.limit.radius.50`

## 🧩 การเชื่อมต่อปลั๊กอินอื่น

**WorldGuard:** flag `boombox` (ค่าเริ่มต้น allow) เช่น `/rg flag spawn boombox deny` เพื่อห้ามเปิดเพลงใน spawn ถ้าผู้เล่นเดินเข้า region ที่ห้ามขณะเปิดเพลงอยู่ เพลงจะหยุดอัตโนมัติ

**PlaceholderAPI:** `%boombox_title%`, `%boombox_artist%`, `%boombox_position%`, `%boombox_duration%`, `%boombox_progress%`, `%boombox_playing%`, `%boombox_paused%`, `%boombox_queue%`, `%boombox_radius%`, `%boombox_volume%`, `%boombox_loop%`, `%boombox_url%`, `%boombox_playing_total%`

**ภาษา:** ตั้งภาษาเริ่มต้นที่ `language.default` และเปิด `language.detect-client` เพื่อใช้ภาษาตามเกมของผู้เล่นโดยอัตโนมัติ ผู้เล่นเลือกเองได้ด้วย `/boombox lang`

---

## ▶️ YouTube บนโฮสต์เช่า (ไม่ต้องตั้งค่า)
YouTube มักบล็อก IP ของโฮสต์เช่า/datacenter ปลั๊กอินจัดการให้อัตโนมัติ ผู้เล่นใช้ `/play` ได้ตามปกติ:

- **เล่นต่อไม่สะดุด:** ถ้า YouTube เล่นเพลงไหนไม่ได้ ระบบหาเพลงเดียวกันจาก SoundCloud มาเล่นแทนทันที
- **ไม่รอนาน:** เมื่อรู้ว่าถูกบล็อก ระบบจำไว้ 20 นาที เพลง YouTube ถัดไปจะไปที่ SoundCloud เลย แล้วค่อยลอง YouTube ใหม่เอง
- **ปลดล็อกถาวรในคลิกเดียว:** แอดมินที่ออนไลน์จะได้ปุ่ม **[คลิกที่นี่เพื่อปลดล็อก YouTube]** → กด → เปิดลิงก์ → ใส่รหัส → ล็อกอินด้วย **บัญชี Google สำรอง** (อย่าใช้บัญชีหลัก) มีผลทันที ไม่ต้องรีสตาร์ท (หรือพิมพ์ `/boombox oauth` เองก็ได้)

ตัวเลือกขั้นสูงใน `config.yml` (ส่วนใหญ่ไม่จำเป็น): `youtube.po-token` + `youtube.visitor-data`, `youtube.proxy`, `youtube.remote-cipher.url`

---

## 🚀 วิธีการติดตั้ง (Installation)
1. ติดตั้งปลั๊กอิน `voicechat-bukkit-*.jar` ลงในโฟลเดอร์ `plugins/` ของเซิร์ฟเวอร์
2. นำไฟล์ `Boombox-1.0.0.jar` (จากโฟลเดอร์ `target/`) ไปวางในโฟลเดอร์ `plugins/`
3. สตาร์ตเซิร์ฟเวอร์ ปลั๊กอินจะสร้างไฟล์ `plugins/Boombox/config.yml` อัตโนมัติ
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
ผลลัพธ์จะอยู่ที่: `target/Boombox-1.0.0.jar`

---

## ⚖️ License

[MIT](LICENSE) ไลบรารีของบุคคลที่สามดูที่ [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

ผู้ดูแลเซิร์ฟเวอร์เป็นผู้รับผิดชอบการใช้งานให้เป็นไปตามข้อกำหนดของแต่ละแพลตฟอร์มและกฎหมายลิขสิทธิ์ โปรเจกต์นี้ไม่มีความเกี่ยวข้องกับ Mojang, Microsoft, YouTube, SoundCloud หรือ Spotify
