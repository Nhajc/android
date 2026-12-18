"""Fetch the pinned source used by prepare_data.py; no latest-branch dependency."""
import json
from pathlib import Path
from urllib.request import urlopen

root = Path(__file__).resolve().parents[2]
source = root / 'build/music-map/source'
source.mkdir(parents=True, exist_ok=True)
index = json.loads((Path(__file__).parent / 'dataset-source.json').read_text())
base = f"https://raw.githubusercontent.com/thanglequoc/vietnamese-provinces-database/{index['commit']}/"
for relative in index['paths'] + ['LICENSE']:
    target = source / Path(relative).name
    target.parent.mkdir(parents=True, exist_ok=True)
    with urlopen(base + relative, timeout=60) as response:
        target.write_bytes(response.read())
(source / 'index.json').write_text(json.dumps(index, indent=2), encoding='utf-8')
print('Downloaded pinned source. Run tools/music-map/prepare_data.py next.')
