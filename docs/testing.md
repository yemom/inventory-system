# Automated Testing

## Backend tests

Backend integration tests require a disposable PostgreSQL database. The test
profile requires `TEST_DATABASE_URL`, `TEST_DATABASE_USERNAME`, and
`TEST_DATABASE_PASSWORD` and uses Hibernate `create-drop`; never point these
variables at development, staging, or production data. GitHub Actions provides
an ephemeral PostgreSQL 16 service for each job.

From the repository root, you can run the full backend test suite against an
isolated, automatically cleaned-up PostgreSQL 16 container via:

```powershell
.\scripts\test-backend.ps1
```

Or from `backend/`, run the normal Maven wrapper commands with the three
test-only variables set in the shell. The suite includes a Flyway migration check
that creates and drops temporary databases, so the test database user must have
permission to create databases.

## Google Chrome end-to-end tests

Install frontend dependencies and Playwright's Google Chrome channel once:

```powershell
cd frontend
npm ci
npx playwright install chrome
cd ..
```

Run the complete local Chrome workflow from the repository root:

```powershell
.\scripts\test-e2e.ps1
```

The script creates a uniquely named disposable PostgreSQL 16 container, binds
it to a random loopback port, starts the Spring test profile and Next.js dev
server through Playwright, and removes only that test container and its volume
when the run ends. The Playwright config rejects non-loopback database or
frontend URLs. Test credentials are restricted to the seeded test profile.

Inside `frontend/`, the available commands are `npm run test:e2e`,
`npm run test:e2e:chrome`, `npm run test:e2e:headed`, `npm run test:e2e:ui`,
`npm run test:e2e:debug`, and `npm run test:e2e:report`. Failure screenshots,
videos, traces, and the HTML report are written to `frontend/test-results/` and
`frontend/playwright-report/`.

Run the frontend type-check, lint, Jest suite, and production build from
`frontend/` with `npm run type-check`, `npm run lint`,
`npm test -- --runInBand`, and `npm run build`.
