"""Read the app's Android string resources for sync checks and plain Java tests."""
import re
import xml.etree.ElementTree as ET
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / 'app/src/main/res'
LOCALE = re.compile(r'values-(?:[a-z]{2,3}(?:-r[A-Z]{2})?|b\+[a-z]{2,3}(?:\+[A-Za-z0-9]+)*)')


def catalog(folder, res=RES):
    result = {}
    for path in sorted((res / folder).glob('*.xml')):
        for element in ET.parse(path).findall('string'):
            if element.get('translatable') == 'false':
                continue
            key = element.attrib['name']
            value = ''.join(element.itertext()).strip('"').replace("\\'", "'").replace(r'\n', '\n')
            if key in result or not value:
                raise ValueError(f'{path.name} ({folder}): duplicate or empty string {key}')
            result[key] = value
    return result


def arguments(value):
    # Formatter numbers ordinary (unindexed) arguments independently of explicit indexes.
    args = []
    implicit = 0
    for index, conversion in re.findall(
            r'%(?:(\d+)\$)?[-#+0,(]*\d*(?:\.\d+)?([tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaA])', value.replace('%%', '')):
        if not index:
            implicit += 1
        args.append((int(index or implicit), conversion.lower()))
    return sorted(args)


def checked_catalogs(res=RES):
    en = catalog('values', res)
    if not en or not (res / 'values-zh-rCN/strings.xml').is_file():
        raise ValueError('Missing default or Simplified Chinese catalog')
    catalogs = {'values': en}
    for folder in sorted(res.glob('values-*')):
        if not LOCALE.fullmatch(folder.name) or not (folder / 'strings.xml').is_file():
            continue
        local = catalog(folder.name, res)
        if en.keys() != local.keys():
            raise ValueError(f'{folder.name}: missing {sorted(en.keys() - local.keys())}, '
                             f'extra {sorted(local.keys() - en.keys())}')
        for key in en:
            if arguments(en[key]) != arguments(local[key]):
                raise ValueError(f'{folder.name}: format arguments differ for {key}')
        catalogs[folder.name] = local
    array = ET.parse(res / 'values/legacy_ui.xml').find("array[@name='legacy_ui']")
    if array is None or not len(array):
        raise ValueError('Missing legacy_ui array')
    legacy = [(e.text or '').strip().removeprefix('@string/') for e in array.findall('item')]
    seen = set()
    for key in legacy:
        if key not in en or en[key] in seen:
            raise ValueError(f'Missing or duplicate legacy title at {key}')
        seen.add(en[key])
    return catalogs, legacy
