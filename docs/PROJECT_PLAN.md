# BeepBite: project plan

A home-network web app that tracks daily protein, fat, carbohydrates, salt, calories and water. A Raspberry Pi with a camera scans product barcodes, looks products up (local database first, then public APIs), and logs what you eat. LEDs and a buzzer confirm each scan.

## 1. Decisions made

| Area | Decision |
|---|---|
| Hardware | Raspberry Pi 3B+ (1 GB RAM), Camera Module Rev 1.3 (OV5647, fixed focus), HW-201 IR obstacle sensor, one common-cathode RGB LED module, buzzer (probably passive), 64 GB SD card |
| Backend | Java 21 + Spring Boot |
| Database | PostgreSQL |
| Frontend | React + TypeScript (Vite), Recharts, responsive for phone and desktop |
| Hardware service | Separate small Python service on the Pi (picamera2, barcode decoding, gpiozero) that calls the backend REST API |
| Deployment | Docker Compose on the Pi (backend, Postgres, nginx serving the React build). The Python scanner runs natively under systemd |
| Development | Everything is built on the desktop first. The scanner has a "fake hardware" mode so the whole system runs without a Pi |
| Access | Home network only, no login. Never port-forward it |
| Code | GitHub, modular, documented so others can replicate it |

## 2. Scope decisions

**Scanning**
- The HW-201 sensor triggers the camera. After a successful scan, the next scan starts only when the object has left the sensor.
- Lookup order: local database, then the provider chain. Anything fetched from an API is saved locally. Products you edit are never overwritten by API data.
- Providers sit behind a `ProductProvider` interface and an ordered list in config. Each provider has its own circuit breaker (Resilience4j). Timeouts, 5xx and 429 count as failures. "Not found" is not a failure and moves on to the next provider.
- First provider: Open Food Facts. Set a descriptive `User-Agent` for it. Other providers (for example USDA FoodData Central) can be added later by writing one class and one config line.
- Barcodes that no provider knows are cached as misses for a while. A manual entry clears the miss immediately.
- If every provider fails with errors, the scanner signals an error and saves nothing (release 1). A "pending lookup" queue is planned for a later release.
- Barcodes can also come from an uploaded photo, and later from the phone's camera in the browser.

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
    S[Scanner service - Python]
    HW[Sensor, camera, LEDs, buzzer]
    API[Spring Boot backend]
    DB[(PostgreSQL)]
    NG[nginx + React build]
    S --- HW
    S -->|POST /api/scans| API
    API --> DB
    NG --> API
  end
  API -->|circuit breaker chain| OFF[Open Food Facts]
  API -.->|future| OTHER[Other providers]
  B[Phone or desktop browser] --> NG
```

Scan flow:
1. Sensor reads LOW (object present): yellow LED blinks, camera captures frames for up to 5 seconds.
2. Barcode decoded: `POST /api/scans` with the barcode and time.
3. Backend: local database, then providers, then save the product and the log entry.
4. Backend answers `KNOWN`, `NEW`, `NOT_FOUND` or `ERROR`. The scanner plays the matching LED and buzzer pattern.
5. The scanner waits until the sensor releases before the next scan.

## 4. Hardware

### Bill of materials
- Raspberry Pi 3B+ with a 5 V / 2.5 A power supply
- SanDisk Extreme 64 GB A2 microSD card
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
It has +/- marks, but static on a 1.5 V battery suggests a passive buzzer. The scanner drives it with a PWM tone, which works for passive buzzers and is acceptable for active ones.

### Camera focus
The Rev 1.3 lens is fixed focus, set for distance. Barcodes at 10 to 15 cm will be soft until the lens is turned to focus close. Mount the camera so products are held at a fixed distance, with good light. If decoding stays unreliable, the fallback is an autofocus camera module.

### LED and buzzer feedback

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

### Release 0: hardware spike (about one weekend)
- Install Raspberry Pi OS Lite 64-bit on the SD card, enable SSH.
- Test each part alone with tiny scripts: LEDs, buzzer (active or passive), sensor, camera.
- Capture and decode 10 real products you own, including Brazilian ones if relevant. Adjust the lens focus.
- Exit criterion: at least 8 of 10 products decode within 3 seconds with the fixed mount. Otherwise decide on a better camera before building more.

Status (4 December 2026): RGB LED and IR sensor tests passed. The camera is detected but fails with timeouts while the Pi reports under-voltage from a weak phone-charger supply, so it needs a retest with a proper 5 V / 2.5 A supply. The buzzer test is waiting for an NPN transistor, a 1 kilohm resistor and a 1N4148 diode. Scripts and detailed results are in `docs/hardware-tests.md`; Pi setup is in `docs/pi-setup.md`.

### Release 1: MVP
- Backend skeleton, Flyway, product and unit model, Open Food Facts provider with circuit breaker, negative cache.
- `POST /api/scans`, consumption CRUD, default daily targets (min/max), manual product creation.
- React dashboard: today's progress bars, calories-by-macro donut, entry list with edit and delete, manual product form, water quick-add.
- Scanner service with sensor trigger, feedback patterns, fake-hardware mode.
- Docker Compose, deployment on the Pi, memory tuning, docs version 1.

### Release 2
- Weekday and date overrides, weekly and monthly targets with overrides.
- Trends over 7, 30 and 90 days, adherence percentages, top foods, time-of-day or meal averages.
- Photo upload scanning, phone-camera scanning in the browser, meal labels, day-start setting.

### Release 3
- Weight and height, weight chart with calories overlay.
- CSV export, backup and restore UI.
- Additional providers, pending-lookup queue.

## 7. Repository layout

```
beepbite/
  backend/      Spring Boot (Maven, Java 21)
  frontend/     React + TypeScript (Vite)
  scanner/      Python hardware service
  deploy/       docker-compose.yml, nginx.conf, systemd unit, .env.example
  docs/         hardware, setup, development, deployment, API, ADRs
  CLAUDE.md
  README.md
  LICENSE
```

## 8. Steps to start in Claude Code

1. Create an empty GitHub repository named `beepbite` and clone it on your desktop.
2. Copy `CLAUDE.md` into the repo root and this file into `docs/PROJECT_PLAN.md`. Commit.
3. Start Claude Code in the repo folder. Run the first prompt in plan mode so you can review the plan before it writes code.
4. Work release by release, one vertical slice at a time, committing after each slice. Suggested prompts:
   - Skeleton: "Read CLAUDE.md and docs/PROJECT_PLAN.md. Create the repository skeleton for release 1: backend (Spring Boot, Maven, Java 21, Flyway, Postgres via Docker Compose for local development), frontend (Vite React TypeScript), scanner (Python package with fake-hardware mode), docs, and a GitHub Actions workflow that builds and tests all three."
   - Backend slice: "Implement the product model, units and the Open Food Facts provider behind a ProductProvider interface with a Resilience4j circuit breaker per provider, plus POST /api/scans. Write tests, including circuit-breaker behavior with a stubbed provider."
   - Frontend slice: "Build the dashboard from the plan with Recharts, mobile-first."
   - Scanner slice: "Implement the scanner state machine and the LED and buzzer patterns from section 4, with a fake GPIO and fake camera for tests."
   - Docs: "Write docs/hardware.md with the BOM, wiring table and the Mermaid wiring diagram, and update the README quick start."
5. Run Claude Code on the desktop, not on the Pi (only 1 GB of RAM). Sync with Git: `git pull` on the Pi, or copy the built artifacts with `scp`. Use SSH for hardware tests.
6. Release 0 is done directly on the Pi with small scripts, before step 4 starts the scanner slice.

## 9. Deployment on the Pi and memory budget

A 1 GB Pi running the OS, Docker, the JVM, Postgres, nginx and a Python scanner is tight. Rough budget: OS 150 MB, Docker daemon 60 MB, JVM about 350 MB total with a 256 MB heap, Postgres about 100 MB with a small `shared_buffers`, nginx 10 MB, scanner 100 to 150 MB.

Measures:
- 64-bit Pi OS Lite, no desktop environment.
- Build the backend jar and the React app on the desktop (multi-arch or arm64 images), never on the Pi.
- JVM flags: `-Xmx256m -XX:+UseSerialGC`, Spring lazy initialization, no unneeded Actuator endpoints.
- Small Postgres settings in `deploy/postgres.conf`.
- zram swap enabled.
- Measure memory at the end of release 1. Fallback options if it does not fit: a lighter scanner decode library, or moving to a Pi with more RAM.

Postgres writes wear SD cards. Keep `fsync` on, keep the backups in section 2, and consider a USB SSD if you want longevity.

## 10. Documentation plan

- `README.md`: what it is, a screenshot, quick start for desktop (fake hardware) and for the Pi.
- `docs/hardware.md`: BOM, wiring table and diagram, assembly photos, camera focus guide.
- `docs/pi-setup.md`: OS image, SSH, Docker install, camera enablement, systemd service.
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
- Uploaded photos are decoded in the backend with ZXing, so the backend works without the Pi. The Pi scanner decodes with its own Python library.
- Backup restore replaces the whole database and asks for confirmation.
