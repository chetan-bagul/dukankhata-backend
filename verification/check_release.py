"""Static package checks. Run from the Maven root with Python 3."""
from pathlib import Path
import importlib.util, re, sys
sys.dont_write_bytecode = True
m = Path('src/main/resources/db/migration')
versions = sorted(int(f.name[1:].split('__')[0]) for f in m.glob('V*.sql'))
assert versions == list(range(1,19))
import zlib
for name, expected in [('V16__ingredient_costing.sql',-687821136),('V18__stock_movement_amount.sql',-498605034)]:
    crc=zlib.crc32(''.join((m/name).read_text(encoding="utf-8-sig").splitlines()).encode())
    assert crc == expected % (2**32), name
assert 'generation' in next(m.glob('V17__*.sql')).read_text()
assert 'DK_EPHEMERAL' in Path('verification/recovery.sh').read_text()
assert 'DK_EPHEMERAL=yes' in Path('scripts/Test-Isolated.ps1').read_text()
for name in re.findall(r"'(\w+Tests?)'",Path('scripts/Test-Release.ps1').read_text()):
    assert list(Path('src/test').rglob(name+'.java')), name
spec = importlib.util.spec_from_file_location('health', 'deploy/health.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)
assert module.healthy(200,b'{"status":"UP"}')
for code,data in [(503,b'{"status":"UP"}'),(200,b'{"status":"DOWN"}'),(200,b'[]'),(200,b'not json'),(301,b'')]:
    assert not module.healthy(code,data)
print('PASS: migration sequence, suite references, restore guard and six health cases')
