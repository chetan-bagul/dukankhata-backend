"""Compare packaged dependency versions with the RC6 build plan."""
from zipfile import ZipFile
from pathlib import Path
jar = Path('target/demo-0.0.1-RC6.jar')
with ZipFile(jar) as z:
    libs = {Path(n).name for n in z.namelist() if n.startswith("BOOT-INF/lib/")}
    for name, version in [('spring-boot','4.2.1'),('spring-core','7.1.1'),
                          ('spring-security-core','7.2.1'),('postgresql','42.7.15'),
                          ('tomcat-embed-core','11.0.30')]:
        expected = name+'-'+version+'.jar'
        if expected not in libs:
            raise SystemExit('Missing '+expected)
    for f in Path('src/main/resources/db/migration').glob('V*.sql'):
        if z.read('BOOT-INF/classes/db/migration/'+f.name) != f.read_bytes():
            raise SystemExit('Migration differs: '+f.name)
print("PASS packaged dependencies and migration files")
