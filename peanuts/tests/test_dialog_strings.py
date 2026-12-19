"""Check dialog literals and localized format strings against the actual app catalog."""
import base64
from pathlib import Path
import re
import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET

from ui_resources import RES, catalog, resource_source

HERE = Path(__file__).resolve().parent


def untranslated(roots, known):
    lines = subprocess.check_output(['java', HERE / 'DialogStrings.java', *roots], text=True)
    for line in lines.splitlines():
        location, joined, payload = line.split('\t')
        value = base64.b64decode(payload).decode()
        if not re.search('[a-zA-Z]', value) or value in {'Link Play'}:
            continue
        if joined == 'false' and value in known:
            continue
        yield f'{location} {value!r}'


class DialogStringsTest(unittest.TestCase):
    def test_catalog(self):
        with tempfile.TemporaryDirectory() as directory:
            resource_source(directory)
        en, zh = catalog('values'), catalog('values-zh-rCN')
        for key in en:
            if key.startswith(('dialog_', 'dlg_', 'game_way_')):
                if re.search('[a-zA-Z]', re.sub(r'%[1-9]\d*\$[ds]', '', en[key])):
                    self.assertRegex(zh[key], r'[\u4e00-\u9fff]', key)
                for text in (en[key], zh[key]):
                    self.assertNotIn('%', re.sub(r'%[1-9]\d*\$[ds]|%%', '', text), key)

    def test_more_ways_descriptions(self):
        sheet = (RES.parent / 'java/dev/peanuts/ui/GameSheet.java').read_text(encoding='utf-8')
        reasons = re.findall(r'quietWay\("[^"]+", R\.string\.(game_way_\w+)', sheet)
        self.assertCountEqual(reasons, ['game_way_build', 'game_way_reimport', 'game_way_pack'])
        self.assertIn('String why = AppLanguage.get(a, reasonId)', sheet)
        self.assertIn('r.setContentDescription(action + "\\n" + why)', sheet)
        zh = catalog('values-zh-rCN')
        for key in reasons:
            self.assertRegex(zh[key], r'[\u4e00-\u9fff]')
        self.assertIn('.nup', zh['game_way_reimport'])
        self.assertIn('DLC', zh['game_way_reimport'])

    def test_dialog_literals(self):
        en = catalog('values')
        known = {en[e.text.removeprefix('@string/')] for e in
                 ET.parse(RES / 'values/legacy_ui.xml').findall('array/item')}
        src = RES.parents[1]
        missing = list(untranslated([src / 'main/java', src / 'ondevice/java'], known))
        self.assertFalse(missing, '\n'.join(missing))

    def test_detects_untranslated_menu(self):
        with tempfile.TemporaryDirectory() as directory:
            Path(directory, 'Example.java').write_text(
                'class Example { void show() { new Sheet(a).setTitle("Import " + game)'
                '.setItems(new String[]{"An archive", "Cancel"}, null).setPositiveButton("Proceed", null); } }',
                encoding='utf-8')
            self.assertEqual(3, len(list(untranslated([directory], {'Cancel', 'Import '}))))
