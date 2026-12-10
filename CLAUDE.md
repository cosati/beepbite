# BeepBite

Home-network web app that tracks daily protein, fat, carbohydrates, salt, calories and water. You add items by typing a barcode or uploading a photo of it (the MVP), the app looks products up, and logs consumption. A Raspberry Pi 3B+ hosts it. Physical scanning (USB barcode reader first, then Pi camera, sensor, RGB LED and buzzer) comes after the MVP. Read `docs/PROJECT_PLAN.md` before making design decisions. It records the agreed scope.

## Stack
- `backend/`: Java 21, Spring Boot, Maven, PostgreSQL, Flyway, Resilience4j.
- `frontend/`: React, TypeScript, Vite, Recharts. Mobile-first, works on desktop.
- `scanner/`: post-MVP Python hardware service for the Pi (evdev for a USB reader, picamera2, gpiozero). Not part of the MVP, do not create it until asked. When added, it needs a fake-hardware mode and posts to the same `/api/scans` endpoint as the web app.
- `deploy/`: Docker Compose (backend, Postgres, nginx), systemd unit for the scanner.
- `docs/`: hardware, setup, development, deployment, API, ADRs.

## Key rules
- MVP barcode input is a typed code or a photo upload. Photos are decoded in the backend with ZXing (`POST /api/scans/photo`, limit upload size and downscale before decoding). Validate EAN-13, EAN-8 and UPC-A checksums in the frontend and the backend, and store UPC-A as EAN-13 with a leading 0. Every input path uses the same scan logic and `POST /api/scans` with a `source` field.
- Product lookup order: local database, then a short-lived in-memory cache of unknown barcodes, then the ordered provider chain. Each provider implements `ProductProvider` and has its own circuit breaker. "Not found" is not a failure. Save every fetched product locally. Never overwrite user-edited products.
- Nutrients are stored per 100 g or 100 ml. Salt is stored in grams (sodium x 2.5 if only sodium is given).
- Targets have optional min and max. Weekly and monthly targets default to the sum of daily ones, with an optional override.
- Timestamps are stored in UTC and shown in the configured timezone.
- The Pi has 1 GB of RAM. Keep memory use low (JVM heap 256 MB, small Postgres config). Never build the frontend or backend on the Pi.
- No login. The app is for the home network only. Never add port forwarding instructions.
- Every release ships with updated docs. A new provider, endpoint or hardware change needs a docs update in the same change.

## Working style
- Work in small vertical slices, with tests, and commit after each slice.
- Prefer simple code. Ask before adding a new dependency.
- Hardware code (post-MVP) must be testable without hardware (fake GPIO, fake input).
- Avoid em dashes in documentation, comments and commit messages. Use commas, periods or parentheses.

## Autonomous workflow
- Work comes from `docs/ROADMAP.md`. Only items in the Active section are taken automatically, one item per pull request, on a branch named `feat/<short-name>`.
- The skill `/ship-next` (see `docs/WORKFLOW.md`) ships one item: branch, implement with tests and docs, open a PR, run `/code-review`, resolve comments, wait for CI, squash-merge, tick the roadmap item.
- Never merge with failing CI, an open blocker or major finding, or an unresolved ambiguous comment. Stop instead, leave the PR open and write `docs/BLOCKED.md`.
- Do not edit `.github/workflows/` or `deploy/` unless the roadmap item names them.
- Never force-push and never commit directly to main.

## Commands (fill in as they are created)
- Backend tests: `cd backend && ./mvnw test`
- Frontend dev: `cd frontend && npm run dev` (proxies `/api` to the backend on port 8080)
- Frontend tests and build: `cd frontend && npm test && npm run build`
- Scanner (post-MVP, fake hardware): `cd scanner && python -m scanner --fake`
- Local stack: `docker compose -f deploy/docker-compose.dev.yml up`
- Production images and Pi stack: see `docs/deployment.md` (arm64 images built on the desktop, `deploy/docker-compose.yml`, `deploy/smoke-test.sh`)
