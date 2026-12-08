# BeepBite: project plan

A home-network web app that tracks daily protein, fat, carbohydrates, salt, calories and water. You add what you eat by typing a product barcode or uploading a photo of it. The app looks the product up (local database first, then public APIs) and logs it. A Raspberry Pi 3B+ hosts everything. Physical scanning (a USB barcode reader, and the Pi camera, sensor, RGB LED and buzzer) comes after the MVP and is designed to plug into the same API.

## 1. Decisions made

| Area | Decision |
|---|---|
| Server | Raspberry Pi 3B+ (1 GB RAM), 64 GB SD card, proper 5 V / 2.5 A power supply |
| Input in the MVP | Typed barcode and photo upload (decoded with ZXing in the backend). No scanner hardware is needed |
| Hardware for later | USB barcode reader first (HID keyboard mode). Already tested and kept for later: Camera Module Rev 1.3 (OV5647, fixed focus), HW-201 IR obstacle sensor, common-cathode RGB LED module, buzzer (probably passive) |
| Backend | Java 21 + Spring Boot |
| Database | PostgreSQL |
| Frontend | React + TypeScript (Vite), Recharts, responsive for phone and desktop |
| Hardware service (post-MVP) | Separate small Python service on the Pi (evdev for the USB reader, or picamera2, plus gpiozero for sensor, LED and buzzer) that calls the same backend REST API as the web app |
| Deployment | Docker Compose on the Pi (backend, Postgres, nginx serving the React build). The Python hardware service, when added, runs natively under systemd |
| Development | Everything is built on the desktop first. The hardware service, when added, gets a "fake hardware" mode so the whole system runs without a Pi |
| Access | Home network only, no login. Never port-forward it |
| Code | GitHub, modular, documented so others can replicate it |

## 2. Scope decisions

**Adding items (barcode input)**
- MVP: type the barcode, or upload a photo of it. On a phone the upload button opens the camera (`capture` attribute), on desktop it opens a file picker. The frontend validates length and checksum for EAN-13, EAN-8 and UPC-A, and the backend validates again. UPC-A codes are stored as EAN-13 with a leading 0, so the same product always matches.
- A photo is decoded in the backend with ZXing. If no barcode is found, the UI says so and offers the typing field. Tips shown next to the button: fill the frame with the barcode, keep it flat, use good light.
- Every input path ends in the same scan logic and the same `POST /api/scans` contract, with a `source` field (`MANUAL`, `PHOTO`, later `USB` and `CAMERA`). Adding a physical scanner later therefore needs no backend change.
- Lookup order: local database, then the provider chain. Anything fetched from an API is saved locally. Products you edit are never overwritten by API data.
- Providers sit behind a `ProductProvider` interface and an ordered list in config. Each provider has its own circuit breaker (Resilience4j). Timeouts, 5xx and 429 count as failures. "Not found" is not a failure and moves on to the next provider.
- First provider: Open Food Facts. Set a descriptive `User-Agent` for it. Other providers (for example USDA FoodData Central) can be added later by writing one class and one config line.
- Barcodes that no provider knows are cached as misses for a while. A manual entry clears the miss immediately.
- If every provider fails with errors, the API answers `ERROR`, the UI shows it, and nothing is saved (release 1). A "pending lookup" queue is planned for a later release.
- Later input sources: a USB barcode reader, the phone's live camera in the browser (needs HTTPS, because browsers only allow camera streams on secure pages), and the Pi camera with its sensor.

**Logging**
- Default quantity: the last quantity and unit you used for that product, then one serving, then 100 g.
- Products can have several named units with a weight (for example cheese: 100 g, slice = 20 g). Water is a built-in product (glass, bottle) with quick-add buttons.
- Each entry has a consumed time (default: now, editable) and an optional meal label. A "day starts at" setting is available and off by default.
- All entries can be edited and deleted afterwards. Scanning the same product twice creates two entries.

**Nutrients stored per product (per 100 g or 100 ml):** calories, protein, fat, carbohydrates, salt (g), water, plus sugars, saturated fat and fiber. If an API only gives sodium, salt is computed as sodium x 2.5.

**Targets**
- Every target has an optional minimum and an optional maximum (protein: min only, salt: max only, calories: both).
- Daily targets, with optional per-weekday and per-date overrides.
- Weekly and monthly targets default to the sum of the daily targets, with an optional manual override per period.

**Body data:** weight (dated measurements, kg) and height (profile field, cm). A generic measurement table allows more types later.

**Reports:** dashboard first, then trends, adherence, top foods and weight charts, then CSV export. Details are in the releases below.

**Backups:** manual, triggered from the web app (download a `pg_dump`, restore from a file). The Pi also keeps the last few dumps locally.

## 3. Architecture

```mermaid
flowchart LR
  subgraph Pi[Raspberry Pi 3B+]
    NG[nginx + React build]
    API[Spring Boot backend]
    DB[(PostgreSQL)]
    S[Hardware service, post-MVP]
    HW[USB reader, or camera, sensor, LED, buzzer]
    NG --> API
    API --> DB
    S -.->|POST /api/scans| API
    HW -.- S
  end
  B[Phone or desktop browser] -->|type code or upload photo| NG
  API -->|circuit breaker chain| OFF[Open Food Facts]
  API -.->|future| OTHER[Other providers]
```

Scan flow in the MVP:
1. You type a barcode, or upload a photo (`POST /api/scans/photo`, multipart). For a photo, the backend decodes it with ZXing and answers `NO_BARCODE` if nothing is found.
2. The code is validated and normalized (UPC-A to EAN-13). Then `POST /api/scans` runs with the barcode, the source and the time.
3. Backend: local database, then providers, then it saves a fetched product. The scan does not log anything.
4. The backend answers `KNOWN`, `NEW`, `NOT_FOUND`, `NO_BARCODE` or `ERROR`. The UI shows a result banner (green, green with "new product saved", amber for `NOT_FOUND`, or red) and vibrates on phones that support it. `NOT_FOUND` opens the manual product form with the barcode filled in.
5. For a found or newly created product, the UI offers its default portion, and logs it with `POST /api/entries`.

Later, with a physical scanner: the hardware service reads the code (USB reader, or sensor trigger plus camera decoding), calls the same `POST /api/scans`, and plays the LED and buzzer pattern from section 4 for the answer. With the sensor and camera, the next scan starts only after the sensor sees the object leave.

## 4. Hardware (after the MVP)

The MVP needs none of this. The Pi only needs its power supply, SD card and network. This section records the hardware that is already tested and what is planned. The first planned step is a wired USB barcode reader (see "USB barcode reader" below). The camera, sensor, RGB LED and buzzer stay optional extras.

### Bill of materials
Required for the MVP:
- Raspberry Pi 3B+ with a 5 V / 2.5 A power supply (a phone charger caused under-voltage and camera failures)
- SanDisk Extreme 64 GB A2 microSD card

Planned next:
- Wired USB barcode reader in HID keyboard mode (1D is enough for food packaging)

Optional extras (tested or ready to test):
- Raspberry Pi Camera Module Rev 1.3 with its ribbon cable
- HW-201 IR obstacle sensor
- Buzzer (test whether it is active or passive, see below)
- RGB LED module, common cathode, pins labeled B, R, G and `-` (it has onboard resistors, so no external LED resistors are needed)
- 1 resistor of 1 kilohm (transistor base)
- 1 small NPN transistor for the buzzer (2N2222/PN2222A, BC547, 2N3904 or BC337; they all work, and their pin orders differ, so check the datasheet)
- 1 diode 1N4148 (across the buzzer, stripe toward the + side)
- Breadboard and jumper wires

### Wiring (BCM numbers, physical pin in brackets)

| From | To |
|---|---|
| HW-201 VCC | 3.3V (pin 1). Do not use 5 V: the OUT pin would send 5 V into a 3.3 V GPIO |
| HW-201 GND | GND (pin 6) |
| HW-201 OUT | GPIO17 (pin 11). OUT is LOW when an object is detected |
| RGB LED, R pin | GPIO23 (pin 16) |
| RGB LED, G pin | GPIO27 (pin 13) |
| RGB LED, B pin | GPIO22 (pin 15) |
| RGB LED, `-` pin | GND (pin 14) |
| Buzzer | GPIO18 (pin 12), through 1 kilohm, to the transistor base. Emitter to GND. Collector to the buzzer minus. Buzzer plus to 3.3V |
| Camera | Ribbon into the CSI port between HDMI and the audio jack, contacts facing the HDMI port |

Use any GND pin (6, 9, 14) for the shared ground rail on the breadboard. Power the Pi off before wiring.

### RGB LED
One module replaces three separate LEDs. Yellow is red plus green together, so the feedback table below needs only the R and G pins, and blue is free for future use (for example cyan for "new product saved"). Check the silkscreen on your module, because the pin order differs between modules.

Brightness at 3.3 V: these modules are made for 5 V boards. Red is normally fine, but green and blue LEDs need about 3 V themselves, so with the onboard resistors they can be dim from a 3.3 V GPIO. Test it in release 0 with:

```python
from gpiozero import RGBLED
from time import sleep
led = RGBLED(red=23, green=27, blue=22)
for color in [(1, 0, 0), (0, 1, 0), (0, 0, 1), (1, 1, 0), (0, 1, 1)]:
    led.color = color
    sleep(1)
led.off()
```

If green or blue is too dim to see in daylight, either accept it for those colors, or replace the module with three ordinary LEDs, each with its own resistor (green and blue LEDs run better at about 100 ohm from 3.3 V than from the module's resistors). A single NPN per channel does not fix this on a common-cathode module, because raising the voltage on the color pins needs high-side switching, which takes a more complex two-transistor driver.

### Buzzer
It has +/- marks, but static on a 1.5 V battery suggests a passive buzzer. The hardware service drives it with a PWM tone, which works for passive buzzers and is acceptable for active ones.

### USB barcode reader (planned first hardware step)
A wired reader that works as a USB keyboard (HID mode) is far more reliable than the Pi camera: no focus, lighting or decoding work, a few milliseconds per scan, and almost no CPU use on the Pi. Check the product listing for "keyboard emulation", "HID" or "no driver". Avoid Bluetooth and 2.4 GHz models. A laser model reads 1D codes only (fine for food packaging) and often fails on barcodes shown on a screen. Test it first on a desktop in a text editor: it should type the digits and press Enter.

On the Pi, the hardware service finds the reader in `/dev/input/by-id/`, reads key events with the Python `evdev` library, grabs the device exclusively so the digits do not reach the console, collects characters until Enter, and posts them to `/api/scans` with `source=USB`. A handheld reader is triggered by its own button, so the HW-201 sensor is not needed with it. Most readers beep on their own, which can be disabled with a setup barcode from the manual.

### Camera focus
The Rev 1.3 lens is fixed focus. Test photos (4 and 5 December 2026) were blurry from 8 to 20 cm. They were sharp at 30 cm (best, digits readable) and at 40 cm (sharp, but the code is small in the frame), and softer again at 25 cm. So the working distance is about 30 cm, which is awkward for holding products. Decoder results on these photos (zbar and zxing-cpp) are still to be recorded in `docs/hardware-tests.md`. Because of this and the power problems, the camera is not part of the MVP. If it is revisited, the options are turning the lens to focus closer, or an autofocus module (Camera Module 3).

### LED and buzzer feedback

In the MVP, the web UI shows the same states as a colored banner. The table applies once a physical scanner is added.

| Situation | LEDs | Buzzer |
|---|---|---|
| Object detected, scanning | Yellow (red + green) blinking | silent |
| Known product logged | Green 1 s | 1 short high beep |
| New product fetched and saved | Green 1.5 s | 2 rising beeps |
| Barcode read, no provider has it | Red blinks 3 times | 2 low beeps |
| No barcode read within 5 s | Red 1 s | 1 low beep |
| System error | Red solid 3 s | 1 long low beep |

## 5. Data model (first version)

- `product`: id, barcode (unique, nullable), name, brand, source (`MANUAL`, `OPENFOODFACTS`, ...), calories, protein, fat, carbs, salt, water, sugars, saturated_fat, fiber (all per 100 g or ml), base_unit (`g` or `ml`), serving size, `incomplete` flag, `user_edited` flag, timestamps.
- `product_unit`: id, product_id, name, grams (or ml).
- `barcode_miss`: barcode, checked_at.
- `consumption_entry`: id, product_id, consumed_at (UTC), quantity, unit_id, amount in g or ml, meal label (nullable).
- `target`: nutrient, period (`DAILY`, `WEEKLY`, `MONTHLY`), scope (default, weekday, date, or period start), min_value (nullable), max_value (nullable).
- `measurement`: type (`WEIGHT`), value, unit, measured_at.
- `profile`: height_cm, timezone (default Europe/Warsaw), day_start_time.

Use Flyway for migrations. Aggregations (daily, weekly, monthly, adherence) are computed in SQL on the backend.

## 6. Releases

### Release 0: Pi setup spike (about one weekend)
- Install Raspberry Pi OS Lite 64-bit on the SD card, enable SSH with a key (`docs/pi-setup.md`).
- Install Docker and check memory with `free -h` and `swapon --show`.
- Run a hello-world Compose stack (any small web container) and open it from the phone.
- Exit criterion: the Pi is reachable by SSH, the page opens from the phone, and `vcgencmd get_throttled` shows no under-voltage once the new power supply is in use.

Status (6 December 2026): SSH, Docker and hello-world are done. Hardware tests are parked until after the MVP. The RGB LED and IR sensor passed, the camera captures but is only sharp at about 30 cm, and the buzzer is untested. Results are in `docs/hardware-tests.md`, and Pi setup is in `docs/pi-setup.md`.

### Release 1: MVP
- Backend skeleton, Flyway, product and unit model, Open Food Facts provider with circuit breaker, negative cache.
- `POST /api/scans`, consumption CRUD, default daily targets (min/max), manual product creation.
- React dashboard: today's progress bars, calories-by-macro donut, entry list with edit and delete, manual product form, water quick-add.
- Add-item screen: typed barcode with checksum validation, photo upload (`POST /api/scans/photo`, ZXing decoding in the backend), result banners, and the manual product form for `NOT_FOUND`.
- Docker Compose, deployment on the Pi, memory tuning, docs version 1.

### Release 2
- Weekday and date overrides, weekly and monthly targets with overrides.
- Trends over 7, 30 and 90 days, adherence percentages, top foods, time-of-day or meal averages.
- Phone live-camera scanning in the browser (needs HTTPS on the home network), meal labels, day-start setting.

### Release 3
- Weight and height, weight chart with calories overlay.
- CSV export, backup and restore UI.
- Additional providers, pending-lookup queue.

### Later: physical scanning
- Hardware service on the Pi: USB barcode reader first, posting to `/api/scans` with `source=USB`.
- Optional extras: RGB LED and buzzer feedback, HW-201 sensor, Pi camera or an autofocus Camera Module 3. Fake-hardware mode and tests come with the service.
- Check memory again with the service running.

## 7. Repository layout

```
beepbite/
  backend/      Spring Boot (Maven, Java 21)
  frontend/     React + TypeScript (Vite)
  scanner/      Python hardware service (created when hardware scanning starts)
  deploy/       docker-compose.yml, nginx.conf, systemd unit, .env.example
  docs/         ROADMAP, WORKFLOW, hardware, setup, development, deployment, API, ADRs
  scripts/      autopilot.sh, autopilot.ps1
  .claude/      settings.json, skills/ship-next
  CLAUDE.md
  README.md
  LICENSE
```

## 8. Steps to start in Claude Code

1. Create an empty GitHub repository named `beepbite` and clone it on your desktop.
2. Copy `CLAUDE.md` into the repo root and this file into `docs/PROJECT_PLAN.md`. Commit.
3. Start Claude Code in the repo folder. Run the first prompt in plan mode so you can review the plan before it writes code.
4. Work release by release, one vertical slice at a time, committing after each slice. The slices are listed in `docs/ROADMAP.md`. You can run them by hand with the prompts below, or let Claude Code ship them one by one with `/ship-next` and `scripts/autopilot.sh` (setup, guardrails and stop conditions are in `docs/WORKFLOW.md`). Start with one item at a time either way. Suggested prompts:
   - Skeleton: "Read CLAUDE.md and docs/PROJECT_PLAN.md. Create the repository skeleton for release 1: backend (Spring Boot, Maven, Java 21, Flyway, Postgres via Docker Compose for local development), frontend (Vite React TypeScript), docs, and a GitHub Actions workflow that builds and tests both."
   - Backend slice: "Implement the product model, units and the Open Food Facts provider behind a ProductProvider interface with a Resilience4j circuit breaker per provider, plus POST /api/scans and POST /api/scans/photo (ZXing decoding, EAN-13, EAN-8 and UPC-A validation). Write tests, including circuit-breaker behavior with a stubbed provider."
   - Frontend slice: "Build the dashboard from the plan with Recharts, mobile-first, and the add-item screen (typed barcode, photo upload, result banners)."
   - Later, scanner slice: "Create the scanner/ hardware service. Start with a USB reader source using evdev, then add the LED and buzzer patterns from section 4, with fake input and a fake GPIO for tests."
   - Docs: "Write docs/hardware.md (marked as post-MVP) with the BOM, wiring table and the Mermaid wiring diagram, and update the README quick start."
5. Run Claude Code on the desktop, not on the Pi (only 1 GB of RAM). Sync with Git: `git pull` on the Pi, or copy the built artifacts with `scp`. Use SSH for hardware tests.
6. Release 0 is done directly on the Pi (`docs/pi-setup.md`). Hardware experiments are parked until after release 1.

## 9. Deployment on the Pi and memory budget

A 1 GB Pi running the OS, Docker, the JVM, Postgres and nginx is workable, and tight once a Python hardware service is added later. Rough budget: OS 150 MB, Docker daemon 60 MB, JVM about 350 MB total with a 256 MB heap, Postgres about 100 MB with a small `shared_buffers`, nginx 10 MB. The Python hardware service (post-MVP) would add 100 to 150 MB, so release 1 has more headroom.

Measures:
- 64-bit Pi OS Lite, no desktop environment.
- Build the backend jar and the React app on the desktop (multi-arch or arm64 images), never on the Pi.
- JVM flags: `-Xmx256m -XX:+UseSerialGC`, Spring lazy initialization, no unneeded Actuator endpoints.
- Limit photo uploads (about 10 MB) and downscale large phone photos before decoding, so ZXing does not exhaust the 256 MB heap.
- Small Postgres settings in `deploy/postgres.conf`.
- zram swap enabled.
- Measure memory at the end of release 1. Fallback options if it does not fit: moving to a Pi with more RAM, and for the later hardware service a lighter decode library.

Postgres writes wear SD cards. Keep `fsync` on, keep the backups in section 2, and consider a USB SSD if you want longevity.

## 10. Documentation plan

- `README.md`: what it is, a screenshot, quick start for desktop (fake hardware) and for the Pi.
- `docs/hardware.md`: BOM, wiring table and diagram, assembly photos, camera focus guide, USB reader notes (all marked post-MVP).
- `docs/pi-setup.md`: OS image, SSH, Docker install, camera enablement, systemd service.
- `docs/WORKFLOW.md`: roadmap-driven development with Claude Code (skill, script, branch protection, stop conditions).
- `docs/development.md`: running locally, tests, fake-hardware mode, adding a provider.
- `docs/deployment.md`: build, push, update and backup/restore procedures.
- `docs/api.md`: generated from the OpenAPI spec of the backend.
- `docs/adr/`: one short decision record per major choice (this plan's section 1 and 2 are the starting point).
- Keep wiring diagrams as Mermaid or SVG text files in the repo.

## 11. Defaults assumed and open items

Assumed unless you say otherwise:
- UI language is English, structured so translations can be added.
- MIT license, public repository.
- Timezone Europe/Warsaw, Maven, Java 21.
- Consumption entries calculate their nutrients from the current product data. If you edit a product, past entries change with it. Alternative: store a nutrient snapshot per entry. Decide before release 1 data starts to matter.
- Uploaded photos are decoded in the backend with ZXing (decided), so the whole MVP works without any scanner hardware. A later hardware service posts finished barcodes, or decodes with its own library.
- Backup restore replaces the whole database and asks for confirmation.
