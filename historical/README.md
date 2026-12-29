# Dukaan Khata backend

The project guide explains the request flow and the role of each project file. [Project guide](PROJECT-GUIDE.md)

## Inventory startup repair

The uploaded Surefire report for DemoApplicationTests names a missing InventoryService bean. The controller tests mocked the interface. The class in service/impl was empty, as was the details resolver. The repository lacked findFilteredInventory, summarizeOperationalInventory, InventoryTotals and findAllByBusinessIdAndIdIn. The repair restores these dependencies, aligns unit cost precision with V5 NUMERIC(20,8), and adds 23 unit tests and four opt-in integration tests.

Extract outside the backend folder. From PowerShell in the existing project containing pom.xml, run the following, adjusting the extraction path as needed.

    & "$HOME\Downloads\DK-Inventory-Repair\Apply-InventoryRepair.ps1" -ProjectRoot (Get-Location).Path
    .\mvnw.cmd clean test "-Dtest=DemoApplicationTests"
    .\mvnw.cmd test "-Dtest=InventoryServiceImplTest,InventoryControllerTest"
    .\mvnw.cmd test

Use your usual Java 25 development environment with test database and Redis configuration. The full context test uses the configured application connections and Flyway. Keep RUN_PART12_INTEGRATION unset unless using isolated disposable test infrastructure. The four integration tests are opt-in and create fixtures. The patch changes no configuration or migration. No database reset is needed for the reported error.

The script checks all six files before copying and backs up replaced files under the Windows temp directory. It stops if local copies differ from the uploaded ZIP and the repair. If blocked, compare the six Java files under src manually, keeping your own edits. Do not replace your whole src folder. Check git status after applying.

All 164 Java files in the repaired copy passed syntax parsing. Maven compilation, Spring query validation, and tests still require local verification. The uploaded Maven results predate this repair.
