"""Every product and field must survive APK asset generation, including unmapped products."""
import gzip
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class TitleDBTest(unittest.TestCase):
    def test_regional_snapshots(self):
        root = Path(__file__).resolve().parents[2]
        source = root / 'android/app/src/peanuts/titledb'
        with tempfile.TemporaryDirectory() as out:
            subprocess.run([sys.executable, root / 'peanuts/scripts/titledb.py', source, out], check=True)
            for region in ('HK.zh', 'US.en'):
                with gzip.open(source / (region + '.json.gz'), 'rt', encoding='utf-8') as stream:
                    expected = json.load(stream)
                self.assertTrue(expected)
                for bucket in (Path(out) / region).glob('*.json'):
                    for product, item in json.loads(bucket.read_text(encoding='utf-8')).items():
                        title = item.get('id')
                        self.assertEqual(bucket.stem, title[4:6].upper() if title else 'unmapped')
                        self.assertEqual(expected.pop(product), item)
                self.assertEqual(len(expected), 0)
