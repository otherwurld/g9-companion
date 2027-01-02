# PadAway

An Android app for the Lenovo Legion G9 controller on a Legion tablet. It draws the controller around the screen, lights up what you press, and lets you change what the buttons, sticks and triggers do. It can also open recent apps, notifications and other parts of Android from the controller.

Button, stick and trigger settings are stored in the controller itself. It is unofficial, and not connected with Lenovo or GameSir.

**[Download the newest version](https://github.com/otherwurld/padaway/releases/latest)**

![The Setups page, with the Default setup on](docs/screenshots/setups.webp)

The pictures on this page are the app's own screens as of version 0.1.18, drawn on a computer with example settings. They are not photos of a tablet.

## What it does

### Setups

Pick Default, Shooter, Racing, Adventure or Retro, and it sets the sticks, triggers, light colour, L4 and R4 together. L5 and R5 stay as you set them, because they are easy to press by accident. You can undo a setup, or put back the settings your controller had before PadAway.

![The Shooter setup, with what each part does](docs/screenshots/setup-shooter.webp)

### Buttons

Press anything on the controller and it lights up on the screen. Each back button can press another button, do nothing, or become a tablet button, which does one thing for a tap, another for a double tap and another for a hold.

| Front | Back |
|---|---|
| ![The front of the controller, with A and RT pressed](docs/screenshots/buttons.webp) | ![L4 set as the tablet button](docs/screenshots/back-buttons.webp) |

### Tablet shortcuts

Hold View and press another button to control Android. You choose what LB, RB, A, B, X, Y and the two stick clicks do.

| The shortcuts it starts with | Choosing another one |
|---|---|
| ![Each View shortcut beside its button](docs/screenshots/shortcuts.webp) | ![The list of things View and LB can do](docs/screenshots/shortcut-actions.webp) |

A shortcut can open recent apps, notifications, quick settings, the home screen, the last app or an app you choose. It can also go back, close the app, take a screenshot, play or pause, mute, change the volume or brightness, lock the screen, open the power menu, or turn the controller's lights off and on.

The game still receives the View press itself.

### Sticks and triggers

Set where each stick and trigger starts to count and where it counts as fully pressed, and see what the game receives as you move it. The D-pad can block diagonals or swap with the left stick.

| Stick | Trigger |
|---|---|
| ![The left stick's dead zone and full tilt](docs/screenshots/stick.webp) | ![The right trigger's range and quick trigger switch](docs/screenshots/trigger.webp) |

### Night mode

Turn the controller's lights off at a time you choose and back on in the morning, even while PadAway is closed. **Lights** in the bottom left corner turns them off or on with one tap. A tap lasts until the schedule next changes the lights. You can also put **Controller lights** on a View shortcut or the tablet button.

![Night mode, with the lights off from 10 PM to 7 AM](docs/screenshots/night-mode.webp)

## What's supported

### Controllers and tablets

| | Status |
|---|---|
| Legion G9, 2025, 2026 and Wuji versions | The app recognises all three. Which of them it has been used on isn't recorded yet |
| Controller mode | Android mode only. In Xbox or PS5 mode the app names the mode but can't change settings |
| Connection | USB-C, attached to the tablet |
| Tablet | Designed for the Legion Y700 Gen 3. Other Android tablets with USB host support may work, but are untested |
| Android | 12 or newer |
| Other controllers | Not supported |

### Features

| Feature | Status in 0.1.19 |
|---|---|
| Recent apps and the pull-down menu from the controller | Working on a tablet |
| The other shortcuts | Built, not all tried on a tablet yet |
| Setups, back buttons, sticks, triggers and D-pad | Built, and tested against a simulated controller |
| Asking to update when the app opens, and updating from inside it | Built |
| Keep awake | Built, but not yet tested on a controller. It checks in every 3 minutes so the controller doesn't fall asleep. Each time the controller reconnects, open PadAway once for it to work again |
| Night mode | Built, and tested against a simulated controller, but not yet on a real one. The Home light may stay faintly lit, because it has no off. Each time the controller reconnects, open PadAway once for it to work again |
| Light colours | Only the colour that comes with a setup |
| Vibration, making macros, saving your own profiles | Not in the app yet |

If the controller falls asleep, try one short press of Home before you unplug it.

## Installing

1. On the tablet, open the [newest release](https://github.com/otherwurld/padaway/releases/latest) and download the APK.
2. Open the file. Android may ask you to allow installs from your browser first.
3. Attach the controller, open PadAway and allow USB access.
4. Follow the steps in the app to turn on shortcuts. Android calls this an Accessibility service. If the switch is greyed out, open PadAway's App info, tap the three dots and choose **Allow restricted settings**.

The first time it connects, PadAway turns on the Default setup, which changes the settings in the controller. It saves what was there first, and **Put back my original settings** on the Setups page brings that back.

![The steps for turning on shortcuts](docs/screenshots/shortcut-guide.webp)

The app looks for the newest release when it opens and offers to install it. Draft and pre-release versions are ignored.

### What it asks for

- **USB access**, to read and change the controller's settings.
- **Accessibility**, for the shortcuts. The service sees button presses and which app is open. It is optional.
- **Changing system settings**, only if you use a brightness shortcut.
- **Alarms**, to change the lights on time. Android allows this without asking.
- **Internet and installing apps**, to update itself from this page's releases.

## Layout

| Folder | What it is |
|---|---|
| `protocol/` | The controller's USB configuration language. Plain Kotlin, no Android, tested against a fake controller |
| `app/` | The app. Everything under `ui/` avoids Android classes, so it can be previewed on a computer |
| `preview/` | Draws the real screens to PNG without the Android SDK: `gradle -p preview run --args="out"` |
| `docs/screenshots/` | The pictures on this page |

## Making a version

1. Raise the number in `app/build.gradle.kts`.
2. Run `tools/release.sh <key folder>`. It tests, builds and signs `padaway-0.1.N.apk`.
3. Put that file on a release tagged `v0.1.N`.
4. If a screen changed, redraw the pictures with `gradle -p preview run --args="../docs/screenshots readme"`, and update the version and "What's supported" above.

Nothing builds automatically, so no GitHub Actions minutes are used. Don't hand out debug builds, because Compose stutters in them.

Versions are signed with a private key that is **not** in this repository. Without it, nobody can make an update that installs. `app/sideload.keystore` is the old key, which is public. It is only used to prove that the private key took over from it, so that versions up to 0.1.10 can update without an uninstall. A plain Gradle build is signed with the old key and won't install over 0.1.11 or later.

## Sources

The protocol follows the facts documented in [G9 Control's documentation](https://github.com/JRobertoMA/g9-control-center) by JRobertoMA. No code or text was taken from that project. The typeface is Barlow, under the SIL Open Font License (`licenses/`).
