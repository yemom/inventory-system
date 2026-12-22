import axios, { AxiosRequestConfig } from 'axios';

/**
 * ------------------------------------------------------------
 * BASE URL RESOLUTION
 * ------------------------------------------------------------
 * Two distinct URLs are involved and must not be conflated:
 *
 * 1. Browser / public URL — `NEXT_PUBLIC_API_BASE_URL`
 *    e.g. http://localhost:8081/api/v1
 *    Used for every request the browser makes. The host reaches
 *    the Spring Boot container through the 8081 -> 8080 mapping.
 *
 * 2. Docker-internal / server-side URL — `API_INTERNAL_BASE_URL`
 *    e.g. http://backend:8080/api/v1
 *    Only resolvable from inside the compose network. It is used
 *    when server-side Next.js code has to call the backend.
 *
 * The `backend` hostname is NOT resolvable by the user's browser,
 * so it is never used as the public URL.
 *
 * When no URL is configured, one is derived from the page's own origin rather
 * than assumed to be `localhost`. The assumption is wrong whenever the browser
 * is not on the machine running the API — a colleague opening the app from
 * their own desk, or a phone on the shop network — and the symptom is
 * `ERR_CONNECTION_REFUSED` on every request with no hint as to why, because
 * `localhost` in the browser means *the browser's own machine*. Deriving from
 * `location.hostname` reaches the same server in every one of those cases.
 */
/**
 * A missing/invalid production API configuration is a deployment fault, not
 * something an API service should paper over with a local fallback. Failing
 * loudly here means the build or the first request names the problem, instead
 * of the browser silently talking to `localhost`.
 */
export class ApiConfigurationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'ApiConfigurationError';
  }
}

const DEFAULT_API_PORT = '8081';
const DEFAULT_LOCAL_API_BASE_URL = `http://localhost:${DEFAULT_API_PORT}/api/v1`;
const PRODUCTION_API_VARIABLE = 'NEXT_PUBLIC_API_BASE_URL';

/** Reads an env var, treating an empty string as absent. */
function envUrl(value: string | undefined): string | undefined {
  const trimmed = value?.trim();
  return trimmed ? trimmed : undefined;
}

function stripTrailingSlash(value: string): string {
  return value.replace(/\/+$/, '');
}

function validateAbsoluteUrl(raw: string): string {
  let parsed: URL;
  try {
    parsed = new URL(raw);
  } catch {
    throw new ApiConfigurationError(
      `${PRODUCTION_API_VARIABLE} is not a valid absolute URL: "${raw}". ` +
        'Set it to the production API base, for example https://inventory-system-vxcz.onrender.com/api/v1.',
    );
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new ApiConfigurationError(
      `${PRODUCTION_API_VARIABLE} must use http or https (received "${parsed.protocol}").`,
    );
  }
  return stripTrailingSlash(parsed.toString());
}

/** Local development only: derive the API host from the page origin. */
function derivedBrowserBaseUrl(): string {
  if (typeof window === 'undefined') {
    return DEFAULT_LOCAL_API_BASE_URL;
  }
  const { protocol, hostname } = window.location;
  return `${protocol}//${hostname}:${DEFAULT_API_PORT}/api/v1`;
}

const LOCAL_HOST_PATTERN = /(^|\/\/)(localhost|127\.0\.0\.1|0\.0\.0\.0|192\.168\.|10\.|172\.(1[6-9]|2\d|3[01])\.)/i;

function assertNotLocalUrl(url: string): void {
  if (LOCAL_HOST_PATTERN.test(url)) {
    throw new ApiConfigurationError(
      `${PRODUCTION_API_VARIABLE} points at a local/private address in a production build: "${url}". ` +
        'The deployed frontend must call the production Render API, not localhost. ' +
        'Set NEXT_PUBLIC_API_BASE_URL=https://inventory-system-vxcz.onrender.com/api/v1 at build time and redeploy.',
    );
  }
}

const IS_PRODUCTION = process.env.NODE_ENV === 'production';

/** Resolve the single public/browser API base URL. */
function resolvePublicApiBaseUrl(): string {
  const configured = envUrl(process.env.NEXT_PUBLIC_API_BASE_URL);
  if (configured) return validateAbsoluteUrl(configured);
  if (IS_PRODUCTION) {
    // Production build time (SSR): do not bake in a fake local URL. The browser
    // will refuse to run without the real value; getApiBaseUrl() reports why.
    return '';
  }
  // Local development / automated tests: derive from the page origin.
  return derivedBrowserBaseUrl();
}

const PUBLIC_API_BASE_URL = resolvePublicApiBaseUrl();

/** Server-side-only base URL, never sent to the browser. */
function resolveServerApiBaseUrl(): string {
  const internal = envUrl(process.env.API_INTERNAL_BASE_URL);
  if (!internal) return PUBLIC_API_BASE_URL;
  return validateAbsoluteUrl(internal);
}

const SERVER_API_BASE_URL = resolveServerApiBaseUrl();

/** Validate production configuration on the browser, where it actually matters. */
function assertProductionBrowserConfiguration(): void {
  if (!IS_PRODUCTION || typeof window === 'undefined') return;
  if (!PUBLIC_API_BASE_URL) {
    throw new ApiConfigurationError(
      `${PRODUCTION_API_VARIABLE} is missing in the deployed frontend. ` +
        'Set it to https://inventory-system-vxcz.onrender.com/api/v1 at build time and redeploy. ' +
        'NEXT_PUBLIC_* variables are inlined at build time, so changing the value requires a new deployment.',
    );
  }
  // A local production-like build (Docker Compose) is served over plain http;
  // a deployed frontend is https and must never be configured with a local API.
  if (window.location.protocol === 'https:') {
    assertNotLocalUrl(PUBLIC_API_BASE_URL);
  }
}

export const getApiBaseUrl = (): string => {
  if (typeof window === 'undefined') return SERVER_API_BASE_URL;
  assertProductionBrowserConfiguration();
  return PUBLIC_API_BASE_URL;
};
export const SESSION_EXPIRED_EVENT = 'stockflow:session-expired';
export const BRANCH_CHANGED_EVENT = 'stockflow:branch-changed';

/**
 * How long a single request may take before it is abandoned.
 *
 * This was 15s, which is fine locally and wrong in production. The deployed
 * backend runs on a platform that scales instances to zero when idle, so the
 * first request after a pause waits for the instance to boot, which routinely
 * takes 30-60s. At 15s the client gave up and cancelled the request — exactly
 * what the browser showed: a login "cancelled" at 15.1s with no response at all,
 * reported as "Backend unavailable … check CORS_ALLOWED_ORIGINS".
 *
 * The connection was fine; we simply stopped waiting for it.
 */
const REQUEST_TIMEOUT_MS = 60_000;
const AUTH_COLD_START_TIMEOUT_MS = 120_000;

/**
 * Methods that may be sent again after a failed attempt.
 *
 * Only requests that change nothing. A timed-out `POST /sales` may well have
 * been committed before the response was lost, and re-sending it would sell the
 * customer's basket twice — so writes are never retried automatically, however
 * tempting it looks.
 */
function isRetryable(config?: { method?: string }): boolean {
  const method = (config?.method ?? 'get').toLowerCase();
  return method === 'get' || method === 'head' || method === 'options';
}

const apiClient = axios.create({
  // Resolved per environment; `undefined` keeps axios' default
  // same-origin behaviour for the (currently unused) server path.
  baseURL: getApiBaseUrl(),
  headers: { 'Content-Type': 'application/json' },
  // Distinguishes a genuine transport failure from an HTTP error,
  // so the UI can say "Backend unavailable" instead of "Network Error".
  timeout: REQUEST_TIMEOUT_MS,
});

apiClient.interceptors.request.use((config) => {
  const headers = config.headers;
  if (!headers.get?.('X-Request-ID') && !headers['X-Request-ID']) {
    const requestId = typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `sf-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
    headers['X-Request-ID'] = requestId;
  }
  if (config.url?.startsWith('/auth/')) {
    config.timeout = Math.max(config.timeout ?? 0, AUTH_COLD_START_TIMEOUT_MS);
  }
  if (typeof window !== 'undefined') {
    const token = localStorage.getItem('auth_token');
    if (token) config.headers.Authorization = `Bearer ${token}`;
    const lang = localStorage.getItem('stockflow_language');
    if (lang) {
      config.headers['Accept-Language'] = lang;
    }
    try {
      const user = JSON.parse(localStorage.getItem('auth_user') ?? 'null') as { id?: number } | null;
      const branchId = user?.id == null ? null : localStorage.getItem(`stockflow_branch_${user.id}`);
      if (branchId) config.headers['X-Branch-Id'] = branchId;
    } catch {
      // A malformed local profile must not prevent normal API requests.
    }
  }
  return config;
});

apiClient.interceptors.response.use(
  (res) => res,
  async (error) => {
    if (error.response?.status === 401 && typeof window !== 'undefined') {
      // Never swallow the error — it propagates so callers can label
      // it with the resource they were fetching. Clear the stale token
      // and notify AuthProvider so the in-app session state is dropped;
      // the dashboard layout then performs a soft router redirect to
      // /login. (A hard window.location here would abort the
      // request that triggered it and surface a misleading
      // "AxiosError: Network Error" instead of the real 401.)
      localStorage.removeItem('auth_token');
      localStorage.removeItem('auth_user');
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
    }

    // Typed as an Axios config plus our two flags, rather than as an object
    // carrying only the flags — the latter has no overlap with AxiosRequestConfig
    // and so cannot be passed back to `apiClient.request`.
    const config = error.config as
        | (AxiosRequestConfig & { __retried?: boolean; __timedOut?: boolean })
        | undefined;

    // A timeout is not the same as "the backend is down", and the two used to
    // share one message that pointed the operator at CORS. Tagged here so the
    // error layer can say what actually happened.
    if ((error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') && config) {
      config.__timedOut = true;
    }

    // One retry for a safe request that produced no response. Either the
    // connection never established or it was dropped — which is what a platform
    // waking a cold instance looks like from here. The second attempt lands on a
    // server that is up by then, so the user is not shown an error for something
    // that has already recovered on its own.
    if (config && !config.__retried && !error.response && isRetryable(config)) {
      config.__retried = true;
      return apiClient.request(config);
    }

    return Promise.reject(error);
  }
);

/**
 * Fetch EVERY page of a paginated list endpoint (Spring Page or plain
 * array). The first request asks for a large page; when the backend
 * reports totalPages > 1 we pull the remaining pages too. This is what
 * guarantees "list all real data" in the UI instead of silently
 * showing only the first page.
 */
export async function fetchAllPages<T = any>(
  url: string,
  params: Record<string, any> = {},
): Promise<T[]> {
  // Matches the backend's max page size (WebConfig.MAX_PAGE_SIZE).
  // The loop below still walks every page, so no rows are ever lost.
  const PAGE_SIZE = 100;
  const all: T[] = [];
  let page = 0;
  let totalPages = 1;

  while (page < totalPages) {
    const res = await apiClient.get(url, {
      params: { ...params, page, size: PAGE_SIZE },
    });
    const payload = res.data?.data ?? res.data;
    const content: T[] = Array.isArray(payload)
      ? payload
      : (payload?.content ?? []);
    all.push(...content);
    totalPages = Array.isArray(payload)
      ? 1
      : Math.max(1, Number(payload?.totalPages ?? 1));
    page += 1;
  }

  return all;
}

export default apiClient;
