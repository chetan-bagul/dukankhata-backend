# Run in a clean test shell with JDK 25 and Docker Desktop.
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $java = (& java --version | Out-String)
    if ($java -notmatch '^(openjdk|java) 25[. ]') { throw 'Select JDK 25 for java, javac and JAVA_HOME.' }
    docker info --format '{{.ServerVersion}}'
    if ($LASTEXITCODE -ne 0) { throw 'Docker is not running.' }
    & (Join-Path $PSScriptRoot 'Test-Isolated.ps1')
    $required = @('LaunchPolicyTest','IngredientCostingTest','OwnerWorkflowIntegrationTest','DemoApplicationTests','OperationsIntegrationTest',
        'FinancialIntegrationTest','Phase3LedgerIntegrationTest','FinancialMathTest','SplitStockTest',
        'Part11CacheIntegrationTest','Part12InventoryIntegrationTest','RedisAuthenticationTests',
        'ReadWindowTest','BusinessReadsIntegrationTest','InventoryCacheInvalidationTest','NewPasswordValidationTest','ProductionBrowserPolicyTest','ProductionBrowserConfigTest','LoginCorsTest')
    $registrationChecks = @('sixRegistrationsReachHashingWithoutHoldingDatabaseResources','registrationHashesOutsideTransactionAndOnlyOneConcurrentInsertWins','existingEmailSkipsHashing')
    $ran = @()
    $count = 0
    foreach ($file in Get-ChildItem -Path 'target/surefire-reports/TEST-*.xml') {
        [xml]$report = Get-Content -LiteralPath $file.FullName -Raw -Encoding UTF8
        $suite = $report.testsuite
        if ([int]$suite.skipped + [int]$suite.failures + [int]$suite.errors -gt 0) {
            throw "Review failed or skipped tests in $($file.Name)"
        }
        if ($suite.name -like '*.OwnerWorkflowIntegrationTest') {
            foreach ($case in $suite.testcase) {
                $nameOnly = ([string]$case.name -split '[(]')[0]
                $registrationChecks = @($registrationChecks | Where-Object { $_ -ne $nameOnly })
            }
        }
        if ([int]$suite.tests -gt 0) {
            $ran += ($suite.name -split '\.')[-1]
            $count += [int]$suite.tests
        }
    }
    if ($registrationChecks.Count -gt 0) { throw "Missing RC6 tests: $registrationChecks" }
    foreach ($name in $required) {
        if ($ran -notcontains $name) { throw "Missing test suite $name" }
    }
    New-Item -ItemType Directory -Path target/phase3-checks -Force | Out-Null
    javac -encoding UTF-8 -cp target/classes -d target/phase3-checks verification/CostVerification.java verification/SplitStockChecks.java verification/PasswordPolicyChecks.java verification/Phase3Checks.java verification/ReadChecks.java
    if ($LASTEXITCODE -ne 0) { throw 'Verification helper compilation failed.' }
    foreach ($name in @('ReadChecks','CostVerification','SplitStockChecks','PasswordPolicyChecks','com.dukanKhataBackend.demo.modules.operations.Phase3Checks')) {
        java -cp "target/classes$([IO.Path]::PathSeparator)target/phase3-checks" $name
        if ($LASTEXITCODE -ne 0) { throw "Check failed in $name" }
    }
    "PASS | $count Maven tests | $($ran.Count) suites | 5 standalone checks" |
        Tee-Object -FilePath target/release-summary.txt
} finally { Pop-Location }
