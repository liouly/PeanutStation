"""Supply Android string IDs and the actual translations to plain Java tests."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'tools'))
from station_catalog import RES, catalog, checked_catalogs

__all__ = ['RES', 'catalog', 'resource_source']


def resource_source(directory):
    catalogs, legacy = checked_catalogs()
    en, zh = catalogs['values'], catalogs['values-zh-rCN']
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
