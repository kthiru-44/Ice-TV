#!/usr/bin/env python3
"""Installs a build on a TV, or removes it.  adb debugging must be on.

    tools/install.py <tv> <user> <ip:port>
    tools/install.py <tv> <user> <ip:port> --uninstall
"""
import pathlib, subprocess, sys, time

ROOT = pathlib.Path(__file__).resolve().parent.parent
SERVICE = 'com.icetv.remote/com.icetv.remote.RedirectService'
HOME = 'com.icetv.dock/.HomeActivity'


def adb(serial, *args, check=True):
    # network adb drops now and then, so reconnect before every command
    if subprocess.run(['adb', '-s', serial, 'get-state'], capture_output=True).returncode:
        subprocess.run(['adb', 'disconnect', serial], capture_output=True)
        subprocess.run(['adb', 'connect', serial], capture_output=True, timeout=20)
        time.sleep(3)
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, text=True, timeout=180, stdin=subprocess.DEVNULL)
    if check and (result.returncode or 'Failure' in result.stdout):
        sys.exit('failed: adb %s\n%s%s' % (' '.join(args), result.stdout, result.stderr))
    return result.stdout.strip()


def services(serial):
    value = adb(serial, 'shell', 'settings get secure enabled_accessibility_services')
    return [s for s in value.split(':') if s and s != 'null']


def set_services(serial, wanted):
    """Keeps other apps' accessibility services as they are."""
    if wanted:
        adb(serial, 'shell', "settings put secure enabled_accessibility_services '%s'; "
                             'settings put secure accessibility_enabled 1' % ':'.join(wanted))
    else:
        adb(serial, 'shell', 'settings delete secure enabled_accessibility_services')


def main():
    if len(sys.argv) not in (4, 5):
        sys.exit(__doc__)
    tv, user, serial = sys.argv[1:4]
    out = ROOT / 'out' / ('%s--%s' % (tv, user))
    apks = sorted(out.glob('*.apk'))
    if not apks:
        sys.exit('run ./build.py %s %s first' % (tv, user))
    others = [s for s in services(serial) if s != SERVICE]

    if sys.argv[4:] == ['--uninstall']:
        set_services(serial, others)
        import json
        profile = json.loads((ROOT / 'tvs' / tv / 'tv.json').read_text())
        for name in ['com.icetv.remote', 'com.icetv.dock'] + [
                s['package'] for s in profile.get('standIns', []) if (out / ('standin-%s.apk' % s['id'])).exists()]:
            print('uninstall', name, adb(serial, 'uninstall', name, check=False))
        adb(serial, 'shell', 'input keyevent KEYCODE_HOME')
        return

    for apk in apks:
        print('install', apk.name)
        adb(serial, 'install', '--no-incremental', '-r', str(apk))
    adb(serial, 'shell', 'cmd package compile -m speed -f com.icetv.dock')
    adb(serial, 'shell', 'cmd package set-home-activity ' + HOME)
    if (out / 'remote.apk').exists():
        set_services(serial, others)
        time.sleep(2)
        set_services(serial, others + [SERVICE])
    adb(serial, 'shell', 'am start -n ' + HOME)
    print('done')


if __name__ == '__main__':
    main()
