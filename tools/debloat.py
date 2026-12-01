#!/usr/bin/env python3
"""Disables the packages in tvs/<tv>/debloat.txt (reversible), or re-enables what it disabled.

    tools/debloat.py <tv> <ip:port>          # asks before changing anything
    tools/debloat.py <tv> <ip:port> --undo
"""
import pathlib, sys
from install import ROOT, adb


def main():
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    tv, serial = sys.argv[1:3]
    record = ROOT / 'state' / ('%s-%s.disabled' % (tv, serial.replace(':', '_')))

    if sys.argv[3:] == ['--undo']:
        for name in record.read_text().split():
            print(adb(serial, 'shell', 'pm enable ' + name, check=False))
        record.unlink()
        return

    listed = [l.strip() for l in (ROOT / 'tvs' / tv / 'debloat.txt').read_text().splitlines()
              if l.strip() and not l.startswith('#')]
    enabled = {l.split(':', 1)[1] for l in adb(serial, 'shell', 'pm list packages -e').splitlines()}
    todo = [name for name in listed if name in enabled]
    if not todo:
        return print('nothing to disable')
    print('\n'.join(todo))
    if input('Disable these %d packages? [y/N] ' % len(todo)).lower() != 'y':
        return
    record.parent.mkdir(exist_ok=True)
    for name in todo:
        # written before the change, so --undo works even if the connection drops part way
        with record.open('a') as f:
            f.write(name + '\n')
        print(adb(serial, 'shell', 'pm disable-user --user 0 ' + name, check=False))


if __name__ == '__main__':
    main()
