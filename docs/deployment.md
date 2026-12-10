# Deployment on the Raspberry Pi

BeepBite runs on the Pi as a Docker Compose stack (`deploy/docker-compose.yml`) with three containers:

| Service | Image | Purpose | Memory limit |
|---|---|---|---|
| `postgres` | `postgres:16-alpine` | Database, small settings from `deploy/postgres.conf` | 160 MB |
| `backend` | `beepbite-backend` (built here) | Spring Boot API, 256 MB heap | 480 MB |
| `web` | `beepbite-web` (built here) | nginx serving the React build and forwarding `/api` to the backend, config from `deploy/nginx.conf` | 64 MB |

The Pi has 1 GB of RAM, so it never builds anything. You build the two BeepBite images for `linux/arm64` on your desktop, copy them to the Pi as a file and load them there (there is no image registry, so "push" means `docker save`, `scp` and `docker load`). nginx is included in the `beepbite-web` image. Only the Postgres image is pulled by the Pi itself. Only the `web` container publishes a port (80 by default). Postgres and the backend are reachable only inside the Compose network.

BeepBite has no login and is meant for your home network only. Do not make it reachable from the internet.

## Before the first deployment

On the Pi, follow `docs/pi-setup.md` sections 1 to 7, 10 and 11: 64-bit Raspberry Pi OS Lite, SSH, Docker with the log limits, and zram swap. The camera and hardware libraries (sections 8 and 9) are not needed for the MVP. The commands below assume the SSH shortcut `beepbite` from that guide.

On the desktop you need Docker 28 or newer with `buildx` (Docker Desktop includes it). Older versions do not have `docker save --platform`. Building for `linux/arm64` on an x86 desktop needs no emulation: the jar and the React build are built on the desktop's own platform and only copied into the arm64 runtime images.

## First deployment

1. **On the Pi**, get the deployment files and create the settings file:
   ```bash
   sudo apt install -y git
   git clone <repository URL> ~/BeepBite
   cd ~/BeepBite
   cp deploy/.env.example deploy/.env
   chmod 600 deploy/.env
   nano deploy/.env
   ```
   Set `POSTGRES_PASSWORD` to a long random value (for example the output of `openssl rand -hex 24`). Postgres reads it only when the database volume is first created. The other settings are the timezone in which days are counted (`BEEPBITE_TIMEZONE`, default `Europe/Warsaw`), the web port (`BEEPBITE_HTTP_PORT`, default 80) and the image tag (`BEEPBITE_TAG`, default `latest`).

2. **On the desktop**, from the repository root, build the images and copy them to the Pi (the same commands work in PowerShell and bash):
   ```bash
   docker buildx build --platform linux/arm64 -t beepbite-backend:latest --load backend
   docker buildx build --platform linux/arm64 -t beepbite-web:latest --load frontend
   docker save --platform linux/arm64 -o beepbite-images.tar beepbite-backend:latest beepbite-web:latest
   scp beepbite-images.tar beepbite:~/
   ```
   The archive is about 180 MB. Delete the local copy afterwards if you like.

3. **On the Pi**, load the images and start the stack:
   ```bash
   docker load -i ~/beepbite-images.tar && rm ~/beepbite-images.tar
   cd ~/BeepBite
   docker compose -f deploy/docker-compose.yml up -d
   ```
   The backend creates the tables with Flyway at its first start. Check the stack:
   ```bash
   docker compose -f deploy/docker-compose.yml ps
   sh deploy/smoke-test.sh
   ```
   The smoke test waits up to 3 minutes for the backend to start, only reads (it creates no entries or products) and ends with `all checks passed`. The first API request after a start is slower, because the backend creates most of its parts on first use (lazy initialization) to save memory.

4. Open `http://beepbite.local` on your phone or desktop (add `:<port>` if you changed `BEEPBITE_HTTP_PORT`).

## Updating

1. On the desktop, pull or finish your changes, then repeat step 2 above.
2. On the Pi, take a backup first (see [Backup and restore](#backup-and-restore)), then:
   ```bash
   cd ~/BeepBite
   git pull
   docker tag beepbite-backend:latest beepbite-backend:previous
   docker tag beepbite-web:latest beepbite-web:previous
   docker load -i ~/beepbite-images.tar && rm ~/beepbite-images.tar
   docker compose -f deploy/docker-compose.yml up -d
   sh deploy/smoke-test.sh
   docker image prune -f
   ```
   `git pull` brings changes to `deploy/` (Compose, nginx and Postgres settings). `up -d` recreates only the containers whose image or settings changed. Database migrations run when the new backend starts.

To roll back, stop the backend, point `latest` at the previous images again and, if `git pull` changed files in `deploy/`, check out the previous commit of them too:
```bash
cd ~/BeepBite
docker compose -f deploy/docker-compose.yml stop backend
docker tag beepbite-backend:previous beepbite-backend:latest
docker tag beepbite-web:previous beepbite-web:latest
git checkout HEAD@{1} -- deploy/
```
If the update added a database migration, restore the backup taken before the update now (the `pg_restore` line in [Backup and restore](#backup-and-restore)), because Flyway migrations only go forward. Then start everything with `docker compose -f deploy/docker-compose.yml up -d`. `latest` holds the good images again, so the next update keeps them as `previous`. These steps assume `BEEPBITE_TAG=latest`. Run `git checkout HEAD -- deploy/` before the next `git pull`.

## Backup and restore

Until the backup screen arrives (release 3), back up from the command line. Take a backup before every update.

On the Pi, from `~/BeepBite`:
```bash
mkdir -p ~/backups
docker compose -f deploy/docker-compose.yml exec -T postgres pg_dump -U beepbite -Fc beepbite > ~/backups/beepbite-$(date +%F).dump
```
Copy it off the Pi, because SD cards fail (run this on the desktop):
```bash
scp "beepbite:~/backups/*.dump" .
```

Restoring replaces the whole database with the backup:
```bash
docker compose -f deploy/docker-compose.yml stop backend
docker compose -f deploy/docker-compose.yml exec -T postgres pg_restore -U beepbite -d beepbite --clean --if-exists --no-owner < ~/backups/beepbite-2026-12-10.dump
docker compose -f deploy/docker-compose.yml start backend
```

The data lives in the Docker volume `beepbite_postgres-data`. `docker compose down` keeps it. `docker compose down -v` deletes it.

## Memory

The limits follow the budget in `docs/PROJECT_PLAN.md`, section 9:

- Backend: `JAVA_TOOL_OPTIONS` in `deploy/docker-compose.yml` sets `-Xmx256m -XX:+UseSerialGC`, a 512 KB thread stack and caps on metaspace, code cache and direct memory. Spring lazy initialization is on and the connection pool has 5 connections. Photo uploads are limited to 10 MB (nginx allows 11 MB for the multipart overhead) and downscaled before decoding.
- Postgres: `deploy/postgres.conf` sets `shared_buffers = 32MB`, 20 connections, small work memory, one autovacuum worker and no parallel queries. `fsync` stays on.
- nginx: the stock image settings, with gzip for the app files.

The limits add up to about 700 MB. With the OS (about 150 MB) and the Docker daemon (about 60 MB) that is close to the Pi's RAM, but the containers stay well below their limits in normal use, and zram swap covers short peaks. The limits are there to stop one container from taking the memory of the others.

Measured on a desktop (x86) after startup, a photo scan, a product lookup and a few entries: backend 271 MB, Postgres 66 MB, nginx 12 MB. Measure on the Pi after a day of use and note the result here:
```bash
docker stats --no-stream
free -h
```
If the backend container is killed (`docker compose ps` shows restarts, `docker inspect beepbite-backend-1 --format '{{.State.OOMKilled}}'` says `true`), raise its `mem_limit` before lowering the heap.

## Logs and troubleshooting

```bash
docker compose -f deploy/docker-compose.yml logs -f backend
docker compose -f deploy/docker-compose.yml logs --tail 50 web
```
Container logs are capped by the Docker log settings from `docs/pi-setup.md`.

| Problem | Likely cause and fix |
|---|---|
| `set POSTGRES_PASSWORD in deploy/.env` | `deploy/.env` is missing or has no password. Create it from `deploy/.env.example` |
| `exec format error` | The images were built for the desktop's platform. Build again with `--platform linux/arm64` |
| `pull access denied for beepbite-backend` | The images were not loaded on the Pi. Repeat the `docker load` step |
| Web app loads, API calls fail with 502 | The backend is still starting or has stopped. Check `logs backend` |
| Backend log says `password authentication failed` | The password in `deploy/.env` changed after the database was created. Put the old one back, or change it in Postgres with `ALTER USER beepbite PASSWORD '...'` |
| Photo upload is refused as too large | The backend accepts photos up to 10 MB (nginx answers 413 above 11 MB). Phones usually send smaller files |
| Port 80 is already used | Set another `BEEPBITE_HTTP_PORT` in `deploy/.env` |

## Trying the production stack on the desktop

To check a change to `deploy/` before copying it to the Pi, build the images for the desktop's own platform (leave out `--platform`) and run the stack under another project name and port, with a throwaway password:
```powershell
docker buildx build -t beepbite-backend:test --load backend
docker buildx build -t beepbite-web:test --load frontend
$env:POSTGRES_PASSWORD="local-test"; $env:BEEPBITE_TAG="test"; $env:BEEPBITE_HTTP_PORT="8088"
docker compose -f deploy/docker-compose.yml -p beepbite-test up -d
```
Then run `sh deploy/smoke-test.sh http://localhost:8088` (Git Bash on Windows), and remove everything with `docker compose -f deploy/docker-compose.yml -p beepbite-test down -v`.
