# Roadmap

The autopilot (`scripts/autopilot.sh`, see `docs/WORKFLOW.md`) works through the **Active** section from top to bottom. One item is one pull request. Tick an item (`[x]`) only when its PR is merged.

To enable more work, move items from **Backlog** into **Active**. Add acceptance criteria under an item whenever "done" is not obvious. Nothing in the Backlog is picked up automatically.

## Active (release 1, MVP)

- [x] 1. Skeleton: backend (Spring Boot, Maven, Java 21, Flyway, Postgres via `deploy/docker-compose.dev.yml`), frontend (Vite, React, TypeScript), README quick start, MIT license, GitHub Actions workflow that builds and tests both. CI is green on an empty app.
- [x] 2. Products and lookup: product and unit model with Flyway migrations, `ProductProvider` interface, Open Food Facts provider (descriptive `User-Agent`) with a Resilience4j circuit breaker per provider, negative cache for unknown barcodes, `POST /api/scans` returning `KNOWN`, `NEW`, `NOT_FOUND` or `ERROR`. Tests cover circuit-breaker behavior with a stubbed provider, and "not found" not counting as a failure.
- [x] 3. Barcode input: EAN-13, EAN-8 and UPC-A validation (UPC-A stored as EAN-13 with a leading 0), `POST /api/scans/photo` with ZXing decoding, `NO_BARCODE` answer, upload size limit and downscaling before decoding. Tests use sample barcode images.
- [x] 4. Consumption and manual products: consumption entry CRUD (consumed time, quantity, unit, optional meal label, default quantity from the last entry), manual product creation with named units, built-in water product with quick-add. Entries compute nutrients from current product data (default in `docs/PROJECT_PLAN.md`, section 11).
- [x] 5. Targets and summary: daily targets with optional min and max per nutrient, and a daily summary endpoint (consumed vs target) computed in SQL.
- [x] 6. Frontend dashboard: today's progress bars, calories-by-macro donut (Recharts), entry list with edit and delete, water quick-add. Mobile-first, works on desktop.
- [x] 7. Frontend add-item screen: typed barcode with checksum validation, photo upload (opens the camera on phones), result banners, manual product form for `NOT_FOUND`.
- [x] 8. Deployment on the Pi: production Compose stack (backend, Postgres, nginx serving the React build), memory limits, `deploy/postgres.conf`, `docs/deployment.md`, README Pi quick start. Build arm64 images on the desktop.
- [x] 9. Frontend targets screen: set the daily min and max per nutrient (`GET /api/targets/daily`, `PUT /api/targets/daily/{nutrient}`), opened from the dashboard.
  - An empty field means no bound. Clearing both removes the target.
  - Units are shown per nutrient (kcal, g, ml for water). The backend's validation message is shown when a value is refused.
  - Back on the dashboard, the progress bars use the new targets. No backend change expected.
- [ ] 10. Day history: the dashboard can show earlier days, not only today.
  - Previous and next day buttons and a date picker. No days after today. Days are counted in the configured timezone, like the backend.
  - The shown day's progress bars, calories-by-macro donut and entry list (with edit and delete) come from `GET /api/summary/daily?date=` and `GET /api/entries?date=`.
  - The day is kept in the URL hash, so the browser's back button and a reload keep it. Returning to the app goes back to today only when today was shown.
  - Water quick-add and the add-item screen keep logging to now. On a past day, the quick-add buttons are hidden and a "Today" button returns to today. No backend change expected.
- [ ] 11. Product editing: change a product's values after it was scanned or created.
  - Backend: `PUT /api/products/{id}` updates name, brand, nutrients per 100 g or ml, serving size and named units (add, rename, change amount, remove). The base unit (g or ml) cannot change. A unit used by entries cannot be removed (409). The built-in water product cannot be edited (409). Validation like `POST /api/products`.
  - Every edit sets the product's user-edited flag, so provider lookups never overwrite it (CLAUDE.md rule).
  - Backend: `GET /api/products?query=&page=` lists products (name, brand, barcode, source, user-edited flag), newest first, searchable by name, brand or barcode, paged (at most 50 per page).
  - Frontend: a products page, opened from the dashboard, with the search and list. Each product opens the edit form. The same form is also reached from an entry's product and from a scan result. It says that past entries change too, because entries are computed from the product's current data (`docs/PROJECT_PLAN.md`, section 11).
  - Tests for both endpoints (including the 409 cases, the user-edited flag and paging) and for the page and form. `docs/api.md` and `docs/development.md` updated.
- [ ] 12. Add products without a barcode (fruit, vegetables, home-made food) and find products by name. Needs the products page and search of item 11.
  - A "New product" button on the products page and on the add-item screen opens the manual product form on its own, not only after a scan answered `NOT_FOUND`. The barcode is an optional field there, checked like a typed barcode. Saving adds the product to the local database without logging anything, then shows it in the products page (or, from the add-item screen, offers to log it now). `POST /api/products` already accepts a missing barcode.
  - On the add-item screen, a name field suggests local products as you type: case-insensitive search on name and brand (`GET /api/products?query=`), from 2 characters, about 300 ms after the last keystroke, at most 10 suggestions showing name, brand and kcal per 100 g or ml. Only the latest answer is shown. Keyboard and touch both work.
  - Picking a suggestion opens the same log form as a found scan (default portion, quantity, unit).
  - When nothing fits, "Create a product" opens the manual product form without a barcode, with the typed name filled in (`POST /api/products` already accepts a missing barcode).
  - The typed-barcode and photo paths stay as they are. Suggestions come from the local database only: Open Food Facts is not searched as you type (its search API allows only about 10 requests a minute).
  - Tests for the "New product" form (with and without a barcode, invalid barcode, saving without logging) and for suggestions (wait before searching, no match, latest answer wins, picking, creating without a barcode). `docs/development.md` updated.

## Backlog (not picked up automatically)

Release 2:
- [ ] Weekday and date overrides for daily targets, weekly and monthly targets with overrides.
- [ ] Insights dashboard for a time window: presets (7, 30, 90 days, this month) and a custom date range, at most 366 days.
  - A chart per nutrient with one value per day and the daily target as a reference line, plus a calories-by-macro chart per day.
  - Per nutrient: daily average, minimum and maximum, and adherence (days in range, below min, above max).
  - Products consumed in the window: number of entries, total amount and share of calories, sortable. Days with no entries are shown as gaps, not zeros.
  - Pi constraints: the backend computes per-day and per-product totals in SQL in one request (no list of all entries sent to the browser), using the existing `consumed_at` index. Charts are drawn in the browser.
- [ ] Phone live-camera scanning in the browser (needs HTTPS on the home network).
- [ ] Meal labels in the UI, day-start setting.

Release 3:
- [ ] Weight and height, weight chart with calories overlay.
- [ ] CSV export, backup and restore UI.
- [ ] Additional product providers, pending-lookup queue.
- [ ] Search Open Food Facts by name on request (a button, not as you type, because of its rate limit), saving the chosen product locally. Optional starter set of common fruits and vegetables with nutrients per 100 g.

Later, physical scanning:
- [ ] Hardware service on the Pi, USB barcode reader first (`source=USB`).
- [ ] Optional: RGB LED and buzzer feedback, HW-201 sensor, Pi camera.
