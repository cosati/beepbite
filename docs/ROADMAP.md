# Roadmap

The autopilot (`scripts/autopilot.sh`, see `docs/WORKFLOW.md`) works through the **Active** section from top to bottom. One item is one pull request. Tick an item (`[x]`) only when its PR is merged.

To enable more work, move items from **Backlog** into **Active**. Add acceptance criteria under an item whenever "done" is not obvious. Nothing in the Backlog is picked up automatically.

## Active (release 1, MVP)

- [ ] 1. Skeleton: backend (Spring Boot, Maven, Java 21, Flyway, Postgres via `deploy/docker-compose.dev.yml`), frontend (Vite, React, TypeScript), README quick start, MIT license, GitHub Actions workflow that builds and tests both. CI is green on an empty app.
- [ ] 2. Products and lookup: product and unit model with Flyway migrations, `ProductProvider` interface, Open Food Facts provider (descriptive `User-Agent`) with a Resilience4j circuit breaker per provider, negative cache for unknown barcodes, `POST /api/scans` returning `KNOWN`, `NEW`, `NOT_FOUND` or `ERROR`. Tests cover circuit-breaker behavior with a stubbed provider, and "not found" not counting as a failure.
- [ ] 3. Barcode input: EAN-13, EAN-8 and UPC-A validation (UPC-A stored as EAN-13 with a leading 0), `POST /api/scans/photo` with ZXing decoding, `NO_BARCODE` answer, upload size limit and downscaling before decoding. Tests use sample barcode images.
- [ ] 4. Consumption and manual products: consumption entry CRUD (consumed time, quantity, unit, optional meal label, default quantity from the last entry), manual product creation with named units, built-in water product with quick-add. Entries compute nutrients from current product data (default in `docs/PROJECT_PLAN.md`, section 11).
- [ ] 5. Targets and summary: daily targets with optional min and max per nutrient, and a daily summary endpoint (consumed vs target) computed in SQL.
- [ ] 6. Frontend dashboard: today's progress bars, calories-by-macro donut (Recharts), entry list with edit and delete, water quick-add. Mobile-first, works on desktop.
- [ ] 7. Frontend add-item screen: typed barcode with checksum validation, photo upload (opens the camera on phones), result banners, manual product form for `NOT_FOUND`.
- [ ] 8. Deployment on the Pi: production Compose stack (backend, Postgres, nginx serving the React build), memory limits, `deploy/postgres.conf`, `docs/deployment.md`, README Pi quick start. Build arm64 images on the desktop.

## Backlog (not picked up automatically)

Release 2:
- [ ] Weekday and date overrides for daily targets, weekly and monthly targets with overrides.
- [ ] Trends over 7, 30 and 90 days, adherence percentages, top foods.
- [ ] Phone live-camera scanning in the browser (needs HTTPS on the home network).
- [ ] Meal labels in the UI, day-start setting.

Release 3:
- [ ] Weight and height, weight chart with calories overlay.
- [ ] CSV export, backup and restore UI.
- [ ] Additional product providers, pending-lookup queue.

Later, physical scanning:
- [ ] Hardware service on the Pi, USB barcode reader first (`source=USB`).
- [ ] Optional: RGB LED and buzzer feedback, HW-201 sensor, Pi camera.
