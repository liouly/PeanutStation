"""The fork's sync checks run on every normal unittest discovery."""
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'scripts'))
import station_check as check


class StationCheck(unittest.TestCase):
    def test_current_integration(self):
        features = json.loads((check.ROOT / check.FEATURES).read_text(encoding='utf-8'))
        self.assertGreaterEqual(len(features), 9)
        self.assertEqual(list(check.feature_errors(check.ROOT, features)), [])
        check.checked_catalogs()

    def test_removed_feature(self):
        with tempfile.TemporaryDirectory() as tmp:
            file = Path(tmp) / check.JAVA / 'Home.java'
            file.parent.mkdir(parents=True)
            file.write_text('// showLibrary();\n', encoding='utf-8')
            errors = list(check.feature_errors(Path(tmp), {'Home': {'Home.java': ['showLibrary(']}}))
            self.assertEqual(len(errors), 1)
            self.assertIn('showLibrary', errors[0])

    def test_new_locale_and_split_catalog(self):
        with tempfile.TemporaryDirectory() as tmp:
            res = Path(tmp)
            for name in ('values', 'values-zh-rCN', 'values-b+fr+CA', 'values-night'):
                folder = res / name
                folder.mkdir()
                (folder / 'strings.xml').write_text('<resources><string name="a">A</string></resources>')
                if name != 'values-night':
                    (folder / 'more.xml').write_text('<resources><string name="b">%1$d %2$s</string></resources>')
            legacy = res / 'values/legacy_ui.xml'
            legacy.write_text('<resources><array name="legacy_ui"><item>@string/a</item></array></resources>')
            local = res / 'values-b+fr+CA/more.xml'
            local.write_text('<resources><string name="b">%2$s %1$d</string></resources>')
            self.assertEqual(len(check.checked_catalogs(res)[0]), 3)
            for text, problem in [('<resources/>', 'missing'), ('<string name="b">%1$s %2$s</string>', 'format'),
                                  ('<string name="a">duplicate</string>', 'duplicate')]:
                local.write_text('<resources>' + text + '</resources>')
                with self.assertRaisesRegex(ValueError, problem):
                    check.checked_catalogs(res)

    def test_review_categories(self):
        path = 'app/src/main/java/dev/peanuts/ui/PUi.java'
        lines = [(path, 4, '-', 'static void label(String s) {'),
                 (path, 5, '-', 'view.setText("Old label");'),
                 (path, 5, '+', 'view.setText("New label");'),
                 (path, 6, '+', 'view.setTextColor(0xff123456);'),
                 (path, 7, '+', 'view.setOnClickListener(v -> go());'),
                 (path, 8, '+', 'new TextView(a);'),
                 ('app/src/main/res/values/extra.xml', 9, '-', '<string name="old">Text</string>')]
        items = list(check.reviews(lines, {'Old label'}))
        self.assertEqual([item.split()[0] for item in items],
                         ['API', 'LEGACY', 'TEXT', 'COLOR', 'FEEDBACK', 'CONTROL', 'TRANSLATION'])
        self.assertIn(path + ':5', items[2])
        self.assertFalse(list(check.reviews([(path, 3, '+', 'PUi.small(a, "Old label");')], {'Old label'})))

    def test_tracked_and_untracked_diff(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'New.java').write_text('new Button(a);\n')
            diff = ('diff --git a/Old.java b/Old.java\n--- a/Old.java\n+++ b/Old.java\n'
                    '@@ -2 +2,2 @@\n-old\n+first\n+second\n')
            with patch.object(check, 'git', side_effect=['abcdef', diff, 'New.java\0']):
                self.assertEqual(list(check.changes(root, 'HEAD')), [
                    ('Old.java', 2, '-', 'old'), ('Old.java', 2, '+', 'first'),
                    ('Old.java', 3, '+', 'second'), ('New.java', 1, '+', 'new Button(a);')])
            with self.assertRaises(ValueError):
                list(check.changes(root, 'missing-revision'))

    def test_console_profiles(self):
        source = (check.ROOT / check.JAVA / 'ui/StationTheme.java').read_text(encoding='utf-8')
        for constant, layout, palette in [('NS', 'NS', 'WHITE'), ('NS_DARK', 'NS', 'BLACK'), ('PS5', 'STATION', 'STATION')]:
            profile = source.split('Themes.' + constant + ',', 1)[1].split(')', 1)[0]
            self.assertIn(f'Layout.{layout}, Audio.{layout}, Look.Palette.{palette}', profile)
        self.assertIn('Layout.DEFAULT, Audio.DEFAULT, Look.Palette.CLASSIC', source)
        self.assertIn('return UPSTREAM;', source)
