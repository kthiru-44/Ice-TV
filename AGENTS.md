# Instructions for AI agents

Follow these when changing this repository.

## 1. Do not modify the core

`core/`, `build.py` and `tools/` are shared by every TV and every user. **Don't edit them to support a TV
model or to satisfy a personal preference.**

| The request | Where it goes |
|---|---|
| Dock apps, order, labels, rotation time, wallpapers, colours, button targets | `users/<name>/` |
| A new TV model or brand, its screen names, button quirks, stand-ins, debloat list | `tvs/<brand-model>/` |

- Never edit another user's folder. For a new user, copy `users/default` to `users/<name>`. Change `users/default`
  only if the maintainer asks.
- One folder per TV model, named `<brand>-<model>` (`sony-bravia-vu3`, `tcl-...`, `xiaomi-...`). Never add one
  brand's package or class names to another profile, to `core/`, or as a fallback in code.
- Don't copy `core/` into a profile folder to change it there.

If something truly can't be done with `tv.json` or `user.json`: **stop, explain why, and ask the maintainer.**
With their approval, a core change must be generic (a new config option with a default that keeps existing
profiles working), contain no brand, model, package or personal values, and be listed in the change description.
(`com.icetv.*` names and the Android `com.android.tv` fallback are the core's own.)

## 2. Adding a TV

Create `tvs/<brand-model>/` with `tv.json`, `README.md` and, if wanted, `debloat.txt`. In `tv.json`:

- `redirects[]`: `id`, `package`, optional `screen` (activity class), `action`, optional `debounceMs`.
  `action` is `dock`, `input` or `app`. For `app`, the user's `buttons[id]` names the target; without it the rule is dropped.
- `standIns[]`: `id`, `package`, `label`. Built only if the user's `buttons[id]` is set. Only for a package that
  is **not** installed on that TV and that a hard-coded button opens.

Find screen names on the real TV (`adb logcat` while pressing the button, look for `ActivityTaskManager: START`).
**Don't copy another model's values and assume they work.**

## 3. Safety on a real TV

- Ask before disabling or uninstalling anything. Prefer `pm disable-user` (reversible) over uninstalling.
- Never disable the stock launcher or setup app without first checking what depends on them, and telling the user.
- Don't filter key events in the remote helper (see the Sony profile for what it broke).
- Keep existing accessibility services when changing that setting.
- Network `adb` can drop mid-command: reconnect and verify the state; don't assume a command ran.
- `adb shell input keyevent` doesn't take the same path as the physical remote on every TV. Don't report a
  button as working until someone has pressed it.

## 4. Performance

The launcher must stay light: no libraries, WebView, background service of its own, polling, or continuous
animation. Report a speed or memory gain only if you measured it, and say how.

## 5. Never commit

Signing keys, APKs, `state/`, logs, screenshots (except the README picture in `docs/`, checked for private details), device addresses, serial numbers, account names, or
decompiled vendor code. Add wallpapers or fonts only when their licence allows redistribution, and credit them.

## 6. Before finishing

Run `./build.py <tv> <user>` for every profile you touched (and `users/default` after any approved core change),
check `git status` and the diff, and say what was and wasn't tested on a real TV.
