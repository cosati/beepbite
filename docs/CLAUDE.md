# Nutrition Scanner

Home-network web app that tracks daily protein, fat, carbohydrates, salt, calories and water. A Raspberry Pi 3B+ scans barcodes with a camera, looks products up, and logs consumption. Read `docs/PROJECT_PLAN.md` before making design decisions. It records the agreed scope.

## Stack
- `backend/`: Java 21, Spring Boot, Maven, PostgreSQL, Flyway, Resilience4j.
- `frontend/`: React, TypeScript, Vite, Recharts. Mobile-first, works on desktop.
- `scanner/`: Python service for the Pi (picamera2, barcode decoding, gpiozero). Must have a fake-hardware mode so everything runs on a desktop.
- `deploy/`: Docker Compose (backend, Postgres, nginx), systemd unit for the scanner.
- `docs/`: hardware, setup, development, deployment, API, ADRs.

## Key rules
- Product lookup order: local database, then the ordered provider chain. Each provider implements `ProductProvider` and has its own circuit breaker. "Not found" is not a failure. Save every fetched product locally. Never overwrite user-edited products.
- Nutrients are stored per 100 g or 100 ml. Salt is stored in grams (sodium x 2.5 if only sodium is given).
- Targets have optional min and max. Weekly and monthly targets default to the sum of daily ones, with an optional override.
- Timestamps are stored in UTC and shown in the configured timezone.
- The Pi has 1 GB of RAM. Keep memory use low (JVM heap 256 MB, small Postgres config). Never build the frontend or backend on the Pi.
- No login. The app is for the home network only. Never add port forwarding instructions.
- Every release ships with updated docs. A new provider, endpoint or hardware change needs a docs update in the same change.

## Working style
- Work in small vertical slices, with tests, and commit after each slice.
- Prefer simple code. Ask before adding a new dependency.
- Hardware code must be testable without hardware (fake GPIO, fake camera).
- Avoid em dashes in documentation, comments and commit messages. Use commas, periods or parentheses.

## Commands (fill in as they are created)
- Backend tests: `cd backend && ./mvnw test`
- Frontend dev: `cd frontend && npm run dev`
- Scanner (fake hardware): `cd scanner && python -m scanner --fake`
- Local stack: `docker compose -f deploy/docker-compose.dev.yml up`
