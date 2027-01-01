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

The app looks for the newest release when it opens and offers to install it. Draft and pre-release versions are ignored.

## Making a version

1. Raise the number in `app/build.gradle.kts`.
2. Run `tools/release.sh <key folder>`. It tests, builds and signs `g9-companion-0.1.N.apk`.
3. Put that file on a release tagged `v0.1.N`.

Versions are signed with a private key that is **not** in this repository. Without it, nobody can make an update that installs. `app/sideload.keystore` is the old key, which is public. It is only used to prove that the private key took over from it, so that versions up to 0.1.10 can update without an uninstall. A plain Gradle build is signed with the old key and won't install over 0.1.11 or later.

## Sources

The protocol follows the facts documented in [G9 Control's documentation](https://github.com/JRobertoMA/g9-control-center) by JRobertoMA. No code or text was taken from that project. The typeface is Barlow, under the SIL Open Font License (`licenses/`).
