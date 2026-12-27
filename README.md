# AsheronTV

Home screen for the TV "Rigel" (TCL, Android 12, 32-bit), made to replace Projectivy.
Plain Java, no libraries, no internet access. The background is the desktop's ring clock.

## Install it on a TV

Get `AsheronTV-<version>-installer.zip` from the [releases](https://github.com/godspeed-dynamics/AsheronTV/releases/latest), unpack it and follow `HOW-TO-INSTALL.txt`:
turn on debugging on the TV, then start `install.bat` (Windows) or `bash install.sh` (Mac, Linux). For Android TV and Google TV, Android 9 or newer.
Most TVs keep their own launcher in front; the installer offers to turn that one off, and choice 2 brings it back and removes AsheronTV. Do not uninstall AsheronTV any other way while the old launcher is off.

`installer/` holds these files (the work is done by `on-tv.sh`, on the TV itself), `./release.sh` builds and packs them.

## Build it

    ./build.sh          # out/AsheronTV.apk
    cp tv.conf.example tv.conf      # once: the address of your TV
    ./install.sh        # onto your own TV, and make it the home screen
    ./install.sh undo   # back to Projectivy

Needs a JDK, Python and the Android command line tools (build-tools as `build-tools/current`, `platforms/android-31`; `ANDROID_SDK` says where). `build.sh` makes a signing key on its first run.

The home screen is the ring clock itself: apps on the outer ring, inputs on the middle one, settings on the inner one.
Left and right turn the ring until the plate you want is at the top, up and down change rings, OK opens.
Holding OK (or Menu) on an app shows Move, Move to the front, Hide, App info and Uninstall. Back and Home go to the first app.
The time and date sit in two windows cut into the big outer ring (`Windows.java`); no internet shows there as OFFLINE.
The A slips a little while a ring turns and tears apart when something opens and every 15 minutes (`Stage.surge`).
After 25 seconds without a key all rings drift as on the desktop; a key swings them back.
The first two plates of the inner ring, Music and Effects, switch the home screen's sounds on and off with OK (red line = on). Music is always at the top when home opens: Down, Down, OK.
System > Options stops the rings and brings hidden apps back.

| File | What it does |
|---|---|
| `src/tv/rigel/home/Home.java` | Remote control, menus, HDMI inputs |
| `src/tv/rigel/home/Stage.java` | The three rings together, idle drift, the logo in the middle |
| `src/tv/rigel/home/Wheel.java` | One ring: how it turns and draws |
| `src/tv/rigel/home/Plates.java` | Bends app pictures and names into ring plates |
| `src/tv/rigel/home/Apps.java` | Installed apps, their order, hidden apps |
| `src/tv/rigel/home/Rings.java`, `res/raw/rings.frag` | The ring clock underneath (960x540, 30 pictures a second; formulas from the desktop's RingClock.qml) |
| `src/tv/rigel/home/Sounds.java`, `sounds.py` | Plays the sounds; makes them |
| `src/tv/rigel/home/Tile.java` | Buttons in the menus |
| `old-list-layout/` | Version 1.1 with rows of tiles, not built |

`logo.svg` and `icon.svg` are the A; after a change: `rsvg-convert -w 560 logo.svg -o res/drawable-nodpi/logo.png` (icon: `-w 192`).
The package is still called `tv.rigel.home`: a new one would be a different app and lose its settings.

`keys/` (made by `build.sh`) holds the signing key and is not in git. Without it Android refuses updates and the app
has to be removed first. The Android tools are in `~/.local/lib/android-sdk`.

## Start-up

`Power.java` goes to the home screen while the TV is off, so that it always wakes up on AsheronTV and plays the start-up
(`Home.greet`, `Stage.act`; speed: `PACE` and `HOLD` in `Stage.java`). It needs SYSTEM_ALERT_WINDOW, which `install.sh` grants.
Not when only the screensaver ends: then the app behind it comes back. Any key skips the start-up; Options > Play the start-up shows it again.
The maker's own logo at a cold start cannot be replaced without root.

## Screensaver

Starts after 5 minutes without a key (`install.sh` sets that). An 80s arcade game that plays itself: `Game.java` (the whole game, 320x180 pixels, no Android in it,
so it can be run and tested on the PC), `Tube.java` (shows it with the dark lines of an old tube, keeps the high score), `Saver.java` (the screensaver itself). Three stages, then the title again; it can lose.
Against burn-in: mostly black, dimmer from 10 PM to 7 AM, and the score line changes place every 8 seconds. Earlier versions are in `old-screensaver/` (ring, 3D battle).
The ten bars on the outer ring count down to it: they fill one after the other (30 seconds each at 5 minutes), and any key empties them.
They follow the TV's own screen-off time (`Rings.sleepAfter`, `bars` in `rings.frag`); the ring glides to a fixed place so the bars can always be read.
The TV's settings from before are in `tv-before.txt`; `./install.sh undo` puts them back.

## Arcade: the game to play yourself

The plate "Arcade" on the app ring opens `Play.java`: the screensaver's game with the remote. It is part of this app (`Apps.PLAY`), so its menu has no App info or Uninstall.
Arrows steer, OK starts. The ship fires by itself, because many remotes send only one key at a time; tapping OK fires faster.
Back, Menu or Play/Pause pauses, Back again quits. After 5 minutes without a key the screensaver comes as usual and the game waits in its pause.
Five stages: First contact, The trench, Rock storm, The armada, Last stand (`name`, `waves`); a cleared stage gives a ship back, up to 5.
Differences from the screensaver (`mine` in `Game.java`): 5 stages instead of 3 with a gentler climb (`hard`), 5 ships instead of 3, slower shots (`EASY`), a steady score line behind the ships, its own high score (`playBest`).
The picture on the plate is `res/drawable-nodpi/arcade.png`.

## Sounds

`python3 sounds.py` makes them all into `res/raw` (needs numpy), then `./build.sh`. `Sounds.java` plays them; how loud each one is stands there (`THEME`, `NOTCH`, `SHIFT`, `LOUD`).
Home screen: a quiet choir theme (own melody, 32 seconds, two files for left and right because SoundPool takes 1 MB each), a thud, scraping teeth and a clank for each plate that comes to the top, a falling bolt when changing rings: dark metal, made with the chip.
Bigger rings sound lower.
The ships on the outermost ring have the arcade's sounds, far away (`FAR` in `Sounds.java`): only while they are on the screen, and from their side. The Effects switch counts for them too.
The theme fades out when home is left, and while another app plays music. The screensaver is silent.
Arcade: the theme on the title, then `battle.wav` (23 seconds, the same melody twice as grim; `Game.music`), silence under the fanfares. The Music switch of the home screen counts here too.
The ship's gun is the turning ring, cut short; the enemy's is a snarl. All chip sounds (pulse waves, stepped triangle, noise). `Game.java` only notes what there was to hear (`heard`), `Tube.java` passes it on; the screensaver's game throws it away.

## The app ring

It has as many places as there are visible apps (4 to 12, `Stage.fit`), so they always fill the circle. With more than 12 they change over at the bottom.

## The outermost ring

Two rails with a sunken track between them, drawn in `rings.frag` (`plate`, `GAP`), geared to the outer ring and turning the other way. In the track a small war goes on:
`Chase.java` is the game (no Android in it, so it can be run on a PC), `Rim.java` draws it at 30 pictures a second with the ships from `Game.java`.
It waits for the start-up to end, and "Stop the rings" in the options empties the track. It takes no keys.
