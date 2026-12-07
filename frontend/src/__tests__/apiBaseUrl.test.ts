/**
 * API base URL resolution.
 *
 * Production MUST read NEXT_PUBLIC_API_BASE_URL. It must never silently fall
 * back to localhost, and a missing/invalid production value must fail loudly
 * with a diagnostic that names the variable and the required redeployment.
 * Development keeps its intended local backend, derived from the page origin
 * so the browser reaches the same host on localhost or on a LAN address.
 */
describe('API base URL resolution', () => {
  const originalLocation = window.location;
  const originalNodeEnv = process.env.NODE_ENV;
  const setNodeEnv = (value: string | undefined) => {
    // NODE_ENV is typed as string | undefined and is read-only in the Next.js
    // types. Assigning undefined would store the literal "undefined", so delete
    // it instead when restoring. The cast is the same mutable-env view used by
    // the original helper (no `any`).
    const env = process.env as Record<string, string | undefined>;
    if (value === undefined) {
      delete env.NODE_ENV;
    } else {
      env.NODE_ENV = value;
    }
  };
  const originalApiBase = process.env.NEXT_PUBLIC_API_BASE_URL;
  const originalInternal = process.env.API_INTERNAL_BASE_URL;

  afterEach(() => {
    jest.resetModules();
    Object.defineProperty(window, 'location', {
      configurable: true,
      value: originalLocation,
    });
    setNodeEnv(originalNodeEnv);
    if (originalApiBase === undefined) delete process.env.NEXT_PUBLIC_API_BASE_URL;
    else process.env.NEXT_PUBLIC_API_BASE_URL = originalApiBase;
    if (originalInternal === undefined) delete process.env.API_INTERNAL_BASE_URL;
    else process.env.API_INTERNAL_BASE_URL = originalInternal;
  });

  function serveFrom(origin: string) {
    const url = new URL(origin);
    Object.defineProperty(window, 'location', {
      configurable: true,
      value: { ...url, origin, href: origin, protocol: url.protocol, hostname: url.hostname },
    });
  }

  async function resolveBrowserUrl(): Promise<string> {
    jest.resetModules();
    const { getApiBaseUrl } = await import('@/lib/api/apiClient');
    return getApiBaseUrl();
  }

  it('uses the configured production URL verbatim', async () => {
    setNodeEnv('production');
    process.env.NEXT_PUBLIC_API_BASE_URL = 'https://inventory-system-vxcz.onrender.com/api/v1';
    serveFrom('https://yemom-inventory-system.vercel.app');

    expect(await resolveBrowserUrl()).toBe(
      'https://inventory-system-vxcz.onrender.com/api/v1',
    );
  });

  it('refuses a localhost URL in a production build', async () => {
    setNodeEnv('production');
    process.env.NEXT_PUBLIC_API_BASE_URL = 'http://localhost:8081/api/v1';
    serveFrom('https://yemom-inventory-system.vercel.app');

    await expect(resolveBrowserUrl()).rejects.toThrow(/localhost|local\/private/i);
  });

  it('reports a missing production configuration clearly', async () => {
    setNodeEnv('production');
    delete process.env.NEXT_PUBLIC_API_BASE_URL;
    serveFrom('https://yemom-inventory-system.vercel.app');

    await expect(resolveBrowserUrl()).rejects.toThrow(/NEXT_PUBLIC_API_BASE_URL/);
  });

  it('reports a relative/invalid production configuration clearly', async () => {
    setNodeEnv('production');
    process.env.NEXT_PUBLIC_API_BASE_URL = '/api/v1';
    serveFrom('https://yemom-inventory-system.vercel.app');

    await expect(resolveBrowserUrl()).rejects.toThrow(/absolute URL/i);
  });

  it('derives the local API host from the page origin in development', async () => {
    setNodeEnv('development');
    delete process.env.NEXT_PUBLIC_API_BASE_URL;
    serveFrom('http://192.168.137.1:3000/products');

    expect(await resolveBrowserUrl()).toBe('http://192.168.137.1:8081/api/v1');
    expect(await resolveBrowserUrl()).not.toContain('localhost');
  });

  it('uses localhost when the dev page is on localhost', async () => {
    setNodeEnv('development');
    delete process.env.NEXT_PUBLIC_API_BASE_URL;
    serveFrom('http://localhost:3000/dashboard');

    expect(await resolveBrowserUrl()).toBe('http://localhost:8081/api/v1');
  });

  it('ignores an empty env var', async () => {
    setNodeEnv('development');
    process.env.NEXT_PUBLIC_API_BASE_URL = '';
    serveFrom('http://localhost:3000');

    expect(await resolveBrowserUrl()).toBe('http://localhost:8081/api/v1');
  });

  it('uses the server-side internal URL for server requests', async () => {
    setNodeEnv('development');
    process.env.NEXT_PUBLIC_API_BASE_URL = 'http://localhost:8081/api/v1';
    process.env.API_INTERNAL_BASE_URL = 'http://backend:8080/api/v1';
    jest.resetModules();
    // Simulate a server-side module load (no browser window).
    const originalWindow = global.window;
    // @ts-expect-error deliberately undefined for this assertion
    delete global.window;
    const { getApiBaseUrl } = await import('@/lib/api/apiClient');
    expect(getApiBaseUrl()).toBe('http://backend:8080/api/v1');
    global.window = originalWindow;
  });
});
