# Dukaan Khata project guide

Dukaan Khata is a Java 25 Spring Boot backend for managing shop operations. It covers accounts and businesses, product and recipe setup, stock, purchases, production, expenses, daily sales, customer credit, and financial reports.

## How a request moves through the app

```mermaid
flowchart LR
    Client[API client] --> Security[Spring Security]
    Security --> Controller[REST controller]
    Controller --> Service[Service or ledger]
    Service --> Data[JPA repository or JDBC]
    Data --> PostgreSQL[(PostgreSQL)]
    Security --> Redis[(Redis sessions and cache)]
    Service --> Redis
```

The controller reads and validates the HTTP request. The service checks the business and applies its rules. JPA repositories and the JDBC ledgers persist the result in PostgreSQL. Redis holds HTTP sessions and common read results. `ApiResponse` gives API callers a consistent response structure.

Recipe amounts are converted to the ingredient's base unit. Inventory stores quantities and unit costs as decimals. The newer ledgers store INR amounts in paise and convert amounts when they call the inventory cost calculator.

## Readability walkthrough

- **Login and sessions.** The login flow reads in order from credential verification to session storage and CSRF token refresh. A small response writer in the security configuration gives unauthorized, denied, and logout responses the same JSON-writing steps. [SessionAuthService](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/SessionAuthService.java), [SecurityConfig](src/main/java/com/dukanKhataBackend/demo/config/SecurityConfig.java)
- **Product inventory settings.** `configureInventoryPolicy` names the three policy checks, delegates per-serving ingredient validation, and then updates the product. An older edit request that omits the policy uses the existing setting. Leaving finished-stock mode requires reconciling the balance first. [ProductServiceImpl](src/main/java/com/dukanKhataBackend/demo/modules/product/service/impl/ProductServiceImpl.java)
- **Day Entry.** `saveEntry` calculates the combined stock requirements and writes the daily revision. It then calls `saveProductionBatches` and `saveSales`, links customer credit, records the request result, and schedules stock cache eviction. Those database writes participate in the same transaction. [DayEntryLedger](src/main/java/com/dukanKhataBackend/demo/modules/operations/DayEntryLedger.java)
- **Ledger queries.** Names such as `businessId`, `longValue`, and `findRecordedRequest` make row reads and retries explicit. A dedicated method converts column names such as `unit_cost` to `unitCost` as the response is built. [LedgerSupport](src/main/java/com/dukanKhataBackend/demo/modules/operations/LedgerSupport.java), [LedgerStore](src/main/java/com/dukanKhataBackend/demo/modules/operations/LedgerStore.java)
- **Inventory tests and HTTP scenarios.** The mocked owner in the MVC tests now carries `ROLE_OWNER`, so the 35 cases that previously received HTTP 403 can exercise the intended routes and validation. The standalone Python scenarios use named business and request data, with an explicit verification function for each workflow. [InventoryControllerTest](src/test/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryControllerTest.java), [Unified workflow](verification/verify_unified_http.py), [Customer credit](verification/verify_customer_credit_http.py)

## File-by-file reference

The reference covers the 267 existing project files, including test data, historical reports, configuration placeholders, and local setup notes.

### Application and security

| File | Role |
| --- | --- |
| [CacheNames.java](src/main/java/com/dukanKhataBackend/demo/common/cache/CacheNames.java) | Defines the shared cache-region names for profiles, businesses, products, ingredients, packages, and recipes. |
| [CacheTestRunner.java](src/main/java/com/dukanKhataBackend/demo/common/cache/CacheTestRunner.java) | Runs an opt-in startup check for cache reads and eviction. |
| [CacheTestService.java](src/main/java/com/dukanKhataBackend/demo/common/cache/CacheTestService.java) | Provides simple cacheable and cache-evicting methods for the startup check. |
| [BusinessException.java](src/main/java/com/dukanKhataBackend/demo/common/exception/BusinessException.java) | Represents a business-rule violation that the API can translate into an error response. |
| [DuplicateResourceException.java](src/main/java/com/dukanKhataBackend/demo/common/exception/DuplicateResourceException.java) | Signals a resource conflict such as a duplicate name or request identifier. |
| [GlobalExceptionHandler.java](src/main/java/com/dukanKhataBackend/demo/common/exception/GlobalExceptionHandler.java) | Maps validation, business, database, and authentication errors to the shared API response format. |
| [RecipeConflictException.java](src/main/java/com/dukanKhataBackend/demo/common/exception/RecipeConflictException.java) | Signals a recipe version conflict or an operation that conflicts with recipe state. |
| [ResourceNotFoundException.java](src/main/java/com/dukanKhataBackend/demo/common/exception/ResourceNotFoundException.java) | Signals a missing resource in the requested scope. |
| [ApiResponse.java](src/main/java/com/dukanKhataBackend/demo/common/response/ApiResponse.java) | Wraps a result in the common success, message, and data fields. |
| [SessionTestRunner.java](src/main/java/com/dukanKhataBackend/demo/common/session/SessionTestRunner.java) | Checks session creation and retrieval through the session repository in its test profile. |
| [CurrentUserUtil.java](src/main/java/com/dukanKhataBackend/demo/common/util/CurrentUserUtil.java) | Exposes the authenticated session's user ID as a Spring component for service classes. |
| [AuthenticationConfig.java](src/main/java/com/dukanKhataBackend/demo/config/AuthenticationConfig.java) | Wires the authentication manager to the user lookup service and password encoder. |
| [CacheActivationConfig.java](src/main/java/com/dukanKhataBackend/demo/config/CacheActivationConfig.java) | Configures Redis serialization, cache lifetimes, transaction-aware writes, and cache error handling. |
| [CacheNames.java](src/main/java/com/dukanKhataBackend/demo/config/CacheNames.java) | Declares the smaller set of cache-region constants in the configuration package. |
| [PasswordConfig.java](src/main/java/com/dukanKhataBackend/demo/config/PasswordConfig.java) | Provides the BCrypt password encoder used by registration and authentication. |
| [RedisConnectionTest.java](src/main/java/com/dukanKhataBackend/demo/config/RedisConnectionTest.java) | Provides a startup Redis connectivity check. |
| [SecurityConfig.java](src/main/java/com/dukanKhataBackend/demo/config/SecurityConfig.java) | Configures the HTTP session, CORS, CSRF, allowed public routes, owner authorization, and logout responses. |
| [SessionConfig.java](src/main/java/com/dukanKhataBackend/demo/config/SessionConfig.java) | Configures Redis session lifetime and the browser session cookie. |
| [DemoApplication.java](src/main/java/com/dukanKhataBackend/demo/DemoApplication.java) | Starts the Spring Boot application and discovers the backend modules. |
| [CurrentUserUtil.java](src/main/java/com/dukanKhataBackend/demo/security/CurrentUserUtil.java) | Offers static helpers for reading the user ID, email, or principal from Spring Security. |
| [CustomAccessDeniedHandler.java](src/main/java/com/dukanKhataBackend/demo/security/CustomAccessDeniedHandler.java) | Provides an access-denied handler that returns a JSON response. |
| [CustomUserDetails.java](src/main/java/com/dukanKhataBackend/demo/security/CustomUserDetails.java) | Adapts a stored user, account status, and role to Spring Security's user details. |
| [CustomUserDetailsService.java](src/main/java/com/dukanKhataBackend/demo/security/CustomUserDetailsService.java) | Loads the user by normalized email during authentication. |
| [OwnerAccess.java](src/main/java/com/dukanKhataBackend/demo/security/OwnerAccess.java) | Validates that a user holds the owner role and has an active account. |
| [SessionActivityFilter.java](src/main/java/com/dukanKhataBackend/demo/security/SessionActivityFilter.java) | Handles HTTP session activity for authenticated requests. |
| [SessionPrincipal.java](src/main/java/com/dukanKhataBackend/demo/security/SessionPrincipal.java) | Stores the user ID and email in the session principal. |

### Authentication

| File | Role |
| --- | --- |
| [AuthController.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/controller/AuthController.java) | Exposes registration, login, and CSRF token routes under the authentication API. |
| [LoginRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/dto/request/LoginRequest.java) | Validates the email and password provided at login. |
| [RegisterRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/dto/request/RegisterRequest.java) | Validates the name, email, and password needed for registration. |
| [LoginResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/dto/response/LoginResponse.java) | Returns the signed-in user's profile and the session timeout. |
| [AuthService.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/AuthService.java) | Defines the owner registration operation used by the authentication controller. |
| [AuthServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/impl/AuthServiceImpl.java) | Normalizes registration data, checks email uniqueness, encodes the password, and saves an active owner. |
| [SessionAuthService.java](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/SessionAuthService.java) | Verifies credentials, establishes session authentication, and refreshes the CSRF state. |

### User profiles

| File | Role |
| --- | --- |
| [UserController.java](src/main/java/com/dukanKhataBackend/demo/modules/user/controller/UserController.java) | Serves the authenticated user's profile and accepts updates to it. |
| [UpdateUserRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/user/dto/request/UpdateUserRequest.java) | Validates the display name sent in a profile update. |
| [UserResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/user/dto/response/UserResponse.java) | Exposes the public profile, role, status, and timestamps. |
| [User.java](src/main/java/com/dukanKhataBackend/demo/modules/user/entity/User.java) | Maps the account record and updates its persistence timestamps. |
| [Role.java](src/main/java/com/dukanKhataBackend/demo/modules/user/enums/Role.java) | Defines the owner role used by the application. |
| [UserStatus.java](src/main/java/com/dukanKhataBackend/demo/modules/user/enums/UserStatus.java) | Defines the active, inactive, and blocked account states. |
| [UserMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/user/mapper/UserMapper.java) | Builds the API profile from a persisted user. |
| [UserRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/user/repository/UserRepository.java) | Finds users by email and checks whether registration would duplicate an email. |
| [UserServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/user/service/impl/UserServiceImpl.java) | Checks the current user's account status, loads the profile, and persists name updates. |
| [UserProfileCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/user/service/UserProfileCacheService.java) | Caches profile responses and evicts them after a profile update. |
| [UserService.java](src/main/java/com/dukanKhataBackend/demo/modules/user/service/UserService.java) | Defines how callers read or update the signed-in user's profile. |

### Businesses

| File | Role |
| --- | --- |
| [BusinessController.java](src/main/java/com/dukanKhataBackend/demo/modules/business/controller/BusinessController.java) | Provides the owner-scoped API for creating, listing, reading, and updating businesses. |
| [CreateBusinessRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/business/dto/request/CreateBusinessRequest.java) | Validates a new business's identifying and contact information. |
| [UpdateBusinessRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/business/dto/request/UpdateBusinessRequest.java) | Validates the identifying and contact information for an existing business. |
| [BusinessResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/business/dto/response/BusinessResponse.java) | Returns business details, status, and timestamps. |
| [Business.java](src/main/java/com/dukanKhataBackend/demo/modules/business/entity/Business.java) | Maps the business record and its owner relationship by ID. |
| [BusinessMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/business/mapper/BusinessMapper.java) | Normalizes business inputs and maps entities to API responses. |
| [BusinessRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/business/repository/BusinessRepository.java) | Finds businesses by owner and supplies the row-locking lookup. |
| [BusinessCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/business/service/BusinessCacheService.java) | Caches a user's business list and the details for an individual business. |
| [BusinessService.java](src/main/java/com/dukanKhataBackend/demo/modules/business/service/BusinessService.java) | Defines business management and ownership checks for other modules. |
| [BusinessServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/business/service/impl/BusinessServiceImpl.java) | Manages the business lifecycle and verifies the authenticated owner before access. |

### Ingredients and packages

| File | Role |
| --- | --- |
| [IngredientCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/cache/IngredientCacheService.java) | Loads ingredient lists and details from cache or the repository and evicts related entries after changes. |
| [IngredientPackageCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/cache/IngredientPackageCacheService.java) | Loads ingredient package lists and detail responses by business and ingredient. |
| [IngredientController.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/controller/IngredientController.java) | Exposes ingredient creation, filtering, lookup, editing, archive, and restore routes. |
| [IngredientPackageController.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/controller/IngredientPackageController.java) | Exposes the same lifecycle operations for packages belonging to an ingredient. |
| [CreateIngredientPackageRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/request/CreateIngredientPackageRequest.java) | Validates the package name and the amount of ingredient in a package. |
| [CreateIngredientRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/request/CreateIngredientRequest.java) | Validates an ingredient name and its base unit. |
| [UpdateIngredientPackageRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/request/UpdateIngredientPackageRequest.java) | Validates changes to a package's name or quantity. |
| [UpdateIngredientRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/request/UpdateIngredientRequest.java) | Validates the editable name of an ingredient. |
| [IngredientPackageResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/response/IngredientPackageResponse.java) | Returns package details with its ingredient, base unit, quantity, and status. |
| [IngredientResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/dto/response/IngredientResponse.java) | Returns an ingredient's name, base unit, status, and timestamps. |
| [Ingredient.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/entity/Ingredient.java) | Maps business-owned ingredient data, including whether inventory tracking is enabled. |
| [IngredientPackage.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/entity/IngredientPackage.java) | Maps a named purchase or recipe package and its quantity in the ingredient's base unit. |
| [BaseUnit.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/enums/BaseUnit.java) | Defines millilitres, grams, and pieces as storage units. |
| [IngredientMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/mapper/IngredientMapper.java) | Converts ingredient requests to entities and entities to response DTOs. |
| [IngredientPackageMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/mapper/IngredientPackageMapper.java) | Converts package requests and entities into forms used by the service and API. |
| [IngredientPackageRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/repository/IngredientPackageRepository.java) | Queries packages by business and ingredient, checks names, and supports scoped lookups. |
| [IngredientRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/repository/IngredientRepository.java) | Queries business ingredients by name, active status, base unit, and ID. |
| [IngredientPackageServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientPackageServiceImpl.java) | Validates scoped package changes, protects packages used in active recipes, and evicts affected caches. |
| [IngredientServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientServiceImpl.java) | Enforces ingredient naming, active recipe dependencies, and archive or restore rules. |
| [IngredientPackageService.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/service/IngredientPackageService.java) | Defines package management operations for controllers and recipe configuration. |
| [IngredientService.java](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/service/IngredientService.java) | Defines ingredient management operations for controllers and other modules. |

### Products

| File | Role |
| --- | --- |
| [ProductCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/product/cache/ProductCacheService.java) | Loads and evicts product lists and individual product responses. |
| [ProductController.java](src/main/java/com/dukanKhataBackend/demo/modules/product/controller/ProductController.java) | Exposes product management and creation with a recipe in one request. |
| [CreateProductRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/product/dto/request/CreateProductRequest.java) | Validates product details, tracking type, selling price, and optional inventory settings. |
| [CreateProductWithRecipeRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/product/dto/request/CreateProductWithRecipeRequest.java) | Combines the product and recipe configuration used in atomic setup. |
| [UpdateProductRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/product/dto/request/UpdateProductRequest.java) | Validates editable product details and optional changes to inventory policy. |
| [ProductResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/product/dto/response/ProductResponse.java) | Returns catalog, selling, tracking, and per-serving recipe settings. |
| [ProductWithRecipeResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/product/dto/response/ProductWithRecipeResponse.java) | Returns the product and recipe created or updated together. |
| [Product.java](src/main/java/com/dukanKhataBackend/demo/modules/product/entity/Product.java) | Maps a product, its inventory policy, estimated cost, and per-serving ingredients. |
| [ProductTrackingType.java](src/main/java/com/dukanKhataBackend/demo/modules/product/enums/ProductTrackingType.java) | Distinguishes batch-based items from quantity-based products. |
| [ProductMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/product/mapper/ProductMapper.java) | Normalizes product input and builds API responses with their inventory settings. |
| [ProductRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/product/repository/ProductRepository.java) | Finds scoped products, checks normalized names, and provides a locking lookup. |
| [ProductServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/product/service/impl/ProductServiceImpl.java) | Validates finished-stock and per-serving recipe policies, manages products, and evicts dependent caches. |
| [ProductRecipeService.java](src/main/java/com/dukanKhataBackend/demo/modules/product/service/ProductRecipeService.java) | Coordinates product and recipe operations in a shared transaction. |
| [ProductService.java](src/main/java/com/dukanKhataBackend/demo/modules/product/service/ProductService.java) | Defines catalog reads and product create, update, archive, and restore operations. |

### Recipes

| File | Role |
| --- | --- |
| [RecipeCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/cache/RecipeCacheService.java) | Caches active recipes, individual versions, and version history with their ingredient snapshots. |
| [CalculationValidator.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/CalculationValidator.java) | Checks recipe quantities, loss percentages, batch counts, and serving limits. |
| [MeasurementConversionService.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/MeasurementConversionService.java) | Converts recipe quantities into base units using measurement or package data. |
| [CalculatedIngredient.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/model/CalculatedIngredient.java) | Carries an ingredient request, its resolved catalog references, and its conversion result. |
| [MeasurementConversionResult.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/model/MeasurementConversionResult.java) | Carries the base unit, conversion factor, and normalized quantity for one ingredient. |
| [RecipeCalculationResult.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/model/RecipeCalculationResult.java) | Carries the computed recipe preview and the ingredient details used to build it. |
| [RecipeCalculationService.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/calculation/RecipeCalculationService.java) | Computes yield, production loss, servings, and scaled ingredient requirements for recipes. |
| [RecipeController.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/controller/RecipeController.java) | Exposes recipe previews, configuration changes, active versions, history, and archive routes. |
| [CreateRecipeRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/CreateRecipeRequest.java) | Validates the recipe's output mode, loss settings, and ingredient list. |
| [RecipeConfigurationRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/RecipeConfigurationRequest.java) | Validates a recipe configuration that can reference or create ingredients and packages. |
| [RecipeIngredientConfigurationRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/RecipeIngredientConfigurationRequest.java) | Validates how a configuration line selects an ingredient and, when needed, a package size. |
| [RecipeIngredientRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/RecipeIngredientRequest.java) | Validates one recipe ingredient, quantity, measurement unit, and optional package reference. |
| [RecipePreviewRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/RecipePreviewRequest.java) | Combines a recipe draft with the batch count to calculate. |
| [UpdateRecipeConfigurationRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/UpdateRecipeConfigurationRequest.java) | Carries a recipe configuration edit and the expected current version. |
| [UpdateRecipeRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/request/UpdateRecipeRequest.java) | Carries a recipe edit with the version expected by the client. |
| [RecipeIngredientResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/response/RecipeIngredientResponse.java) | Returns the original measurement, package details, and normalized quantity for one recipe line. |
| [RecipePreviewResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/response/RecipePreviewResponse.java) | Returns per-batch yields, total ingredient use, servings, and estimated revenue. |
| [RecipeResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/dto/response/RecipeResponse.java) | Returns a versioned recipe, its ingredient snapshots, and its calculated output. |
| [ProductRecipe.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/entity/ProductRecipe.java) | Maps a recipe version, calculation settings, and active state. |
| [RecipeIngredient.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/entity/RecipeIngredient.java) | Maps the ingredient and package snapshots for one recipe version. |
| [BatchCalculationMode.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/enums/BatchCalculationMode.java) | Defines individual-batch and combined-volume calculation modes. |
| [MeasurementUnit.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/enums/MeasurementUnit.java) | Lists accepted recipe measurement units, including packages. |
| [ProductionLossMode.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/enums/ProductionLossMode.java) | Defines how a recipe accounts for production loss or manual output. |
| [RecipeOutputMode.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/enums/RecipeOutputMode.java) | Distinguishes volume-based recipes from those with a fixed yield. |
| [RecipeIngredientMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/mapper/RecipeIngredientMapper.java) | Builds persisted ingredient snapshots and API rows from normalized quantities. |
| [RecipeMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/mapper/RecipeMapper.java) | Maps recipe calculations and versions into entities and response DTOs. |
| [ProductRecipeRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/repository/ProductRecipeRepository.java) | Queries active and historical recipe versions and finds the latest version number. |
| [RecipeIngredientRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/repository/RecipeIngredientRepository.java) | Retrieves ingredient snapshots and checks whether a catalog item is used by an active recipe. |
| [RecipeBusinessAccess.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/security/RecipeBusinessAccess.java) | Checks business ownership and provides the active-business lock used by inventory and ledger writes. |
| [RecipeServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/service/impl/RecipeServiceImpl.java) | Enforces recipe eligibility and version checks, then stores the recipe and ingredient snapshots. |
| [RecipeConfigurationResolver.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/service/RecipeConfigurationResolver.java) | Resolves, reuses, or creates ingredients and packages for a recipe configuration. |
| [RecipeService.java](src/main/java/com/dukanKhataBackend/demo/modules/recipe/service/RecipeService.java) | Defines recipe previews, version creation and updates, history, and archival. |

### Inventory

| File | Role |
| --- | --- |
| [InventoryCacheKey.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/cache/InventoryCacheKey.java) | Builds business-scoped keys for item, list, low-stock, and summary cache entries. |
| [InventoryCacheNames.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/cache/InventoryCacheNames.java) | Defines the inventory cache regions and their configured lifetimes. |
| [InventoryCacheService.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/cache/InventoryCacheService.java) | Handles inventory cache reads, database fallback, and invalidation after commit. |
| [InventoryCostCalculator.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/calculation/InventoryCostCalculator.java) | Computes per-unit and weighted-average stock costs with the database's cost precision. |
| [InventoryQuantityCalculator.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/calculation/InventoryQuantityCalculator.java) | Converts package and metric quantities and enforces base-unit precision. |
| [ProductionConsumptionCalculator.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/calculation/ProductionConsumptionCalculator.java) | Combines recipe requirements and calculates deductions for tracked ingredients. |
| [StockCalculationEngine.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/calculation/StockCalculationEngine.java) | Computes before and after quantities, movement values, and average cost for stock changes. |
| [StockCalculationResult.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/calculation/StockCalculationResult.java) | Returns stock balances, movement quantity and value, and unit costs from a calculation. |
| [InventoryController.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryController.java) | Handles inventory initialization, tracking, adjustments, losses, summaries, and movement history. |
| [InitializeInventoryRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/InitializeInventoryRequest.java) | Validates the item type, its single matching reference, opening stock, and a low-stock threshold. |
| [InventoryFilterRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/InventoryFilterRequest.java) | Holds list filters and defaults for ordering and paging inventory. |
| [OpeningStockRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/OpeningStockRequest.java) | Validates the starting quantity, starting cost, and optional ingredient package. |
| [StockAdjustmentRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/StockAdjustmentRequest.java) | Restricts manual corrections to supported adjustment directions. |
| [StockLossRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/StockLossRequest.java) | Validates the loss quantity and reason and restricts the movement to a loss type. |
| [StockMovementFilterRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/StockMovementFilterRequest.java) | Holds movement filters, a date range, and pagination settings. |
| [UpdateIngredientTrackingRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/UpdateIngredientTrackingRequest.java) | Validates the requested tracking state and related opening-stock or reconciliation fields. |
| [UpdateMinimumStockRequest.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/request/UpdateMinimumStockRequest.java) | Validates the new threshold used to flag low stock. |
| [InventoryItemResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/response/InventoryItemResponse.java) | Shows one stock balance with valuation, its tracking state, and alert flags. |
| [InventoryPageResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/response/InventoryPageResponse.java) | Wraps paged inventory or history results with navigation metadata. |
| [InventorySummaryResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/response/InventorySummaryResponse.java) | Returns inventory counts, stock alerts, and total stock value for a business. |
| [StockMovementResponse.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/dto/response/StockMovementResponse.java) | Returns a ledger movement with before and after balances, costing, and source references. |
| [InventoryItem.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/entity/InventoryItem.java) | Maps the current item balance, average unit cost, threshold, and optimistic lock version. |
| [StockMovement.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/entity/StockMovement.java) | Maps the recorded quantity and unit-cost snapshot for a stock movement. |
| [InventoryItemType.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/enums/InventoryItemType.java) | Distinguishes ingredient stock from product stock. |
| [StockMovementType.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/enums/StockMovementType.java) | Names the supported stock events and identifies whether each moves stock in or out. |
| [InventoryItemMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/mapper/InventoryItemMapper.java) | Builds inventory response rows and derives stock valuation and alert flags. |
| [StockMovementMapper.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/mapper/StockMovementMapper.java) | Builds movement responses with their signed quantities, values, and paging metadata. |
| [InventoryItemRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/repository/InventoryItemRepository.java) | Reads scoped balances, filtered pages, aggregate inventory totals, and locked items. |
| [StockMovementHistoryQuery.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/repository/StockMovementHistoryQuery.java) | Builds filtered and ordered movement history queries for a business. |
| [StockMovementRepository.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/repository/StockMovementRepository.java) | Stores and reads movements by business, item, type, and source reference. |
| [InventoryServiceImpl.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/service/impl/InventoryServiceImpl.java) | Coordinates tracking changes, stock calculations, persisted movements, and cache eviction. |
| [InventoryItemDetailsResolver.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/service/InventoryItemDetailsResolver.java) | Resolves names and tracking status from the ingredient and product catalogs in batches. |
| [InventoryService.java](src/main/java/com/dukanKhataBackend/demo/modules/inventory/service/InventoryService.java) | Defines stock writes and read operations for the inventory API and its callers. |

### Expense, purchase, production, Day Entry, credit, and finance

| File | Role |
| --- | --- |
| [CustomerCreditController.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/CustomerCreditController.java) | Exposes customer records, credit, repayments, reversals, and daily credit totals. |
| [CustomerCreditLedger.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/CustomerCreditLedger.java) | Maintains customer transactions and balances and supplies pending credit to Day Entry. |
| [CustomerCreditRequests.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/CustomerCreditRequests.java) | Defines and validates the customer, credit, and payment request bodies. |
| [DayEntryController.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/DayEntryController.java) | Exposes daily catalog, preview, save, correction, cancellation, history, and summary routes. |
| [DayEntryLedger.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/DayEntryLedger.java) | Coordinates production, sales, stock movements, revisions, and customer credit for each day entry. |
| [DayEntryRequests.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/DayEntryRequests.java) | Validates daily entry inputs and correction requests and carries the existing retry payload shape. |
| [ExpenseLedger.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/ExpenseLedger.java) | Manages expense categories, manual and purchase-linked expenses, payments, and cancellations. |
| [FinanceController.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/FinanceController.java) | Exposes financial reporting and creation or reversal of financial adjustments. |
| [FinancialAdjustments.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/FinancialAdjustments.java) | Records and reverses refunds, discounts, and the cost of discarded production. |
| [FinancialReports.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/FinancialReports.java) | Builds dashboard totals, trends, balances, stock information, and breakdowns from the ledgers. |
| [LedgerRequests.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/LedgerRequests.java) | Validates expense, payment, supplier purchase, and production request bodies. |
| [LedgerStore.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/LedgerStore.java) | Runs bound JDBC queries and converts database rows, dates, and nested results to API-friendly values. |
| [LedgerSupport.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/LedgerSupport.java) | Shares business access, request retries, money conversions, and stock movement recording among ledger services. |
| [OperationsController.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/OperationsController.java) | Routes expense, purchase, and production APIs to the relevant ledgers. |
| [ProductionLedger.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/ProductionLedger.java) | Previews and records batch yield, costs, and inventory consumption, then handles allowed reversals. |
| [PurchaseLedger.java](src/main/java/com/dukanKhataBackend/demo/modules/operations/PurchaseLedger.java) | Converts invoice quantities to base units, receives tracked stock, and creates the purchase expense. |

### Java tests

| File | Role |
| --- | --- |
| [DemoApplicationTests.java](src/test/java/com/dukanKhataBackend/demo/DemoApplicationTests.java) | Verifies that the Spring Boot application context starts. |
| [LoginCorsTest.java](src/test/java/com/dukanKhataBackend/demo/LoginCorsTest.java) | Checks browser preflight, CSRF requirements, and anonymous profile requests. |
| [IngredientCacheServiceTest.java](src/test/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientCacheServiceTest.java) | Tests ingredient cache-loading methods and missing or empty results. |
| [IngredientPackageCacheServiceTest.java](src/test/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientPackageCacheServiceTest.java) | Tests scoped loading of cached package lists and detail responses. |
| [IngredientPackageServiceImplTest.java](src/test/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientPackageServiceImplTest.java) | Tests package validation, access checks, lifecycle rules, and cache calls. |
| [IngredientServiceImplTest.java](src/test/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientServiceImplTest.java) | Tests ingredient validation, authorization, lifecycle rules, and caching. |
| [InventoryCacheInvalidationTest.java](src/test/java/com/dukanKhataBackend/demo/modules/inventory/cache/InventoryCacheInvalidationTest.java) | Checks that invalidation occurs after commit, skips rollback, and continues after individual cache failures. |
| [InventoryCacheReadTest.java](src/test/java/com/dukanKhataBackend/demo/modules/inventory/cache/InventoryCacheReadTest.java) | Checks scoped cache keys, database fallback, and cache behavior for missing results. |
| [InventoryControllerTest.java](src/test/java/com/dukanKhataBackend/demo/modules/inventory/controller/InventoryControllerTest.java) | Exercises HTTP routing, owner authorization, input validation, and response mapping using a mocked service. |
| [InventoryServiceImplTest.java](src/test/java/com/dukanKhataBackend/demo/modules/inventory/service/impl/InventoryServiceImplTest.java) | Tests initialization, tracking, adjustments, reconciliation, and inventory reads through the service. |
| [FinancialIntegrationTest.java](src/test/java/com/dukanKhataBackend/demo/modules/operations/FinancialIntegrationTest.java) | Checks sale costing, refunds, cancellation, and customer credit against PostgreSQL. |
| [OperationsIntegrationTest.java](src/test/java/com/dukanKhataBackend/demo/modules/operations/OperationsIntegrationTest.java) | Checks purchase totals, stock valuation, payments, retries, and business isolation against PostgreSQL. |
| [RecipeCacheServiceTest.java](src/test/java/com/dukanKhataBackend/demo/modules/recipe/cache/RecipeCacheServiceTest.java) | Checks recipe cache loading, version order, and ingredient snapshot responses. |
| [RecipeCalculationServiceTest.java](src/test/java/com/dukanKhataBackend/demo/modules/recipe/calculation/RecipeCalculationServiceTest.java) | Checks measurement conversion, yield, loss, and scaled recipe calculations. |
| [RecipeServiceImplTest.java](src/test/java/com/dukanKhataBackend/demo/modules/recipe/service/impl/RecipeServiceImplTest.java) | Tests ownership, recipe eligibility, version conflicts, archival, and cache behavior. |
| [Part11CacheIntegrationTest.java](src/test/java/com/dukanKhataBackend/demo/Part11CacheIntegrationTest.java) | Verifies profile and catalog caching, recipe behavior, and Redis invalidation. |
| [Part12InventoryIntegrationTest.java](src/test/java/com/dukanKhataBackend/demo/Part12InventoryIntegrationTest.java) | Runs real database inventory and Redis cache scenarios, including concurrent writes and rollbacks. |
| [RedisAuthenticationTests.java](src/test/java/com/dukanKhataBackend/demo/RedisAuthenticationTests.java) | Tests session login, cookie and CSRF behavior, and Redis eviction after commit. |

### Application configuration

| File | Role |
| --- | --- |
| [src/main/resources/application-dev.yml](src/main/resources/application-dev.yml) | Configures loopback Redis defaults and the development session cookie. |
| [src/main/resources/application-prod.yml](src/main/resources/application-prod.yml) | Reserves the production profile overrides. |
| [src/main/resources/application.yaml](src/main/resources/application.yaml) | Configures PostgreSQL, Flyway, Hibernate, Redis, the HTTP server, sessions, and log levels. |

### Flyway migrations

Flyway applies these migrations in version order and checks the checksum of each applied migration.

| File | Role |
| --- | --- |
| [src/main/resources/db/migration/V1__create_users_table.sql](src/main/resources/db/migration/V1__create_users_table.sql) | Creates the user table and its account constraints. |
| [src/main/resources/db/migration/V2__create_businesses_table.sql](src/main/resources/db/migration/V2__create_businesses_table.sql) | Creates owner-linked businesses and an owner lookup index. |
| [src/main/resources/db/migration/V3__create_products_table.sql](src/main/resources/db/migration/V3__create_products_table.sql) | Creates product data with business-scoped name uniqueness and active-product indexes. |
| [src/main/resources/db/migration/V4__create_recipe_management_tables.sql](src/main/resources/db/migration/V4__create_recipe_management_tables.sql) | Adds ingredient and package catalogs, recipe versions, and recipe ingredient snapshots. |
| [src/main/resources/db/migration/V5__create_inventory_management_tables.sql](src/main/resources/db/migration/V5__create_inventory_management_tables.sql) | Adds tracking flags, inventory balances, stock movements, and their supporting constraints. |
| [src/main/resources/db/migration/V6__create_expenses.sql](src/main/resources/db/migration/V6__create_expenses.sql) | Adds the original expense table and its optional link to a purchase stock movement. |
| [src/main/resources/db/migration/V7__upgrade_expense_management.sql](src/main/resources/db/migration/V7__upgrade_expense_management.sql) | Adds categories and a payment ledger and carries existing expense amounts forward in paise. |
| [src/main/resources/db/migration/V8__create_purchase_management.sql](src/main/resources/db/migration/V8__create_purchase_management.sql) | Adds invoices and invoice lines, links purchase expenses, and records request keys for retries. |
| [src/main/resources/db/migration/V9__create_production_management.sql](src/main/resources/db/migration/V9__create_production_management.sql) | Adds production batches and snapshots of ingredient consumption and costs. |
| [src/main/resources/db/migration/V10__create_unified_day_entry.sql](src/main/resources/db/migration/V10__create_unified_day_entry.sql) | Adds daily revisions with sales and links to production batches. |
| [src/main/resources/db/migration/V11__customer_credit_and_day_reconciliation.sql](src/main/resources/db/migration/V11__customer_credit_and_day_reconciliation.sql) | Adds customers, credit transactions, itemized credit, and links to daily revisions. |
| [src/main/resources/db/migration/V12__financial_reporting.sql](src/main/resources/db/migration/V12__financial_reporting.sql) | Adds credit metadata and database views for financial events and daily totals. |
| [src/main/resources/db/migration/V13__financial_adjustments.sql](src/main/resources/db/migration/V13__financial_adjustments.sql) | Records refunds, discounts, and waste and incorporates them into the reporting views. |
| [src/main/resources/db/migration/V14__made_to_order.sql](src/main/resources/db/migration/V14__made_to_order.sql) | Adds product inventory policies, per-serving ingredient use, and sales cost methods. |

### Build and deployment

| File | Role |
| --- | --- |
| [.gitattributes](.gitattributes) | Specifies line endings for the Unix and Windows wrapper scripts. |
| [.gitignore](.gitignore) | Excludes local environment settings, IDE files, build output, and backups. |
| [.mvn/wrapper/maven-wrapper.properties](.mvn/wrapper/maven-wrapper.properties) | Pins the Maven version and distribution used by both wrapper scripts. |
| [compose.inventory-test.yml](compose.inventory-test.yml) | Defines disposable PostgreSQL and Redis on ports 15432 and 16379. |
| [mvnw](mvnw) | Runs the Maven wrapper on Unix-compatible shells. |
| [mvnw.cmd](mvnw.cmd) | Runs the Maven wrapper on Windows. |
| [pom.xml](pom.xml) | Declares the Java version, Spring Boot dependencies, plugins, and Maven test configuration. |
| [src/.env.example](src/.env.example) | Reserves a place for sample environment variables. |
| [src/.github/workflows/ ci-cd.yml](src/.github/workflows/%20ci-cd.yml) | Reserves an empty file for a CI workflow under the source directory. |
| [src/docker-compose.yml](src/docker-compose.yml) | Runs local development Redis with its loopback port and health check. |
| [src/k8s/configmap.yml](src/k8s/configmap.yml) | Reserves a Kubernetes ConfigMap manifest. |
| [src/k8s/deployment.yml](src/k8s/deployment.yml) | Reserves a Kubernetes Deployment manifest. |
| [src/k8s/secret.example.yml](src/k8s/secret.example.yml) | Reserves a Kubernetes Secret example. |
| [src/k8s/service.yml](src/k8s/service.yml) | Reserves a Kubernetes Service manifest. |

### Verification scripts and fixtures

The HTTP scenarios create data. Run them against an API wired to a disposable PostgreSQL and Redis instance.

| File | Role |
| --- | --- |
| [scripts/Run-Part11Regression.cmd](scripts/Run-Part11Regression.cmd) | Runs the Part 11 Maven regression checks from Windows. |
| [VERIFICATION.txt](VERIFICATION.txt) | Records findings and test commands from an earlier inventory verification. |
| [verification/CostVerification.java](verification/CostVerification.java) | Provides a standalone check for inventory and production cost arithmetic. |
| [verification/M1-M10-Verification-Results.txt](verification/M1-M10-Verification-Results.txt) | Records the earlier unified workflow verification results. |
| [verification/verify_customer_credit.sql](verification/verify_customer_credit.sql) | Checks customer transactions, pending credit, day links, and stock effects in SQL. |
| [verification/verify_customer_credit_http.py](verification/verify_customer_credit_http.py) | Walks a disposable business through giving credit, settling balances, and posting or reversing a day entry. |
| [verification/verify_m1_m10.sql](verification/verify_m1_m10.sql) | Checks linked purchases, production, sales, and daily revisions in SQL. |
| [verification/verify_parts_13_17.sql](verification/verify_parts_13_17.sql) | Checks expense, purchase, and production records and their relationships in SQL. |
| [verification/verify_unified_http.py](verification/verify_unified_http.py) | Verifies purchases, weighted costs, combined production and sales, retries, and cancellation through the API. |
| [Verify-Inventory.ps1](Verify-Inventory.ps1) | Starts disposable services and runs the inventory-era Maven verification flow. |

### Postman collections and environments

| File | Role |
| --- | --- |
| [postman/DukaanKhata-Development.postman_environment.json](postman/DukaanKhata-Development.postman_environment.json) | Defines development variables for Postman requests in this repository. |
| [postman/DukaanKhata-M1-M10.postman_collection.json](postman/DukaanKhata-M1-M10.postman_collection.json) | Provides API requests for the combined purchase and Day Entry workflows. |
| [postman/DukaanKhata-M1-M10.postman_environment.json](postman/DukaanKhata-M1-M10.postman_environment.json) | Defines the base URL and fixture variables used by the M1–M10 collection. |
| [postman/DukaanKhata-Parts13-17.postman_collection.json](postman/DukaanKhata-Parts13-17.postman_collection.json) | Provides requests for expense, supplier purchase, and production scenarios. |

### Project notes and release scripts

| File | Role |
| --- | --- |
| [Apply-InventoryRepair.ps1](Apply-InventoryRepair.ps1) | Checks the inventory repair bundle and backs up target files before copying replacements. |
| [Apply-Part12.9.ps1](Apply-Part12.9.ps1) | Checks and applies the historical inventory controller patch. |
| [AUTH-DATA-FLOW.md](AUTH-DATA-FLOW.md) | Traces registration, login, CSRF, Redis sessions, authenticated requests, and logout. |
| [HELP.md](HELP.md) | Provides local setup notes and Spring reference links. |
| [M1-M10-GUIDE.md](M1-M10-GUIDE.md) | Explains the combined purchase, inventory, production, and Day Entry workflows. |
| [Part12.9-Implementation-Guide.md](Part12.9-Implementation-Guide.md) | Documents the original inventory HTTP contract and its release verification. |
| [PART20-CREDIT-FLOW-GUIDE.md](PART20-CREDIT-FLOW-GUIDE.md) | Explains customer credit and how transactions are reconciled when saving a day. |
| [PARTS-13-17-GUIDE.md](PARTS-13-17-GUIDE.md) | Documents categories, expenses, purchases, production, and their verification steps. |
| [patch-manifest.json](patch-manifest.json) | Lists the expected file digests used by the historical repair scripts. |
| [README-12.10.md](README-12.10.md) | Documents inventory caching and its local verification setup. |
| [README.md](README.md) | Records the inventory startup repair and links to the current project guide. |

### Historical reports

| File | Role |
| --- | --- |
| [reports/Part-11-Development-Progress.md](reports/Part-11-Development-Progress.md) | Records the Part 11 development checklist and milestone status. |
| [reports/Part-11.10.3-Final-Completion-Report.md](reports/Part-11.10.3-Final-Completion-Report.md) | Summarizes the earlier completion and regression evidence. |
| [reports/Part-11.10.3-Regression-Test-Report.csv](reports/Part-11.10.3-Regression-Test-Report.csv) | Records individual regression results for the Part 11 work. |
| [reports/Part-11.10.3.7-Live-Redis-Cache-Report.csv](reports/Part-11.10.3.7-Live-Redis-Cache-Report.csv) | Records Redis cache observations from a live verification run. |
| [reports/Part-11.10.3.7-Redis-Cache-Report.csv](reports/Part-11.10.3.7-Redis-Cache-Report.csv) | Records the Redis cache regions and verification observations. |
| [reports/Part-11.10.3.7-Redis-Verification-Report.md](reports/Part-11.10.3.7-Redis-Verification-Report.md) | Explains the earlier Redis checks and their results. |
| [reports/Part-11.10.3.8-API-Test-Report.md](reports/Part-11.10.3.8-API-Test-Report.md) | Summarizes the earlier API verification scenarios and results. |
| [reports/Part-11.10.3.8-Live-Postman-Test-Report.json](reports/Part-11.10.3.8-Live-Postman-Test-Report.json) | Captures a live Postman test execution. |
| [reports/Part-11.10.3.8-Postman-Collection.json](reports/Part-11.10.3.8-Postman-Collection.json) | Preserves the Part 11 API collection used for historical verification. |
| [reports/Part-11.10.3.8-Postman-Environment.json](reports/Part-11.10.3.8-Postman-Environment.json) | Provides the environment template for that collection. |
| [reports/Part-11.10.3.8-Postman-Test-Report.json](reports/Part-11.10.3.8-Postman-Test-Report.json) | Records a Postman test run in machine-readable form. |
| [reports/Part-11.10.4.4-Test-Report.csv](reports/Part-11.10.4.4-Test-Report.csv) | Summarizes the test results for one Part 11 verification milestone. |
| [reports/Part-11.10.4.6-Regression-Execution.log](reports/Part-11.10.4.6-Regression-Execution.log) | Captures the console output from a historical Maven regression run. |
| [reports/Part-11.10.4.9-Final-Verification-Report.md](reports/Part-11.10.4.9-Final-Verification-Report.md) | Summarizes the final Part 11 verification evidence. |
| [reports/Part-11.10.4.9-Source-Code-Review.md](reports/Part-11.10.4.9-Source-Code-Review.md) | Records the findings from the Part 11 code review. |
| [reports/run-ingredient-package-verification.mjs](reports/run-ingredient-package-verification.mjs) | Uses API, database, Redis, and Newman checks to assemble ingredient package reports. |

### Local project files

| File | Role |
| --- | --- |
| [d'](d%27) | Contains a saved terminal help screen. |
| [demo.iml](demo.iml) | Describes the Maven module for IntelliJ IDEA. |
| [set](set) | Contains an empty file with no project role. |
| [abc3](src/main/java/com/dukanKhataBackend/demo/modules/business/abc3) | Contains a PowerShell environment snippet in the business package directory. |
| [abc](src/main/java/com/dukanKhataBackend/demo/modules/business/dto/abc) | Contains an empty placeholder in the business DTO directory. |
| [IngredientServiceImpl.java.bak](src/main/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientServiceImpl.java.bak) | Holds a previous copy of the ingredient service. |
| [IngredientServiceImplTest.java.bak](src/test/java/com/dukanKhataBackend/demo/modules/ingredient/service/impl/IngredientServiceImplTest.java.bak) | Holds a previous copy of the ingredient service tests. |

## Verification

The Maven suite includes unit tests, Spring MVC tests, and opt-in integration tests for Redis authentication, Part 11 caching, Part 12 inventory, and the financial ledgers. The Compose test configuration supplies the disposable database and cache used by those integration tests.

All 182 Maven tests passed with the opt-in integration suites enabled. All three SQL verification scripts ran on disposable PostgreSQL, including the historical fixture script against a V9 schema. The standalone Java check passed its 11 cost and quantity assertions. Both Python HTTP scripts passed syntax checks. Live execution requires `httpx`, and the customer credit script also uses IANA timezone data. Both dependencies were unavailable in this environment.
