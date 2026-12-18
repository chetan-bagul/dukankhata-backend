
@echo off
setlocal

cd /d "%~dp0.."

if not exist reports mkdir reports

echo ========================================
echo DUKAAN KHATA - REGRESSION TESTING
echo ========================================

set "TEST_CLASSES=RecipeCalculationServiceTest,IngredientServiceImplTest,IngredientPackageServiceImplTest,RecipeServiceImplTest,IngredientCacheServiceTest,IngredientPackageCacheServiceTest,RecipeCacheServiceTest"

set "LOG_FILE=reports\Part-11.10.4.6-Regression-Execution.log"

call mvnw.cmd clean test "-Dtest=%TEST_CLASSES%" > "%LOG_FILE%" 2>&1

set "RESULT=%ERRORLEVEL%"

type "%LOG_FILE%"

if not "%RESULT%"=="0" (
    echo REGRESSION TESTING FAILED
    exit /b 1
)

findstr /L /C:"Tests run: 83, Failures: 0, Errors: 0, Skipped: 0" "%LOG_FILE%" > nul

if errorlevel 1 (
    echo EXPECTED TEST RESULTS NOT FOUND
    exit /b 1
)

echo ========================================
echo ALL 83 REGRESSION TESTS PASSED
echo ========================================

endlocal
exit /b 0
