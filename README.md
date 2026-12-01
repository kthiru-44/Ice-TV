# Ice-TV

![Ice-TV home screen on a Sony BRAVIA: a large centred clock over a bridge wallpaper, with a frosted-glass app dock](docs/home.jpg)

A small, fast home screen for Android TV and Google TV: rotating wallpapers, a large centred clock and one
dock, styled with Material colours taken from each wallpaper. Plain Java with no libraries or WebView.

## What you get

- **Home screen:** frosted-glass dock, Google Sans Flex clock, light or dark theme per wallpaper.
- **Little idle work:** only the clock tick and the wallpaper change. Wallpaper rotation stops while another app is in front.
- **Remote buttons** (per TV model): send Home to the dock, Input to your set-top box, and spare app buttons to apps you choose.

## Layout

| Path | Holds | Who edits it |
|---|---|---|
| `core/` | Launcher, button redirect engine, button stand-in app. No TV model, no personal choices. | Maintainers only |
| `tvs/<model>/` | What is specific to one TV model: screens to redirect, stand-ins, debloat list, quirks | Anyone adding or fixing that TV |
| `users/<name>/` | Dock apps, wallpapers, colours, button targets | That user |
| `build.py`, `tools/` | Build, install, debloat, wallpaper colours | Maintainers only |

AI agents: read [AGENTS.md](AGENTS.md) before changing anything.

## Build and install

You need a JDK, the Android SDK (`build-tools;34.0.0`, `platforms;android-28`), `adb` and Python 3.
On the TV, turn on developer options and network (or USB) debugging, then accept the prompt for your computer.
The launcher needs Android 9 or newer.

```sh
export JAVA_HOME=/path/to/jdk ANDROID_HOME=/path/to/android-sdk
./build.py sony-bravia-vu3 default
tools/install.py sony-bravia-vu3 default <tv-ip>:5555
```

To remove it:

```sh
tools/install.py sony-bravia-vu3 default <tv-ip>:5555 --uninstall
```

The first build creates a signing key in `keys/`. **Keep it, and don't commit it:** Android only accepts an
update signed with the same key. Without it you must uninstall before installing again.

## Make it yours

Copy the default profile and edit the copy:

```sh
cp -r users/default users/yourname
```

In `users/yourname/user.json`:

- `dock`: apps in order, by package name (`adb shell pm list packages`). `@tv` opens the HDMI box, `@settings` opens Settings.
  Apps that aren't installed are skipped. About 11 tiles fit across the screen.
- `buttons`: where a remote button goes, using the ids in the TV's `tv.json`. Remove a line to leave that button alone.
- `rotateSeconds`: time per wallpaper.
- `wallpapers`: put 1920x1080 JPEGs in `users/yourname/wallpapers/`, add one entry each, and record their credits.
  With [matugen](https://github.com/InioX/matugen) installed, this prints an entry (add `--light` for bright photos):

```sh
tools/palette.py users/yourname/wallpapers/13.jpg --light
```

## Supported TVs

| Profile | TV | Notes |
|---|---|---|
| [`sony-bravia-vu3`](tvs/sony-bravia-vu3/README.md) | Sony BRAVIA VU3, Android 14 | The only one tried on real hardware |

## Licence

The code is under the [MIT License](LICENSE). Third-party fonts, photos and the README screenshot are not covered
by it; their licences and owners are listed in [NOTICE.md](NOTICE.md).
