# BeepBite

BeepBite is a home-network app for tracking daily nutrition and water. Release 1 is under development; see [the project plan](docs/PROJECT_PLAN.md) for scope.

## Quick start

Prerequisites: Java 21, Node.js 20+, npm, and Docker Compose.

Start the local PostgreSQL database:

```powershell
docker compose -f deploy/docker-compose.dev.yml up -d
```

In separate terminals, start the backend and frontend:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

```powershell
cd frontend
npm ci
npm run dev
```

The frontend is available at http://localhost:5173. Run backend checks with `.\mvnw.cmd test` from `backend/`, and frontend checks with `npm test` and `npm run build` from `frontend/`.

## Quick start on the Raspberry Pi

The Pi (3B+ or newer, 64-bit Raspberry Pi OS Lite) runs Postgres, the backend and nginx with Docker Compose. It never builds anything: you build the images on your desktop. Prepare the Pi with [docs/pi-setup.md](docs/pi-setup.md), then:

1. On the Pi: `git clone` this repository to `~/BeepBite`, copy `deploy/.env.example` to `deploy/.env` and set `POSTGRES_PASSWORD`.
2. On the desktop, from the repository root:
   ```bash
   docker buildx build --platform linux/arm64 -t beepbite-backend:latest --load backend
   docker buildx build --platform linux/arm64 -t beepbite-web:latest --load frontend
   docker save --platform linux/arm64 -o beepbite-images.tar beepbite-backend:latest beepbite-web:latest
   scp beepbite-images.tar beepbite:~/
   ```
3. On the Pi:
   ```bash
   docker load -i ~/beepbite-images.tar
   cd ~/BeepBite && docker compose -f deploy/docker-compose.yml up -d
   sh deploy/smoke-test.sh
   ```
4. Open `http://beepbite.local` on your home network.

Updates, backups, memory settings and troubleshooting are in [docs/deployment.md](docs/deployment.md).

## License

MIT. See [LICENSE](LICENSE).