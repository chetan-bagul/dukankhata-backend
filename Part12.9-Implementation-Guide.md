# Dukaan Khata — Part 12.9 Inventory Controller Layer

## Scope and baseline

This patch starts Part 12.9, based on your supplied Part 12.7 source and the previously supplied Part 12.8 patch. It adds exactly two Java files. All 172 available baseline files are unchanged. No modification to SecurityConfig, global exception handler, service, database, Flyway, frontend, navigation, dependencies or configuration. The user reported a successful GitHub push; local Part 12.8 test completion has not been confirmed in this conversation. Verify Part 12.8 before approving Part 12.9. This patch is not pushed to GitHub automatically.

Java syntax parsing of both new files and a static interface-to-controller mapping check passed. Maven/Java 25 and database/Redis are unavailable in this workspace, so compilation, test execution, application startup and live requests are pending on your machine.

## Files

- src/main/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryController.java
- src/test/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryControllerTest.java
- Apply-Part12.9.ps1 (optional safe copy script; does not overwrite differing files)
- patch-manifest.json (checksums)
- DukaanKhata-Part12.9.postman_collection.json (optional API testing collection)

## Install in your existing project

Keep your current IntelliJ project and Git history. Start in its root containing pom.xml:

```powershell
git status
$patch = "$HOME\Downloads\DukaanKhata-Part12.9-Patch"
Expand-Archive -Path "$HOME\Downloads\DukaanKhata-Part12.9-Patch.zip" -DestinationPath $patch
& "$patch\Apply-Part12.9.ps1" -ProjectRoot (Get-Location).Path
```

If the script refuses to run due to local execution policy, inspect it and manually copy the two new Java files to their exact matching paths. Do not change system-wide execution policy. If either file already exists with different content, compare and merge rather than overwrite. Do not replace your entire src folder.

## Controller contract

Root: /api/v1/businesses/{businessId}/inventory

| Method | Relative endpoint | Body / query | Success |
|---|---|---|---|
| POST | /items | InitializeInventoryRequest | 201 |
| PATCH | /ingredients/{ingredientId}/tracking | UpdateIngredientTrackingRequest | 200 |
| POST | /items/{inventoryItemId}/adjustments | StockAdjustmentRequest | 200 |
| POST | /items/{inventoryItemId}/losses | StockLossRequest | 200 |
| PATCH | /items/{inventoryItemId}/minimum-stock | UpdateMinimumStockRequest | 200 |
| GET | /items/{inventoryItemId} | none | 200 |
| GET | /ingredients/{ingredientId} | none | 200 |
| GET | /products/{productId} | none | 200 |
| GET | /items | itemType, lowStockOnly, outOfStockOnly, page, size, sortBy, sortDirection | 200 |
| GET | /low-stock | itemType, outOfStockOnly, page, size, sortBy, sortDirection | 200 |
| GET | /summary | none | 200 |
| GET | /movements | inventoryItemId, movementType, startDate, endDate, page, size | 200 |
| GET | /movements/{movementId} | none | 200 |

All responses reuse ApiResponse<T> with success, message and data. An existing master record with no initialized inventory returns 200 with null data; a missing/inaccessible business master/item returns 404 from the service. When disabling a never-tracked ingredient, 200/null is correct. A serializer configured to omit nulls may omit the data field; semantically it is absent stock. An initialized inventory row retains its ID when paused/resumed.

### Design choices

- Controller handles HTTP routing, request validation, conversion and response envelope. No calculations, repository calls, user ID from request or separate transactions in controller.
- All path IDs positive; nested JSON validated with @Valid; Bean Validation rules remain in the existing DTOs; malformed dates and enum values rejected by MVC.
- Query parameters are named explicitly for reliable binding. The existing filter DTO supplies defaults: page=0, size=10, sortBy=id, sortDirection=ASC. Size 1–100; sort whitelist: id, createdAt, updatedAt, currentQuantity. Dates ISO yyyy-MM-dd; service validates cross-field order, inclusive business dates and date bounds. Null bounds are open-ended.
- Session-based authentication and CSRF remain unchanged. Unauthorized reads return 401. Mutations require a valid session and CSRF token; missing CSRF can produce 403 before authentication is evaluated. Ownership and active business checks stay in InventoryServiceImpl.
- Local controller exception handler maps optimistic lock failures to 409 with a safe refresh/retry message. Existing global handler still maps business validation to 400, duplicate/constraint/pessimistic lock conflict to 409 and missing resources to 404. Other modules are unchanged. Do not automatically retry a non-idempotent stock write after a network failure; first inspect its movement history and balance.
- No delete, purchase, production-consumption or sales-write endpoints are added. History is preserved. Purchase and production integrations remain in their planned parts.
- Inventory summary/list filtering and weighted-average costing are delegated to Part 12.8 without recalculating inside the controller.
- This route layout centralizes inventory API operations beneath /inventory without requiring new ingredient/package pages.

## PowerShell build and verification

From the backend project root:

```powershell
java -version
mvn -version
mvn clean compile
mvn "-Dtest=InventoryServiceImplTest,InventoryControllerTest" test
Remove-Item Env:RUN_PART12_INTEGRATION -ErrorAction SilentlyContinue
mvn test
Get-ChildItem target\surefire-reports\*.txt | Select-String "Tests run:"
mvn spring-boot:run
```

If your local project uses Maven Wrapper, replace mvn with .\mvnw.cmd. Run in Java 25 and retain your app configuration. Follow the earlier Part 12.8 guide for opt-in real database/Redis integration tests. The new MVC suite has 40 tests and mocks InventoryService while importing the real SecurityConfig. It uses an explicit test CORS origin. It verifies routing, validation, serialization and security filter behavior, not actual stock calculations or data isolation. The Part 12.8 real PostgreSQL tests cover those deeper checks.

Expected: 40 new MVC tests run successfully, existing tests pass, and normal app startup succeeds. Do not report success merely because code was copied. If an error occurs, share the relevant error without credentials.

## API testing authentication (PowerShell)

Use a disposable local test system and existing test business/owner. Change the URL to your actual backend address. Use HTTPS for hosted systems. For local HTTP only, your existing local profile may need app.session.cookie-secure=false; never weaken production cookies or CSRF.

```powershell
$baseUrl = "http://localhost:8080"
$csrf = Invoke-RestMethod -Method Get -Uri "$baseUrl/api/v1/auth/csrf" -SessionVariable dkSession

$headers = @{}
$headers[$csrf.data.headerName] = $csrf.data.token

$email = Read-Host "Test owner email"
$secure = Read-Host "Test owner password" -AsSecureString
$loginBody = @{
    email = $email
    password = ([System.Net.NetworkCredential]::new("", $secure)).Password
} | ConvertTo-Json

$login = Invoke-RestMethod -Method Post -Uri "$baseUrl/api/v1/auth/login" `
    -WebSession $dkSession -Headers $headers -ContentType "application/json" -Body $loginBody
Remove-Variable loginBody, secure -ErrorAction SilentlyContinue

# Login invalidates the old token. Get a new one with the SAME session cookie.
$csrf = Invoke-RestMethod -Method Get -Uri "$baseUrl/api/v1/auth/csrf" -WebSession $dkSession
$headers = @{}
$headers[$csrf.data.headerName] = $csrf.data.token

# Read your actual business IDs.
Invoke-RestMethod -Method Get -Uri "$baseUrl/api/v1/businesses" -WebSession $dkSession
```

Choose a disposable test business, ingredient and package IDs from existing API responses, rather than blindly using examples:

```powershell
$businessId = [long](Read-Host "Test business ID")
$inventoryUrl = "$baseUrl/api/v1/businesses/$businessId/inventory"
Invoke-RestMethod -Method Get -Uri "$inventoryUrl/items?page=0&size=10" -WebSession $dkSession
Invoke-RestMethod -Method Get -Uri "$inventoryUrl/summary" -WebSession $dkSession
```

GET requests need the authenticated cookie, but not CSRF. If authenticated calls return 401, inspect the cookie/session configuration; do not disable session authorization. For 403 on writes, obtain a new CSRF token using the same session and use the header name returned by the API.

### Initialize a disposable milk ingredient

The example assumes an active, never-initialized ML ingredient. Do not execute the write against live shop inventory or repeat it after success.

```powershell
$ingredientId = [long](Read-Host "Disposable milk ingredient ID")
$opening = @{
    itemType = "INGREDIENT"
    ingredientId = $ingredientId
    productId = $null
    openingStock = @{quantity=5000; totalCost=300; ingredientPackageId=$null}
    minimumStockLevel = 1000
} | ConvertTo-Json -Depth 5
$created = Invoke-RestMethod -Method Post -Uri "$inventoryUrl/items" `
    -WebSession $dkSession -Headers $headers -ContentType "application/json" -Body $opening
$inventoryItemId = $created.data.id
$created.data | Format-List
```

Expected quantity: 5000 ML, unit cost 0.06000000, value 300.00, tracking enabled, HTTP 201. To initialize with packages, use quantity=5 and ingredientPackageId set to a valid active 1000 ML package of this ingredient. minimumStockLevel remains in base units.

### Record a disposable wastage movement

```powershell
$loss = @{movementType="WASTAGE";quantity=500;ingredientPackageId=$null;reason="Disposable test spillage"} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "$inventoryUrl/items/$inventoryItemId/losses" `
    -WebSession $dkSession -Headers $headers -ContentType "application/json" -Body $loss
Invoke-RestMethod -Method Get -Uri "$inventoryUrl/movements?inventoryItemId=$inventoryItemId&page=0&size=10" -WebSession $dkSession
```

Expected balance 4500 ML, value 270.00, movement quantity -500.

## Request JSON reference

Opening stock: POST /items
```json
{"itemType":"INGREDIENT","ingredientId":10,"productId":null,"openingStock":{"quantity":5,"totalCost":300,"ingredientPackageId":30},"minimumStockLevel":1000}
```

Quantity-based product: POST /items
```json
{"itemType":"PRODUCT","productId":50,"ingredientId":null,"openingStock":{"quantity":20,"totalCost":80,"ingredientPackageId":null},"minimumStockLevel":5}
```

Disable tracking: PATCH /ingredients/10/tracking
```json
{"inventoryTrackingEnabled":false,"openingStock":null,"minimumStockLevel":null,"reason":"Water tracking is unnecessary"}
```

Resume tracked stock at retained average cost of 0.06 per ML: PATCH /ingredients/10/tracking
```json
{"inventoryTrackingEnabled":true,"openingStock":{"quantity":4000,"totalCost":240,"ingredientPackageId":null},"minimumStockLevel":1000,"reason":"Physical stock count"}
```

Adjustment IN or OUT: POST /items/20/adjustments
```json
{"movementType":"ADJUSTMENT_OUT","quantity":500,"ingredientPackageId":null,"reason":"Physical count correction"}
```

Wastage or damage: POST /items/20/losses
```json
{"movementType":"DAMAGE","quantity":100,"ingredientPackageId":null,"reason":"Damaged package"}
```

Minimum threshold: PATCH /items/20/minimum-stock
```json
{"minimumStockLevel":1000}
```

Read examples:
- GET /items?itemType=INGREDIENT&page=0&size=10&sortBy=currentQuantity&sortDirection=ASC
- GET /items?outOfStockOnly=true
- GET /low-stock?itemType=PRODUCT
- GET /summary
- GET /movements?inventoryItemId=20&movementType=WASTAGE&startDate=2026-12-01&endDate=2026-12-18&page=0&size=10

## Postman collection

Import the included JSON. Create and select a PRIVATE local Postman environment, add email and password variables for a disposable account, and do not share or export the populated environment. The collection baseUrl and ID variables have illustrative defaults; override them with your actual test setup. Authentication saves csrfToken and csrfHeader in the active environment. Keep Postman's cookie jar enabled. Run the three authentication requests in order, then read-only requests. Run write requests individually only against newly created disposable fixtures, never the whole collection indiscriminately. Refresh CSRF after every login. Update inventoryItemId and movementId from actual responses; no sample ID is assumed to exist.

## SQL verification (read only)

Use your test database and substitute the real test business and inventory ID:
```sql
SELECT id, business_id, ingredient_id, product_id,
       current_quantity, average_unit_cost, minimum_stock_level, version
FROM dukan_khata.inventory_items
WHERE business_id = 1 ORDER BY id;

SELECT id, inventory_item_id, movement_type, quantity_before,
       quantity, quantity_after, unit_cost, reason, created_at
FROM dukan_khata.stock_movements
WHERE business_id = 1 AND inventory_item_id = 20
ORDER BY created_at DESC, id DESC;
```

No write occurs solely from startup. Inventory initialization must be explicitly called in the appropriate test business.

## Verification checklist

- [ ] 01. Part 12.8 completed and regression tests verified.
- [ ] 02. Exactly two Java files added, existing configuration preserved.
- [ ] 03. All 13 controller routes registered.
- [ ] 04. Inventory initialization returns 201.
- [ ] 05. Opening packages converted by existing service.
- [ ] 06. Duplicate initialization returns 409.
- [ ] 07. Optional never-tracked water returns 200/null.
- [ ] 08. Enable/pause/resume tracking works.
- [ ] 09. Adjustment IN and OUT work.
- [ ] 10. Wastage and damage persist correct signed movements.
- [ ] 11. Minimum threshold update does not create a movement.
- [ ] 12. Inventory detail returns right business/item.
- [ ] 13. Ingredient/product lookups use master IDs correctly.
- [ ] 14. List defaults and pagination work.
- [ ] 15. Item type and stock filters work.
- [ ] 16. Invalid pagination and sort are rejected.
- [ ] 17. Low-stock route only returns operational low/out-of-stock items.
- [ ] 18. Inventory summary matches database balance.
- [ ] 19. Movement history filters by ID, type and date.
- [ ] 20. Invalid enum and malformed dates return 400.
- [ ] 21. Cross-field date validation is enforced by service.
- [ ] 22. Invalid DTOs and non-positive path IDs return 400.
- [ ] 23. Unauthenticated reads/writes are rejected.
- [ ] 24. Missing/invalid CSRF rejected for POST/PATCH.
- [ ] 25. Owner isolation verified using actual Part 12.8 integration tests.
- [ ] 26. Insufficient stock maps to 400 with no partial write.
- [ ] 27. Optimistic/pessimistic conflicts map to 409.
- [ ] 28. Existing CORS and no delete route verified.
- [ ] 29. Maven build, 40 MVC tests, regression tests and startup pass.
- [ ] 30. Review Git diff and commit/push only the intended code.

## GitHub commit after verification

From existing Git root:

```powershell
git status
git add src/main/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryController.java
git add src/test/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryControllerTest.java
git diff --cached --stat
git diff --cached
git commit -m "feat(inventory): expose secured inventory REST APIs"
git push
```

Alternatively, IntelliJ Commit (Ctrl+K), then Push (Ctrl+Shift+K). Never commit populated Postman environments, login credentials, session/CSRF tokens or local configuration secrets.

## Progress

Part 12.1 through 12.7 confirmed complete: 7/13, 53.85%.
Part 12.8 supplied and pushed per user, but verification not explicitly reported: after passing all checks, 8/13, 61.54%.
Part 12.9 controller implementation supplied; after both 12.8 and 12.9 verification, 9/13, 69.23%.
Next Part 12.10 remains in original sequence; do not start before verification.
