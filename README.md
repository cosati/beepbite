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

## License

MIT. See [LICENSE](LICENSE).