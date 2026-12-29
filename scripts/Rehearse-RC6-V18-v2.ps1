param([Parameter(Mandatory=$true)][string]$BackupFolder)
$ErrorActionPreference='Stop'
$jar=(Resolve-Path -LiteralPath '.\target\demo-0.0.1-RC6.jar').Path
$dump=(Resolve-Path -LiteralPath (Join-Path $BackupFolder 'dukan_khata.dump')).Path
$expected=(Get-Content -LiteralPath (Join-Path $BackupFolder 'sha256.txt') -Raw).Trim()
if ($expected -ne (Get-FileHash -LiteralPath $dump -Algorithm SHA256).Hash) {throw 'Archive hash mismatch. Stopping.'}
Write-Host 'PASS backup SHA-256 matches'
$jdk='C:\Program Files\Java\jdk-25.0.3\bin'
foreach ($tool in 'java.exe','javac.exe','jar.exe') {
    if (!(Test-Path -LiteralPath "$jdk\$tool")) {throw "Missing $jdk\$tool"}
}
function Invoke-DkStep {
    $program=$args[0]
    $options=$args[1..($args.Length-1)]
    & $program @options
    if ($LASTEXITCODE -ne 0) {throw "Step failed: $program. No production migration was attempted."}
}
$tag=[guid]::NewGuid().ToString('N')
$name='dk-v18-'+$tag
$db='dk'+$tag
$work=Join-Path $env:TEMP $name
$created=$false
$vars=@{}
$source=@'
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;

public class Rehearse {
    static final String S="dukan_khata";
    static void check(boolean b,String why) {
        if(!b) throw new IllegalStateException(why);
    }
    static long number(Statement st,String sql) throws Exception {
        try(ResultSet r=st.executeQuery(sql)){check(r.next(),"Missing result");return r.getLong(1);}
    }
    static void history(Statement st,int n) throws Exception {
        int i=0;
        try(ResultSet r=st.executeQuery("select version,success,checksum from dukan_khata.flyway_schema_history order by installed_rank")){
            while(r.next()){
                i++;
                check(Integer.toString(i).equals(r.getString(1)) && r.getBoolean(2),"Unexpected history at "+i);
                if(i>=16)check(i<=18 && r.getInt(3)==new int[]{-687821136,1811498622,-498605034}[i-16],"Checksum mismatch V"+i);
            }
        }
        check(i==n,"Expected history through V"+n);
    }
    static String rows(String t,boolean after){
        String value="to_jsonb(x)";
        if(after && t.equals("stock_movements")) value+=" - 'movement_amount'";
        return "select "+value+" as val from dukan_khata."+t+" x";
    }
    public static void main(String[] a) throws Exception {
        int port=Integer.parseInt(a[0]);
        check(port>0 && port<=65535 && a[1].matches("dk[0-9a-f]{32}"),"Bad local target");
        String url="jdbc:postgresql://127.0.0.1:"+port+"/"+a[1]+"?connectTimeout=5&socketTimeout=120";
        String pw=System.getenv("DK_TEMP_SECRET");
        check(pw!=null && pw.length()==32,"Missing local password");
        try(Connection c=DriverManager.getConnection(url,"postgres",pw); Statement st=c.createStatement()){
            check(c.getCatalog().equals(a[1]),"Wrong temporary database");
            history(st,16);
            List<String> tables=new ArrayList<>();
            try(ResultSet r=st.executeQuery("select tablename from pg_tables where schemaname='dukan_khata' and tablename<>'flyway_schema_history' order by tablename")){
                while(r.next()){
                    String t=r.getString(1);
                    check(t.matches("[a-z_][a-z_0-9]*"),"Unexpected table");
                    tables.add(t);
                }
            }
            check(tables.size()==25 && tables.contains("stock_movements"),"Unexpected V16 table set");
            tables.add("financial_days");
            for(String t:tables) st.execute("create temp table dk_before_"+t+" as "+rows(t,false));
            System.out.println("PASS isolated V16 restore and snapshot");
            Flyway f=Flyway.configure().dataSource(url,"postgres",pw).schemas(S).defaultSchema(S)
                .locations("classpath:db/migration").cleanDisabled(true).baselineOnMigrate(false)
                .validateOnMigrate(true).load();
            check(f.info().pending().length==2,"Expected exactly two pending migrations");
            check(f.migrate().migrationsExecuted==2,"Expected two migrations");
            f.validate();
            history(st,18);
            check(number(st,"select count(*) from dukan_khata.inventory_cache_generation")==0,"Expected empty generation table");
            check(number(st,"select count(*) from pg_indexes where schemaname='dukan_khata' and indexname='idx_credit_unreversed_cursor'")==1,"Missing cursor index");
            check(number(st,"select count(*) from dukan_khata.stock_movements where movement_amount is not null")==0,"Unexpected movement backfill");
            System.out.println("PASS Flyway V17 and V18 validated");
            check(f.migrate().migrationsExecuted==0 && f.info().pending().length==0,"Unexpected repeat migrations");
            for(String t:tables){
                String before="select val from dk_before_"+t;
                String after=rows(t,true);
                String delta="select count(*) from (("+before+" except all "+after+") union all ("+after+" except all "+before+")) changes";
                check(number(st,delta)==0,"Records changed in "+t);
            }
            System.out.println("PASS 25 business tables unchanged");
            System.out.println("PASS financial_days unchanged, rows = "+number(st,"select count(*) from dukan_khata.financial_days"));
            System.out.println("PASS repeat migration applied zero changes");
        }
    }
}
'@
New-Item -ItemType Directory -Path $work | Out-Null
Push-Location -LiteralPath $work
try {
    foreach ($item in @(Get-ChildItem Env:)) {
        if ($item.Name -match '^(DB_|DATABASE_|PG|FLYWAY_|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$|_JAVA_OPTIONS$|CLASSPATH$|POSTGRES_PASSWORD$|DK_TEMP_SECRET$|SPRING_)') {
            $vars[$item.Name]=$item.Value
            [Environment]::SetEnvironmentVariable($item.Name,$null,'Process')
        }
    }
    Invoke-DkStep "$jdk\jar.exe" xf $jar BOOT-INF/lib BOOT-INF/classes/db/migration
    $sql=@(Get-ChildItem '.\BOOT-INF\classes\db\migration\V*.sql')
    if ($sql.Count -ne 18) {throw 'Expected exactly 18 RC6 migrations in the JAR.'}
    foreach ($file in $sql) {
        $projectSql=Join-Path (Split-Path (Split-Path $jar)) ("src\main\resources\db\migration\"+$file.Name)
        if ((Get-FileHash -LiteralPath $projectSql).Hash -ne (Get-FileHash -LiteralPath $file.FullName).Hash) {throw "Migration differs from the built JAR: $($file.Name)"}
    }
    $classpath='.;BOOT-INF\lib\*;BOOT-INF\classes'
    [IO.File]::WriteAllText((Join-Path $work 'Rehearse.java'),$source,[Text.Encoding]::ASCII)
    Invoke-DkStep "$jdk\javac.exe" '-proc:none' -classpath $classpath Rehearse.java
    $env:DK_TEMP_SECRET=[guid]::NewGuid().ToString('N')
    $env:POSTGRES_PASSWORD=$env:DK_TEMP_SECRET
    # Share this one existing archive read-only. Do not copy it into a tmpfs mount.
    if ($dump.Contains(',')) {throw 'Docker mount requires a backup file path without commas.'}
    $archive='/dk-v16.dump'
    $mount="type=bind,source=$dump,target=$archive,readonly"
    Invoke-DkStep docker run -d --name $name --tmpfs /var/lib/postgresql/data --mount $mount -p '127.0.0.1::5432' -e POSTGRES_PASSWORD -e "POSTGRES_DB=$db" postgres:17-alpine | Out-Null
    $created=$true
    $ready=$false
    for ($i=0;$i -lt 60;$i++) {
        Start-Sleep -Seconds 1
        & docker exec $name sh -c 'grep -qx postgres /proc/1/comm && pg_isready -q -U postgres -d postgres'
        if ($LASTEXITCODE -eq 0) {$ready=$true;break}
    }
    if (!$ready) {throw 'Docker database did not start.'}
    $binding=Invoke-DkStep docker port $name 5432/tcp
    if ($binding -notmatch '^127\.0\.0\.1:([0-9]+)$') {throw 'Expected a loopback-only port.'}
    $localPort=$Matches[1]
    Invoke-DkStep docker exec $name sh -c "test -s $archive"
    $insideHash=Invoke-DkStep docker exec $name sha256sum $archive
    if (($insideHash -split '\s+')[0] -ne $expected) {throw 'Container archive hash mismatch. Restore stopped.'}
    Invoke-DkStep docker exec $name pg_restore --list $archive | Out-Null
    Write-Host 'PASS read-only archive visible, SHA-256 matches and pg_restore can read it' 
    Invoke-DkStep docker exec $name pg_restore -U postgres -d $db --no-owner --no-privileges --exit-on-error --single-transaction $archive
    Invoke-DkStep "$jdk\java.exe" -classpath $classpath Rehearse $localPort $db
    if ($expected -ne (Get-FileHash -LiteralPath $dump -Algorithm SHA256).Hash) {throw 'Archive changed during rehearsal.'}
    Write-Host 'PASS local rehearsal only. Backup unchanged.'
} finally {
    Pop-Location
    foreach ($key in 'POSTGRES_PASSWORD','DK_TEMP_SECRET') {[Environment]::SetEnvironmentVariable($key,$null,'Process')}
    foreach ($key in $vars.Keys) {[Environment]::SetEnvironmentVariable($key,$vars[$key],'Process')}
    if ($created) {
        & docker rm -f $name | Out-Null
        if ($LASTEXITCODE -ne 0) {Write-Warning "Remove disposable container $name manually."}
    }
    Remove-Item -LiteralPath $work -Recurse -Force
}