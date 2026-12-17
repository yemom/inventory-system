import { defineConfig, devices } from '@playwright/test';
import path from 'node:path';

const isCI = Boolean(process.env.CI);
const frontendRoot = process.cwd();
const backendRoot = path.resolve(frontendRoot, '..', 'backend');
const backendBaseURL = process.env.PLAYWRIGHT_API_BASE_URL ?? 'http://127.0.0.1:18081/api/v1';
const baseURL = process.env.PLAYWRIGHT_BASE_URL ?? 'http://127.0.0.1:13000';
const backendURL = new URL(backendBaseURL);
const backendOrigin = backendURL.origin;
const testDatabaseUrl =
  process.env.TEST_DATABASE_URL ??
  'jdbc:postgresql://127.0.0.1:55433/inventory_test_db';
const testBaseUrl = new URL(baseURL);

// E2E uses only a loopback PostgreSQL database with an explicitly test-named
// schema. This prevents an env override from pointing browser tests at shared
// staging or production data (the test profile uses create-drop).
const databaseUrl = new URL(testDatabaseUrl.replace(/^jdbc:/, ''));
if (
  !['localhost', '127.0.0.1', '::1'].includes(databaseUrl.hostname) ||
  !databaseUrl.pathname.toLowerCase().includes('test')
) {
  throw new Error(
    'E2E requires TEST_DATABASE_URL to point to a loopback PostgreSQL database with "test" in its name.',
  );
}
if (
  testBaseUrl.protocol !== 'http:' ||
  !['localhost', '127.0.0.1', '[::1]', '::1'].includes(testBaseUrl.hostname)
) {
  throw new Error('Chrome E2E may run only against a loopback HTTP frontend URL.');
}

const mavenWrapper = process.platform === 'win32' ? '.\\mvnw.cmd' : 'sh ./mvnw';

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  forbidOnly: isCI,
  retries: isCI ? 1 : 0,
  workers: 1,
  timeout: 60_000,
  expect: { timeout: 20_000 },
  reporter: [
    ['list'],
    ['html', { outputFolder: 'playwright-report', open: 'never' }],
  ],
  outputDir: 'test-results',
  use: {
    baseURL,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [
    {
      name: 'chrome',
      use: { ...devices['Desktop Chrome'], channel: 'chrome' },
    },
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
  webServer: [
    {
      // The E2E runner starts the backend as a server, then exercises it from
      // Playwright. Compiling all backend test sources here is unnecessary and
      // can take longer than Playwright's startup window on Windows; the
      // backend test suite is run separately by scripts/test-backend.ps1.
      command: `${mavenWrapper} -B -Dmaven.test.skip=true spring-boot:run`,
      cwd: backendRoot,
      url: `${backendOrigin}/actuator/health`,
      timeout: 180_000,
      reuseExistingServer: false,
      stdout: 'pipe',
      stderr: 'pipe',
      env: {
        SPRING_PROFILES_ACTIVE: 'test',
        SPRING_CONFIG_ADDITIONAL_LOCATION: 'file:./src/test/resources/',
        SERVER_PORT: backendURL.port,
        TEST_DATABASE_URL: testDatabaseUrl,
        TEST_DATABASE_USERNAME:
          process.env.TEST_DATABASE_USERNAME ?? 'stockflow',
        TEST_DATABASE_PASSWORD:
          process.env.TEST_DATABASE_PASSWORD ??
          'CI-Only-Test-Password-9f3a91c4',
      },
    },
    {
      command: `npm run dev -- --hostname 127.0.0.1 --port ${testBaseUrl.port || '13000'}`,
      cwd: frontendRoot,
      url: `${baseURL}/login`,
      timeout: 180_000,
      reuseExistingServer: false,
      env: {
        NEXT_PUBLIC_API_BASE_URL: backendBaseURL,
        NEXT_DIST_DIR: process.env.PLAYWRIGHT_NEXT_DIST_DIR ?? '.next-e2e',
      },
    },
  ],
});
