# Development

## Requirements

- Java 21
- Node.js 20 or later and npm
- Docker Compose

## Local workflow

Start PostgreSQL with `docker compose -f deploy/docker-compose.dev.yml up -d` from the repository root. Start the API with `.\mvnw.cmd spring-boot:run` from `backend/` and the Vite development server with `npm ci` followed by `npm run dev` from `frontend/`.

The API connects to `jdbc:postgresql://localhost:5433/beepbite` by default. Override the connection with `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`.

Product lookup checks the local database before using providers. The provider order is configured with `beepbite.products.provider-order` in `backend/src/main/resources/application.properties`. Open Food Facts requests use the configurable `beepbite.providers.open-food-facts.user-agent` value; set a descriptive User-Agent when deploying. Requests use 3-second connection and 5-second read timeouts, which count as provider failures.

Barcodes that every provider reported as unknown are cached in memory, so repeated scans of the same unknown code do not call the providers again. Entries last `beepbite.products.unknown-barcode-ttl` (default `24h`, `0` turns the cache off), and at most 1000 are kept. A miss is not cached when any provider failed, because that provider might know the code. The cache is checked after the local database, so a product created by hand is found at once. A restart clears the cache.

Photo uploads (`POST /api/scans/photo`) are limited by `beepbite.scans.photo-max-size` (default `10MB`), which also sets Spring's multipart file limit. If you raise it, raise `spring.servlet.multipart.max-request-size` and the reverse proxy's upload limit too. Photos are decoded with ZXing (`com.google.zxing:core` only). The image is read downscaled to at most 1600 px on its longest side, to keep memory low on the Pi.

Timestamps are stored in UTC (`TIMESTAMPTZ`, `Instant`). Days are counted in the zone set by `beepbite.timezone` (default `Europe/Warsaw`). Use the `Clock` and `ZoneId` beans from `TimeConfiguration` instead of calling `Instant.now()` in services, so tests can fix the time.

Consumption entries store the quantity, the optional unit and the amount in g or ml. Their nutrients are computed from the product's current data when they are read (`Nutrients`), not stored. The built-in water product is created by migration `V3` and found by `product.builtin_key = 'WATER'`.

Services throw `BadRequestException`, `NotFoundException` or `ConflictException` (package `com.beepbite.common`) for 400, 404 and 409. With `server.error.include-message=always` the message reaches the client.

`ConsumptionApiIntegrationTests` and `SummaryApiIntegrationTests` start the whole application on a random port and need the dev PostgreSQL, like `ProductPersistenceTests` and `BeepBiteApplicationTests`. `SummaryApiIntegrationTests` runs the summary SQL. It writes entries on a random day before 2000, deletes them afterwards and puts the daily targets back. The other tests run without a database.

The endpoints are described in `docs/api.md`.

## Frontend

The Vite development server forwards `/api` to the backend at `http://localhost:8080` (see `frontend/vite.config.ts`), so start the API first. In production nginx serves the React build and the API from one address (`deploy/nginx.conf`, see `docs/deployment.md`). The upload limit there (`client_max_body_size`) must stay above `beepbite.scans.photo-max-size`.

The app is mobile-first: one column on phones, two columns from 760 px wide. The dashboard (`src/App.tsx`) shows one day: today by default, or an earlier day at `#day=YYYY-MM-DD` (`src/components/DayNav.tsx` has previous and next day, a date picker and a "Today" button). Each day is a history entry, so the browser's back button and a reload keep it. Days come from `GET /api/summary/daily?date=` and `GET /api/entries?date=`, counted in the configured zone. Today in that zone (`todayIn` in `src/format.ts`) is the latest day: a later or invalid date in the URL shows today. The earliest day is 1 January 2000 (`FIRST_DAY`, also for dates in the URL), so the partial years a desktop date field reports while a year is typed are ignored. The dashboard reloads when the app returns to the foreground: today moves on to the new date, an earlier day stays shown. On an earlier day the water quick-add is hidden, because new entries are always logged now; logging an item or saving targets returns to today. The add-item screen opens at `#add` and the daily targets at `#targets`, so the browser's back button returns to the dashboard, which then reloads. The product list opens at `#products` and a product's edit form at `#product=ID`. A product name in the day's entries and the "Edit this product" button after a scan link to the edit form. Saving goes back to where the form was opened from, or to the product list when the form was opened directly by its address. "New product" on the product list opens `#new-product`, which adds a product without logging it (fruit, home-made food), then shows the list with the new product first.

| File | Purpose |
|---|---|
| `src/api.ts` | Typed client for the endpoints in `docs/api.md`. Errors become `ApiError` with the backend's `message` |
| `src/format.ts` | Labels, units, numbers and times |
| `src/components/ProgressBars.tsx` | Calories, protein, fat, carbohydrates, salt and water against the daily targets. The bar is full at the max, or at the min when there is no max, and a tick marks the min when both are set. It notes entries whose product lacks the nutrient |
| `src/components/MacroDonut.tsx` | Calories from protein (4 kcal/g), carbohydrates (4 kcal/g) and fat (9 kcal/g), as a Recharts donut with a text legend |
| `src/components/EntryList.tsx` | The shown day's entries with edit (time, quantity, unit) and delete. Editing keeps the meal label |
| `src/components/WaterQuickAdd.tsx` | One button per unit of the built-in water product. Water is shown in ml (1 g of water is 1 ml) |
| `src/barcode.ts` | Checks a typed EAN-13, EAN-8 or UPC-A code (length and check digit) before it is sent, and turns UPC-A into EAN-13 with a leading 0, like the backend |
| `src/components/AddItem.tsx` | The add-item screen: typed barcode (`source` `MANUAL`), photo upload (`POST /api/scans/photo`) or product name (`ProductSuggest`), and a result banner. A product created here, after a scan or on its own, is offered for logging. Green for `KNOWN`, `NEW`, a picked product and a saved manual product, amber for `NOT_FOUND`, red for `ERROR`, `NO_BARCODE` and failed requests. Phones that support it vibrate. The photo field has `capture="environment"`, so phones open the camera and desktops a file picker |
| `src/components/LogProduct.tsx` | Logs a found product for now, starting from its default portion (`GET /api/products/{id}/default-portion`) |
| `src/components/TargetsForm.tsx` | The daily targets screen: min and max per nutrient (`GET /api/targets/daily`), empty for no limit. Saving checks that min is not above max, sends `PUT /api/targets/daily/{nutrient}` only for the changed nutrients, shows the backend's message when one is refused, and returns to the dashboard. A target saved before a failure is not sent again on retry |
| `src/components/ManualProductForm.tsx` | Creates a product (`POST /api/products`), with nutrients per 100 g or ml, an optional serving size and named portions. After a `NOT_FOUND` scan it saves the scanned barcode. Opened on its own it has an optional barcode field, checked and normalized like a typed barcode. The backend checks the ranges and its message is shown |
| `src/components/NewProductPage.tsx` | The `#new-product` screen: the product form on its own, saving without logging |
| `src/components/ProductSuggest.tsx` | The name field on the add-item screen. From 2 characters and 300 ms after the last keystroke it asks for at most 10 local products (`GET /api/products?query=&page=0&size=10`, name, brand or barcode, ignoring case) and lists name, brand and kcal per 100 g or ml. Only the latest answer is shown. Arrow keys, Enter and Escape work, and a tap picks. Picking opens the log form, like a found scan. "New product" (or "Create a product" after a search, with the typed name) opens the product form without a barcode. Open Food Facts is not searched here, because its search allows only about 10 requests a minute |
| `src/components/productFields.tsx` | Nutrient fields, number parsing and the portion rows shared by the create and edit forms |
| `src/components/ProductsPage.tsx` | The product list (`GET /api/products`): search by name, brand or barcode (sent 300 ms after the last keystroke, the latest search wins), newest first, 50 at a time with "Show more". Built-in and edited products carry a badge |
| `src/components/ProductEditForm.tsx` | Edits a product (`PUT /api/products/{id}`): name, brand, all nutrients, serving size and portions. It warns that past entries change too. The base unit cannot change, and built-in products are shown as not editable |

Times are shown and edited in the configured zone, not the browser's. The daily summary answers it as `timezone` (from `beepbite.timezone`), and `src/format.ts` converts with `Intl.DateTimeFormat`, including summer time, so an entry always appears on the day the backend counts it.

Tests use Vitest and Testing Library with a fake `fetch` (`src/test-api.ts`), so they need no backend.

## Adding a product provider

Implement `ProductProvider` as a Spring bean. Give it a stable, unique `name()` and implement `findByBarcode(Barcode)` to return a mapped product or `Optional.empty()` when the provider confirms the barcode is not found. Keep provider-specific response parsing in a mapper, as `OpenFoodFactsProvider` does with `OpenFoodFactsProductMapper`.

Treat a confirmed miss as `Optional.empty()`, not an exception. Throw `ProviderUnavailableException` for transient failures such as timeouts, HTTP 429, or 5xx responses. These count toward that provider's circuit breaker. Throw `ProductProviderException` for invalid responses or other provider errors; these do not trip the circuit breaker, but the lookup continues to the next provider. A miss does not count as a breaker failure.

The lookup service checks the local database first, calls providers in configured order, and saves the first product returned. Do not save products inside the provider. The local-first check also ensures an existing user-edited product is returned instead of being overwritten by provider data.

Register the provider by adding its exact `name()` value to `beepbite.products.provider-order` in `backend/src/main/resources/application.properties`. For example:

```properties
beepbite.products.provider-order=open-food-facts,example
```

Each configured name must match an available `ProductProvider`, or application startup fails. `ProductLookupService` obtains a separate circuit breaker from `CircuitBreakerRegistry` for each provider name; no provider-specific breaker bean is needed. The current shared defaults use a 10-call sliding window, at least 5 calls before evaluating the failure rate, a 50% failure threshold, and a 30-second open period. Add provider-specific settings, such as a base URL and descriptive User-Agent, to `application.properties` and wire them into that provider's HTTP client configuration.

Add tests for response mapping and provider status handling using mocked HTTP responses, not live API calls. Also test lookup behavior with stub `ProductProvider` implementations: configured order, local hits, misses versus errors, saving a fetched result, and breaker isolation. See `OpenFoodFactsProviderTests` and `ProductLookupServiceTests` for the existing patterns.

Run backend tests with `.\mvnw.cmd test` from `backend/`. Run frontend tests and a production build with `npm test` and `npm run build` from `frontend/`.