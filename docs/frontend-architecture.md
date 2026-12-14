# Frontend architecture

The frontend is a Next.js App Router application written in TypeScript. It
provides the StockFlow user interface and calls the Spring Boot API; business
validation and authorization remain backend responsibilities.

## Source layout and routes

```text
frontend/src/
├── app/
│   ├── (auth)/                 Login and signup
│   ├── (dashboard)/            Authenticated ERP workspace
│   │   ├── accountant/         Ledger, statements, banking, payroll, tax
│   │   ├── finance/            Expenses, payments, receivables, payables
│   │   ├── inventory/          Stock, movements, adjustments, transfers
│   │   ├── purchases/          Purchase orders and returns
│   │   ├── sales/              Sales, POS, approvals, returns
│   │   ├── reports/            Operational and financial reports
│   │   └── ...                 CRM, customers, products, HR, settings, etc.
│   ├── (public)/               Public support page
│   ├── layout.tsx              Application provider tree
│   └── page.tsx                Root route
├── components/
│   ├── ui/                     Reusable controls and feedback states
│   ├── layout/                 Sidebar, top navigation, application shell
│   ├── dashboard/              Role-oriented dashboards
│   ├── reports/                Shared report presentation
│   ├── ai/                     Forecast and assistant visualizations
│   ├── payments/               Chapa checkout/refund controls
│   └── chat/                   Conversation UI
├── hooks/                      React Query hooks and mutations
├── lib/
│   ├── api/                    Shared HTTP client and domain API modules
│   ├── auth/                   Authentication context and error helpers
│   └── ...                     Dashboard, payment, design, and utility code
├── providers/                  Query and theme providers
├── types/                      Shared TypeScript declarations
└── __tests__/                  Jest and Testing Library tests

frontend/e2e/                   Playwright browser specifications
```

Parenthesized route-group names organize layouts without becoming URL
segments. The dashboard route group includes the current user-facing ERP pages;
the tree above groups representative paths, not a complete URL catalogue.

## Providers and state

The root layout nests `LocaleProvider`, `QueryProvider`, `AuthProvider`,
`ThemeProvider`, and `ToastProvider`. `LocaleProvider` exposes one i18next
instance through react-i18next and maintains the browser language preference.
TanStack React Query manages remote server data and mutations.
The query client defines shared stale/cache and retry behavior and clears its
cache on logout or session expiration. Authentication and theme state are held
in React context; individual pages also use component state as needed.

`AuthProvider` restores the browser session from `localStorage` entries for the
JWT and cached user profile. The shared Axios client reads the bearer token and
the selected branch header for requests. A 401 clears the browser session and
notifies the provider to redirect to login. This is client-side session
handling; Spring Security still authenticates every protected API request.

## API access

Domain modules under `src/lib/api/` wrap endpoint calls for sales, inventory,
purchases, finance, accounting, tax, payroll, HR, CRM, compliance, users,
warehouses, and other modules. Hooks under `src/hooks/` connect common reads
and mutations to React Query; successful mutations invalidate affected query
keys so derived screens can refresh.

The API client:

- Uses `NEXT_PUBLIC_API_BASE_URL` for browser requests and can use
  `API_INTERNAL_BASE_URL` for server-side requests.
- Adds the JWT bearer token and selected `X-Branch-Id` from browser state.
- Applies a request timeout and retries at most once only for safe read methods
  when no response was received; write requests are not automatically replayed.
- Normalizes API errors for the UI and surfaces invalid production API
  configuration instead of silently pointing a deployment at localhost.

The frontend API helpers accommodate the response shapes used by the backend,
including wrapped data and Spring page content. The controller/DTO pair remains
the definitive contract for each endpoint.

## UI and validation

Shared controls and loading/error/empty states live in `components/ui/`.
Domain-focused components live alongside layout, dashboard, reporting, AI,
chat, and payment components. Navigation checks permissions for presentation,
but direct API access is protected by backend authorization.

React Hook Form and Zod are dependencies used by form code where appropriate;
there is not one universal form abstraction for every page. Follow the
surrounding page's validated pattern when changing a form, and keep server-side
validation authoritative.

## Tests and build

- Jest and React Testing Library specs live in `src/__tests__/`.
- Playwright browser journeys live in `frontend/e2e/`; the configured project
  uses the installed Google Chrome channel.
- `next.config.js` builds standalone output for container deployment.
- The `type-check`, `lint`, `test`, `build`, and `test:e2e:chrome` scripts are
  declared in `frontend/package.json`.

Run commands from the [project README](../README.md) or see the
[automated testing guide](testing.md). UI permission checks and passing browser
journeys do not replace backend authorization, tenant-isolation, or financial
reconciliation tests.
