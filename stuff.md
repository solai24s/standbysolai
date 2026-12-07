# Standby Solai — stuff.md

Turns an Android phone into a **bedside / desk clock**, like a StandBy mode. Put the phone on its charger and it shows a big clock, your music, or both. It also works as Android's **screen saver**.

- App name: **Standbysolai** (`com.example.standbysolai`), version 1.0
- Written in: Kotlin + Jetpack Compose

## What it does

**Three pages** (swipe between them, dots show which page you're on):
1. **Clock**: Digital, Stacked, Analog, or a ring clock whose ticks light up with the seconds.
2. **Media**: what's playing, with art, title, artist, progress and play / pause / next / previous.
3. **Combined**: clock and music side by side.

**Battery ring**: shows the level, with a bolt while charging, and notices fast charging.

**Night mode**: uses the light sensor. In the dark, everything turns one colour (red, amber, green, teal or blue) and dims, so it doesn't light up the room.

**Sleep timer**: after a set time, the screen goes black or dims to the minimum.

**Screen protection**: after 30 s without a touch the screen dims a little, and everything shifts a few pixels now and then so nothing burns into the screen.

**Settings** (long-press anywhere, or the settings button): clock style, landscape / portrait / automatic, status and navigation bars on or off, night colour and more.

## How it works

| File | What it does |
|---|---|
| `MainActivity.kt` | Keeps the screen on, draws edge to edge, switches between the standby screen and settings |
| `ui/StandbyScreen.kt` | The three pages |
| `clock/` | The clock styles (`Clocks.kt`, `RingClock.kt` with hand-drawn stroke digits) and the battery ring |
| `music/` | Reads the playing media session (needs notification access) |
| `aod/Aod.kt` | Light sensor, night mode, idle dim, pixel shift, sleep timer |
| `dream/StandbyDreamService.kt` | The same screen as an Android screen saver (Settings > Display > Screen saver) |
| `settings/StandbySettings.kt` | All settings, saved on the phone |

## Permissions

Notification access, to read what's playing. Nothing is sent anywhere.

## Building it

Open the folder in Android Studio, or run `gradlew.bat assembleDebug`.

## Other apps by me

- [ben](https://github.com/solai24s/ben): private Android web browser on Firefox's engine
- [s24](https://github.com/solai24s/s24): riding dashboard (liquid-glass, 1.1)
- [s24-effeciency-101](https://github.com/solai24s/s24-effeciency-101): riding dashboard 2.0 (dot-matrix, battery-first)
