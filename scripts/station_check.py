"""Check Station integration points and list Android UI changes since a pre-sync commit."""
import argparse
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'tools'))
from station_catalog import checked_catalogs

JAVA = Path('app/src/main/java/dev/peanuts')
FEATURES = Path('scripts/station_features.json')
UI = re.compile(
    r'\b(?:set(?:Text|Title|Message|Hint|ContentDescription|Summary|ContentTitle|ContentText|'
    r'PositiveButton|NegativeButton|NeutralButton)|drawText|makeText|button|label|row|title|'
    r'text|small|heading|subtitle|Setting|Row|toast|snack|hint|chip|action)\s*\(')
COLOR = re.compile(r'\b(?:0x[\da-f]{8}|Color\.(?:rgb|argb|parseColor|[a-z]+))\b|#[\da-f]{6,8}\b', re.I)
CONTROL = re.compile(r'\b(?:new\s+(?:TextView|Button|EditText|AlertDialog\.Builder)|extends\s+\w*(?:View|Activity|Dialog)|drawText\s*\()')
INTERACTION = re.compile(r'\b(?:setOn(?:Click|LongClick|Touch|Key)Listener|onKeyDown|onTouchEvent)\s*\(')
LITERAL = re.compile(r'"((?:\\.|[^"\\])*)"')
SIGNATURE = re.compile(r'^(?:(?:public|protected|static|final|synchronized)\s+)*[\w<>,.?\[\]]+\s+\w+\([^;]*?\)\s*\{')
RESOURCE = re.compile(r'<string\s+name="([^"]+)"')
ADAPTERS = {'Themes.java', 'PUi.java', 'AppLanguage.java', 'ThemeParts.java', 'Sounds.java',
            'MenuFeel.java', 'Look.java', 'Library.java', 'StationTheme.java', 'UiWords.java'}


def feature_errors(root, features):
    for group, files in features.items():
        for name, anchors in files.items():
            path = JAVA / name if name.endswith('.java') else Path(name)
            if not (root / path).is_file():
                yield f'{group}: missing {path}'
                continue
            source = (root / path).read_text(encoding='utf-8')
            source = re.sub(r'/\*.*?\*/|<!--.*?-->|^\s*//[^\n]*', '', source, flags=re.S | re.M)
            for anchor in anchors:
                if anchor not in source:
                    yield f'{group}: {path} missing {anchor!r}'


def git(root, *args):
    result = subprocess.run(['git', *args], cwd=root, capture_output=True, encoding='utf-8', check=False)
    if result.returncode:
        raise ValueError(result.stderr.strip() or 'git command failed')
    return result.stdout


def changes(root, base):
    commit = git(root, 'rev-parse', '--verify', '--end-of-options', base + '^{commit}').strip()
    paths = ['app/src/**/*.java', 'app/src/**/*.kt', 'app/src/**/*.xml',
             ':!app/src/jvmtest/**', ':!app/src/test/**', ':!app/src/androidTest/**']
    patch = git(root, 'diff', '--no-ext-diff', '--no-color', '--no-renames', '-U0', commit, '--', *paths)
    old = new = 0
    path = ''
    for line in patch.splitlines():
        if line.startswith('diff --git '):
            path = ''
        elif not path and line.startswith('--- a/'):
            path = line[6:].rstrip()
        elif not path and line.startswith('+++ b/'):
            path = line[6:].rstrip()
        elif match := re.match(r'@@ -(\d+)(?:,\d+)? \+(\d+)', line):
            old, new = map(int, match.groups())
        elif path and line.startswith('-'):
            yield path, old, '-', line[1:]
            old += 1
        elif path and line.startswith('+') and not line.startswith('+++ b/'):
            yield path, new, '+', line[1:]
            new += 1
    for path in git(root, 'ls-files', '-z', '--others', '--exclude-standard', '--', *paths).split('\0'):
        if path:
            for number, line in enumerate((root / path).read_text(encoding='utf-8').splitlines(), 1):
                yield path, number, '+', line


def reviews(changeset, known):
    lines = list(changeset)
    labels, signatures, translations = set(), set(), set()
    for path, _, sign, line in lines:
        if sign != '+':
            continue
        if '/values-zh-rCN/' in path:
            translations.update(RESOURCE.findall(line))
        if UI.search(line):
            labels.update((path, text) for text in LITERAL.findall(line))
        if match := SIGNATURE.match(line.strip()):
            signatures.add((path, match.group()))
    for path, number, sign, line in lines:
        name = Path(path).name
        code = line.strip()
        if not code or code.startswith(('//', '/*', '*', '<!--')):
            continue
        location = f'{path}:{number}'
        if sign == '-':
            if name in ADAPTERS and (match := SIGNATURE.match(code)) and (path, match.group()) not in signatures:
                yield f'API {location} removed or changed: {match.group()}'
            if '/values/' in path:
                for key in RESOURCE.findall(code):
                    if key not in translations:
                        yield f'TRANSLATION {location} review Chinese for {key}'
            if name == 'legacy_ui.xml' and '@string/' in code:
                yield f'LEGACY {location} removed mapping: {code}'
            elif path.endswith(('.java', '.kt')) and UI.search(code):
                for text in LITERAL.findall(code):
                    if text in known and (path, text) not in labels:
                        yield f'LEGACY {location} check old label: {text}'
            continue
        if path.endswith('.xml'):
            if '/values-zh-rCN/' in path and RESOURCE.search(code):
                value = re.sub(r'<[^>]*>|%\d+\$[a-z]', '', code)
                if re.search('[A-Za-z]{3}', value) and not re.search(r'[\u3400-\u9fff]', value):
                    yield f'TRANSLATION {location} check untranslated text: {value}'
            if re.search(r'android:(text|title|hint|contentDescription)="[a-zA-Z]', code):
                yield f'TEXT {location} {code}'
            if '/layout' in path and COLOR.search(code):
                yield f'COLOR {location} {code}'
            continue
        if UI.search(code):
            for text in LITERAL.findall(code):
                if re.search('[a-zA-Z]{2}', text) and (text not in known or 'drawText(' in code):
                    yield f'TEXT {location} {text}'
        if CONTROL.search(code):
            yield f'CONTROL {location} {code}'
        if INTERACTION.search(code):
            yield f'FEEDBACK {location} {code}'
        if (name not in {'StationTheme.java', 'Look.java', 'ThemeParts.java'}
                and ('/ui/' in path or '/ingame/' in path or re.search('Color|Paint|Background', code))
                and COLOR.search(code)):
            yield f'COLOR {location} {code}'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument('--base', default='HEAD', help='last local commit before integrating upstream')
    scope.add_argument('--no-diff', action='store_true', help='only check current resources and entry points')
    parser.add_argument('--strict', action='store_true', help='also fail on manual review items')
    args = parser.parse_args()
    try:
        features = json.loads((ROOT / FEATURES).read_text(encoding='utf-8'))
        errors = list(feature_errors(ROOT, features))
        catalogs, legacy = checked_catalogs()
        en = catalogs['values']
        findings = [] if args.no_diff else list(reviews(changes(ROOT, args.base), {en[k] for k in legacy}))
    except (OSError, ValueError, ET.ParseError, KeyError) as exc:
        print(f'ERROR {exc}', file=sys.stderr)
        return 1
    for error in errors:
        print('ERROR', error)
    for finding in findings:
        print('REVIEW', finding)
    print(f'{len(catalogs)} catalogs, {len(en)} strings, {len(legacy)} legacy labels, '
          f'{len(features)} feature groups, {len(errors)} errors, {len(findings)} review items')
    return int(bool(errors or (args.strict and findings)))


if __name__ == '__main__':
    sys.exit(main())
