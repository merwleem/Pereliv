"""Generate the fallback GitHub release asset from the exact published binaries."""
import hashlib
import json
from pathlib import Path
import re
import sys

def index(paths):
    releases = {}
    seen = set()
    for path in paths:
        name = path.name
        match = re.fullmatch(r'flowly-([0-9]{1,5}(?:\.[0-9]{1,5}){1,2})-(stable\.apk|Windows-x64-Setup\.exe)', name)
        if not match or match[2] in seen:
            raise ValueError(f'Unexpected filename or duplicate platform: {name}')
        seen.add(match[2])
        tag = 'v' + match[1]
        with path.open('rb') as binary:
            digest = hashlib.file_digest(binary, 'sha256').hexdigest()
        assets = releases.setdefault(tag, [])
        assets.append(dict(name=name, digest='sha256:' + digest,
            browser_download_url=f'https://github.com/merwleem/flowly/releases/download/{tag}/{name}'))
    if len(seen) != 2:
        raise ValueError('Provide the current APK and EXE')
    return [dict(tag_name=t, assets=a, draft=False, prerelease=False) for t, a in releases.items()]

if __name__ == '__main__':
    Path('flowly-updates.json').write_text(json.dumps(index(map(Path, sys.argv[1:])), indent=2)+'\n')
