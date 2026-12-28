"""Supply Android string IDs and the actual translations to plain Java tests."""
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / 'app/src/main/res'


def catalog(folder):
    result = {}
    for element in ET.parse(RES / folder / 'strings.xml').findall('string'):
        key = element.attrib['name']
        if key in result or not element.text:
            raise AssertionError(f'{folder}: duplicate or empty string {key}')
        result[key] = element.text.strip('"').replace("\\'", "'").replace(r'\n', '\n')
    if folder == 'values':
        ingame = ET.parse(RES / folder / 'peanuts_ingame.xml')
        result['cheats_on'] = ingame.find("string[@name='cheats_on']").text
    return result


def resource_source(directory):
    en, zh = catalog('values'), catalog('values-zh-rCN')
    if en.keys() != zh.keys():
        raise AssertionError(f'Missing translation: {en.keys() ^ zh.keys()}')
    for key in en:
        params = r'%(\d+)\$\d*(?:\.\d+)?([dsf])'
        if sorted(re.findall(params, en[key])) != sorted(re.findall(params, zh[key])):
            raise AssertionError(f'Format arguments differ for {key}')
    legacy = [e.text.removeprefix('@string/') for e in ET.parse(RES / 'values/legacy_ui.xml').findall('array/item')]
    if len({en[k] for k in legacy}) != len(legacy):
        raise AssertionError('Legacy titles must be unique')
    target = Path(directory) / 'R.java'
    lines = ['package dev.peanuts.app;', 'public final class R {', 'public static final class string {']
    lines.extend(f'public static final int {k} = {i};' for i, k in enumerate(en))
    lines += ['}', 'public static final int[] LEGACY = {' + ','.join('string.' + k for k in legacy) + '};']
    for name, strings in [('EN', en), ('ZH', zh)]:
        lines.append(f'public static final String[] {name} = load{name}();')
        lines.append('private static String[] load' + name + '() { return new String[] {' +
                     ','.join(json.dumps(strings[k], ensure_ascii=False) for k in en) + '}; }')
    target.write_text('\n'.join(lines + ['}']), encoding='utf-8')
    return target
