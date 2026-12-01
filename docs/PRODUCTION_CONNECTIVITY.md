# StockFlow production connectivity & POS remediation notes

All URLs below are public. No credential appears in this document.

## Production endpoints

| Purpose | Value |
| --- | --- |
| Frontend (Vercel) | `https://yemom-inventory-system.vercel.app/` |
| Backend (Render) | `https://inventory-system-vxcz.onrender.com` |
| API base (frontend build) | `https://inventory-system-vxcz.onrender.com/api/v1` |

`NEXT_PUBLIC_API_BASE_URL` is a **build-time** value. `next build` inlines it into
the browser bundle. After changing it in Vercel you must **redeploy** the
frontend; a cached/stale deployment keeps the old value.

## API client configuration

`frontend/src/lib/api/apiClient.ts` is the single source of truth. All services
import it; there is no second base URL.

- Production (`NODE_ENV=production`): the browser requires
  `NEXT_PUBLIC_API_BASE_URL`. A missing value or a local/private URL throws an
  `ApiConfigurationError` that names the variable and the required redeployment.
- Local development: the API host is derived from the page origin on port 8081
  (`http://localhost:8081/api/v1` when served from localhost), so a LAN browser
  reaches the same backend.
- Server-side Next.js requests use `API_INTERNAL_BASE_URL` when set (Docker
  Compose uses `http://backend:8080/api/v1`); otherwise the public URL.
- The request interceptor attaches `Bearer <localStorage.auth_token>` once, for
  every service. The response interceptor handles 401 consistently (clears the
  stale session and broadcasts `stockflow:session-expired`), retries only safe
  methods on transport failure, and distinguishes timeouts from other network
  errors. Writes are never auto-retried.

## CORS

`SecurityConfig` accepts the exact origin
`https://yemom-inventory-system.vercel.app` from `CORS_ALLOWED_ORIGINS`
(configured in `render.yaml`). No wildcard origin is combined with credentials.
OPTIONS preflight is permitted. Methods: GET/POST/PUT/PATCH/DELETE/OPTIONS.
Headers: Authorization, Content-Type, Accept, Origin, X-Requested-With,
X-Chatbot-Token, X-Branch-Id, X-Tenant-Id, X-Idempotency-Key.
Localhost/LAN patterns are development-only. Authentication is unchanged.

## Supabase / Render database

Root cause of `UnknownHostException: db`: a stale production `DATABASE_URL`
still used the Docker Compose service name `db`, which does not exist on Render.
Root cause of `SocketException: Network unreachable` against
`db.mhmelchlwkvuqkagkvks.supabase.co:5432`: Supabase's **direct** endpoint can
resolve to an IPv6 address Render cannot reach.

Use the **Session Pooler** connection from the Supabase dashboard:

- `DATABASE_URL`: the Session Pooler JDBC URL
  (`jdbc:postgresql://<pooler-host>:<pooler-port>/postgres?sslmode=require`).
  Use the exact port Supabase shows for Session Pooler; do not assume 5432.
- `DATABASE_USERNAME`: the exact pooler username (the `...pooler.supabase.com`
  users are named like `<user>.<project-ref>`).
- `DATABASE_PASSWORD`: the database password, set as a protected Render env var.
- Never commit these values. `render.yaml` must not contain a literal password.
- Local Docker Compose keeps its own PostgreSQL service on the `db` hostname.
  `DataSourceUrlNormalizer` converts URI-form platform connection strings to
  JDBC and lifts embedded credentials into the datasource properties.
- `DataSourceReadinessVerifier` sanitizes credentials out of every log line and
  now labels DNS, IPv4/IPv6, timeout, authentication, availability and TLS
  failures separately. Flyway runs against the same datasource and is not
  disabled.

## Deployment verification checklist

Render:

1. `/actuator/health/readiness` (liveness is `/actuator/health/liveness`) — the
   readiness probe includes the database; no credentials or internal URLs in the
   response. `render.yaml` health check points at readiness.
2. `POST /api/v1/auth/login` with a real user — 200 + JWT.
3. `GET /api/v1/sales/pos-context` with the JWT — 200 with branch/warehouse.
4. `POST /api/v1/sales` — validated by automated tests against a disposable DB;
   no production sale is created during deployment checks.
5. CORS preflight from the Vercel origin — `204/200` with
   `Access-Control-Allow-Origin`.

Vercel:

1. Confirm the environment variable value is the Render API base above.
2. Trigger a fresh build and confirm the deployment is the latest commit.
3. Inspect the built bundle for the API URL; a cached deployment keeps old values.

## Git

Work branch: `fix/stockflow-production-pos-and-api-remediation`. No force push,
no automatic merge into `main`.
