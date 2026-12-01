# Sony BRAVIA VU3 (Google TV, Android 14, 2 GB RAM)

## Remote buttons

| Button | Factory behaviour | With this profile |
|---|---|---|
| Home | Opens Google TV Home, even when another home app is set | Google TV Home appears, then switches to the dock |
| Input | Sony's input picker | Picker appears, then switches to the connected HDMI box |
| Bravia Core (`braviaCore`) | Opens Bravia Core | FanCode in the default profile |
| Hotstar (`hotstar`) | Looks for Disney+ | JioHotstar in the default profile |
| Netflix, Prime Video, YouTube | Their own apps | Unchanged |

## Known limitations

- **Google TV Home shows briefly** after a restart, and may flash when Home is pressed. Brief flashes of the
  input picker or Bravia Core are also possible. Bravia Core may reappear once a few seconds later and is redirected again.
- **Google TV's profile chooser** can be opened by Google TV Home on the way to the dock. In one test run soon after
  a restart it was still in front after 6 seconds; four repeats ended on the dock. It is deliberately not redirected,
  so that choosing a profile stays possible.
- The Hotstar stand-in was tested by opening it from a computer; confirm the physical button on your TV.

## Rules learnt on this TV (don't undo them)

1. **Never filter key events** (`canRequestFilterKeyEvents`). It stops a held volume button from repeating,
   although the volume keys never reach the service. Use window events only.
2. **Keep Google TV Home** (`com.google.android.apps.tv.launcherx`) enabled. Sony's `com.realtek.advancesetting`
   launches the remote's app buttons by sending a broadcast to a receiver inside it, so disabling or
   force-stopping it is expected to break those buttons. It was also seen re-opening itself, and it stays in memory.
3. **Keep Bravia Core** (`com.sonypicturescore`) enabled if you remap its button. The firmware handles that key
   itself and can only open this app.
4. **The Hotstar button is hard-coded** to the package `com.disney.disneyplus`. The stand-in is a tiny local app
   with that package name that opens your chosen app. It blocks installing the real Disney+ until removed.
   Build it for your own TV; don't distribute the APK.

## Debloat (optional)

```sh
tools/debloat.py sony-bravia-vu3 <tv-ip>:5555          # lists packages and asks first
tools/debloat.py sony-bravia-vu3 <tv-ip>:5555 --undo
```

Read [`debloat.txt`](debloat.txt) first: it turns off voice search, ambient mode, text-to-speech, TalkBack and
AirPlay, among other things. What it disabled is recorded in `state/`, which `--undo` reads.
Sony's `com.sony.dtv.applicationdisabler` has re-enabled some packages on the test TV; run it again if that happens.
The package list is the one applied to the test TV, but `tools/debloat.py` itself has not been run against a TV yet.
