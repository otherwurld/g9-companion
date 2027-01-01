# G9 Companion

An Android app for the Lenovo Legion G9 controllers (2025, 2026 and Wuji) on a Legion tablet. It draws the controller around the screen, lights up what you press, and lets you change what the buttons do. Settings are stored in the controller itself.

It is unofficial, and not connected with Lenovo or GameSir.

## Layout

| Folder | What it is |
|---|---|
| `protocol/` | The controller's USB configuration language. Plain Kotlin, no Android, tested against a fake controller |
| `app/` | The app. Everything under `ui/` avoids Android classes, so it can be previewed on a computer |
| `preview/` | Draws the real screens to PNG without the Android SDK: `gradle -p preview run --args="out"` |

## Installing

Nothing builds automatically, so no GitHub Actions minutes are used. Finished APKs go on the Releases page. Open that page on the tablet, signed in to GitHub, and install the newest one. Use these release builds and not a debug build, because Compose stutters in debug builds.

`app/sideload.keystore` and its password are in the repository on purpose, so each build installs over the last one. It proves nothing about who made an APK. Replace it before sharing the app with anyone.

## Sources

The protocol follows the facts documented in [G9 Control's documentation](https://github.com/JRobertoMA/g9-control-center) by JRobertoMA. No code or text was taken from that project. The typeface is Barlow, under the SIL Open Font License (`licenses/`).
