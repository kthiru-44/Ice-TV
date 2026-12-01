#!/usr/bin/env python3
"""Prints the user.json entry for a wallpaper, using matugen (Material 3 colours).

    tools/palette.py users/<name>/wallpapers/13.jpg [--light]
"""
import json, pathlib, subprocess, sys

if len(sys.argv) < 2:
    sys.exit(__doc__)
image, light = sys.argv[1], '--light' in sys.argv
mode = 'light' if light else 'dark'
raw = subprocess.check_output(['matugen', 'image', image, '-m', mode, '-t', 'scheme-content',
                               '--dry-run', '-j', 'hex', '--source-color-index', '0'], stderr=subprocess.DEVNULL)
colors = json.loads(raw)['colors']
names = {'primary': 'primary', 'clock': 'on_primary_fixed_variant' if light else 'primary_fixed',
         'container': 'primary_container', 'onContainer': 'on_primary_container',
         'surface': 'surface_container', 'onSurface': 'on_surface'}
entry = {'file': pathlib.Path(image).name, 'light': light}
entry.update({key: colors[name][mode]['color'].upper() for key, name in names.items()})
print(json.dumps(entry))
