# Rebuilds the two slim fonts in assets/ from the fonts installed on this laptop.  Usage: python3 fonts.py
import glob, io, os
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from fontTools import subset

def cut(font, unicodes, out):
    buf = io.BytesIO(); font.save(buf); buf.seek(0); font = TTFont(buf)   # reload: instancer output is lazy
    o = subset.Options(); o.layout_features = ['kern', 'liga', 'tnum', 'case']; o.notdef_outline = True
    s = subset.Subsetter(o); s.populate(unicodes=unicodes); s.subset(font); font.save(out)

text = TTFont(glob.glob(os.path.expanduser('~/.local/share/fonts/illogical-impulse-google-sans-flex/*.ttf'))[0])
text = instancer.instantiateVariableFont(text, {'GRAD': 0, 'slnt': 0, 'wdth': 100, 'opsz': None, 'ROND': 100})
cut(text, list(range(0x20, 0x7f)) + [0xb7, 0x2013, 0x2019], 'core/launcher/assets/sans.ttf')

icons = TTFont(glob.glob('/usr/share/fonts/ttf-material-symbols-variable/*Rounded*.ttf')[0])
codes = {name: code for code, name in icons.getBestCmap().items()}
want = [codes['live_tv'], codes['settings']]
print('live_tv %04x settings %04x' % tuple(want))
icons = instancer.instantiateVariableFont(icons, {'FILL': 1, 'GRAD': 0, 'opsz': 48, 'wght': 500})
cut(icons, want, 'core/launcher/assets/symbols.ttf')
