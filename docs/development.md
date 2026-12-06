# Development

## Requirements

- Java 21
- Node.js 20 or later and npm
- Docker Compose

## Local workflow

Start PostgreSQL with `docker compose -f deploy/docker-compose.dev.yml up -d` from the repository root. Start the API with `.\mvnw.cmd spring-boot:run` from `backend/` and the Vite development server with `npm ci` followed by `npm run dev` from `frontend/`.

The API connects to `jdbc:postgresql://localhost:5433/beepbite` by default. Override the connection with `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`.

Product lookup checks the local database before using providers. The provider order is configured with `beepbite.products.provider-order` in `backend/src/main/resources/application.properties`. Open Food Facts requests use the configurable `beepbite.providers.open-food-facts.user-agent` value; set a descriptive User-Agent when deploying. Requests use 3-second connection and 5-second read timeouts, which count as provider failures.

Run backend tests with `.\mvnw.cmd test` from `backend/`. Run frontend tests and a production build with `npm test` and `npm run build` from `frontend/`.