"""Package complete regional TitleDB snapshots in small, independently readable buckets."""
import gzip
import json
from pathlib import Path
import re
import sys


def split(source, dest):
    with gzip.open(source, 'rt', encoding='utf-8') as stream:
        entries = json.load(stream)
    buckets = {}
    for product, item in entries.items():
        if item.get('key'):
            raise ValueError('Only public metadata is allowed')
        title = item.get('id') or ''
        bucket = title[4:6].upper() if re.fullmatch('[a-fA-F0-9]{16}', title) else 'unmapped'
        buckets.setdefault(bucket, {})[product] = item
    dest.mkdir(parents=True, exist_ok=True)
    for stale in dest.glob('*.json'):
        if stale.stem not in buckets:
            stale.unlink()
    for bucket, items in buckets.items():
        with (dest / (bucket + '.json')).open('w', encoding='utf-8') as stream:
            json.dump(items, stream, ensure_ascii=False, separators=(',', ':'))


if __name__ == '__main__':
    for region in ('HK.zh', 'US.en'):
        split(Path(sys.argv[1]) / (region + '.json.gz'), Path(sys.argv[2]) / region)
