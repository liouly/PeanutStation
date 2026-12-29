#!/usr/bin/env python3
"""Guard the additive Trail integration. Compare with the upstream base, not a local build commit."""
import pathlib, subprocess, re, sys
root = pathlib.Path(__file__).resolve().parents[1]
def git(*args):
    return subprocess.check_output(['git', *args], cwd=root, text=True).strip()
base = sys.argv[1] if len(sys.argv)>1 else git('merge-base','HEAD','upstream/feature/station-sync-cloud-ui')
java = 'app/src/main/java/dev/peanuts/app/'
limits = {java+'GameActivity.java':4,java+'InGamePanel.java':4}
allowed = {java+'Trail'+s+'.java' for s in ('','Progress','Watch','Live','Nav')} | {
    'app/src/main/res/values/trail.xml','app/src/main/res/values-zh-rCN/trail.xml',
    'scripts/check_trail.py','peanuts-docs/reference/playing.md','peanuts-docs/agents/symptoms.md',
    'tests/TrailNavTest.java','peanuts-docs/development/trail.md'}
changed = set(git('diff','--no-renames','--name-only',base).splitlines()) | set(git('ls-files','--others','--exclude-standard').splitlines())
for path in sorted(changed):
    if path in limits:
        a,d,_=git('diff','--numstat',base,'--',path).split('\t')
        if int(d) or int(a)>limits[path]:sys.exit('Review upstream edits: '+path)
        print(path, '+'+a, '-'+d)
    elif path not in allowed and path != 'app/src/main/assets/trail/guide.txt':
        sys.exit('Outside Trail scope: '+path)
for f in (root/java).glob('Trail*.java'):
    if re.search(r'(FileOutputStream|FileWriter|TYPE_APPLICATION_OVERLAY|Runtime\.getRuntime|ProcessBuilder|java\.net\.|android\.net\.|System\.loadLibrary|Files\.(write|copy|move|delete)|\bCloudSync\b|\bNative\.)', f.read_text()):sys.exit('Review side effect: '+f.name)
host=(root/java/'Trail.java').read_text()
assert host.count('new TrailLive(')==1 and 'new TrailLive(' not in host.split('void detach()',1)[1].split('void dispose()',1)[0]
assert 'live.close();' in host and 'TrailLive.clear(a);' in host
assets=root/'app/src/main/assets/trail'
rows=(assets/'guide.txt').read_text().splitlines()
assert len(rows)==10 and all(len(x.split('|'))==4 for x in rows)
assert not list(assets.glob('*.mp3')) and 'MediaPlayer' not in host
assert 'label(book[page][1]' in host and 'label(step.line()' in host
assert 'detail(1)' in host and 'detail(2)' in host
print('Trail compatibility OK:',len(rows),'stages, text guide and navigation')
