#!/usr/bin/env python3
"""Builds the APKs for one TV profile and one user profile.

    ./build.py <tv> <user>      e.g.  ./build.py sony-bravia-vu3 default

Needs a JDK and the Android SDK (build-tools 34.0.0, platform android-28):
set JAVA_HOME and ANDROID_HOME. Output: out/<tv>--<user>/*.apk
"""
import json, os, pathlib, re, shutil, subprocess, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parent
VERSION = ('1', '1.0')
COLORS = ('primary', 'clock', 'container', 'onContainer', 'surface', 'onSurface')


def fail(message):
    sys.exit('error: ' + message)


def tool_paths():
    sdk, jdk = os.environ.get('ANDROID_HOME'), os.environ.get('JAVA_HOME')
    if not sdk or not jdk:
        fail('set ANDROID_HOME and JAVA_HOME')
    return pathlib.Path(sdk, 'build-tools/34.0.0'), pathlib.Path(sdk, 'platforms/android-28/android.jar'), pathlib.Path(jdk, 'bin')


def load(tv, user):
    tv_dir, user_dir = ROOT / 'tvs' / tv, ROOT / 'users' / user
    for f in (tv_dir / 'tv.json', user_dir / 'user.json'):
        if not f.is_file():
            fail('missing %s' % f.relative_to(ROOT))
    profile, prefs = json.loads((tv_dir / 'tv.json').read_text()), json.loads((user_dir / 'user.json').read_text())
    if not prefs.get('dock') or not prefs.get('wallpapers'):
        fail('user.json needs a dock and at least one wallpaper')
    for w in prefs['wallpapers']:
        if not (user_dir / 'wallpapers' / w['file']).is_file():
            fail('wallpaper not found: ' + w['file'])
        for key in COLORS:
            if not re.fullmatch(r'#[0-9A-Fa-f]{6}', w.get(key, '')):
                fail('%s: "%s" must be a #RRGGBB colour' % (w['file'], key))
    return profile, prefs, user_dir


def key():
    """A local signing key, created once. Never commit it: updates must be signed with the same key."""
    store = ROOT / 'keys' / 'icetv.keystore'
    if not store.exists():
        store.parent.mkdir(exist_ok=True)
        run([tool_paths()[2] / 'keytool', '-genkeypair', '-keystore', store, '-storepass', 'android', '-keypass', 'android',
             '-alias', 'icetv', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000', '-dname', 'CN=IceTV'])
    return store


def run(command):
    env = dict(os.environ, PATH=str(tool_paths()[2]) + os.pathsep + os.environ.get('PATH', ''))   # d8 needs java
    result = subprocess.run([str(c) for c in command], capture_output=True, text=True, env=env)
    if result.returncode:
        fail(result.stdout + result.stderr)


def apk(name, work, out, min_sdk):
    """work/ holds AndroidManifest.xml, src/, and optionally res/ and assets/."""
    bt, android_jar, java = tool_paths()
    tmp = work / 'tmp'
    (tmp / 'classes').mkdir(parents=True)
    link = [bt / 'aapt2', 'link', '-o', tmp / 'base.apk', '-I', android_jar, '--manifest', work / 'AndroidManifest.xml',
            '--min-sdk-version', min_sdk, '--target-sdk-version', '28',
            '--version-code', VERSION[0], '--version-name', VERSION[1]]
    if (work / 'res').is_dir():
        run([bt / 'aapt2', 'compile', '--dir', work / 'res', '-o', tmp / 'res.zip'])
        link.append(tmp / 'res.zip')
    if (work / 'assets').is_dir():
        link += ['-A', work / 'assets']
    run(link)
    run([java / 'javac', '-source', '8', '-target', '8', '-Xlint:-options', '-cp', android_jar, '-d', tmp / 'classes',
         *(work / 'src').rglob('*.java')])
    run([bt / 'd8', '--lib', android_jar, '--min-api', min_sdk, '--output', tmp, *(tmp / 'classes').rglob('*.class')])
    with zipfile.ZipFile(tmp / 'base.apk', 'a', zipfile.ZIP_DEFLATED) as z:
        z.write(tmp / 'classes.dex', 'classes.dex')
    run([bt / 'zipalign', '-f', '4', tmp / 'base.apk', tmp / 'aligned.apk'])
    target = out / (name + '.apk')
    run([bt / 'apksigner', 'sign', '--ks', key(), '--ks-pass', 'pass:android', '--key-pass', 'pass:android',
         '--out', target, tmp / 'aligned.apk'])
    print('built', target.relative_to(ROOT))


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    tv, user = sys.argv[1:]
    profile, prefs, user_dir = load(tv, user)
    out = ROOT / 'out' / ('%s--%s' % (tv, user))
    shutil.rmtree(out, ignore_errors=True)
    work = out / 'work'

    launcher = work / 'launcher'
    shutil.copytree(ROOT / 'core/launcher', launcher)
    shutil.copytree(user_dir / 'wallpapers', launcher / 'assets/wallpapers', ignore=shutil.ignore_patterns('*.txt', '*.md'))
    (launcher / 'assets/config.json').write_text(json.dumps({k: prefs[k] for k in ('rotateSeconds', 'dock', 'wallpapers') if k in prefs}))
    apk('dock', launcher, out, '28')

    rules = []
    for rule in profile.get('redirects', []):
        if rule['action'] == 'app':            # the user chooses where this button goes
            target = prefs.get('buttons', {}).get(rule['id'])
            if not target:
                continue
            rule = dict(rule, target=target)
        rules.append(rule)
    if rules:
        remote = work / 'remote'
        shutil.copytree(ROOT / 'core/remote', remote)
        (remote / 'assets').mkdir()
        (remote / 'assets/remote.json').write_text(json.dumps(rules))
        (remote / 'res/xml').mkdir()
        (remote / 'res/xml/service.xml').write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:accessibilityEventTypes="typeWindowStateChanged"\n'
            '    android:packageNames="%s"\n'
            '    android:accessibilityFeedbackType="feedbackGeneric"\n'
            '    android:notificationTimeout="0"\n'
            '    android:canRetrieveWindowContent="false"\n'
            '    android:description="@string/desc" />\n' % ','.join(sorted({r['package'] for r in rules})))
        apk('remote', remote, out, '24')

    for stand_in in profile.get('standIns', []):
        target = prefs.get('buttons', {}).get(stand_in['id'])
        if not target:
            continue
        folder = work / ('standin-' + stand_in['id'])
        shutil.copytree(ROOT / 'core/standin', folder)
        (folder / 'assets').mkdir()
        (folder / 'assets/target.txt').write_text(target)
        (folder / 'AndroidManifest.xml').write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s">\n'
            '  <application android:label="%s" android:allowBackup="false">\n'
            '    <activity android:name="com.icetv.standin.Forward" android:exported="true"\n'
            '        android:theme="@android:style/Theme.NoDisplay" android:excludeFromRecents="true" android:noHistory="true">\n'
            '      <intent-filter><action android:name="android.intent.action.MAIN" />\n'
            '        <category android:name="android.intent.category.LEANBACK_LAUNCHER" /></intent-filter>\n'
            '    </activity>\n  </application>\n</manifest>\n' % (stand_in['package'], stand_in['label']))
        apk('standin-' + stand_in['id'], folder, out, '24')
    shutil.rmtree(work)


if __name__ == '__main__':
    main()
