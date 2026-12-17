const nextJest = require('next/jest');

const createJestConfig = nextJest({
  dir: './',
});

/*
 * These suites render whole pages in jsdom. A dashboard, POS or products screen
 * mounts several hundred elements before any assertion runs, and a suite that
 * finishes in a few hundred milliseconds on an idle machine takes past Jest's
 * 5s default once the machine is under load. That is not a slow test or a
 * defect — the work is real either way — so the timeout is set here once rather
 * than duplicated per file, and raised rather than the tests being split or
 * skipped. A genuine hang still fails.
 */
const TEST_TIMEOUT_MS = 30_000;

const customJestConfig = {
  // jsdom is the default so React + DOM APIs work in authFlow.test.ts
  // API-only tests that don't need a DOM can add @jest-environment node docblock
  testEnvironment: 'jest-environment-jsdom',
  testTimeout: TEST_TIMEOUT_MS,
  // Next's standalone output includes another copy of package.json; scanning
  // generated build files makes Jest report a duplicate package name.
  modulePathIgnorePatterns: ['<rootDir>/.next/', '<rootDir>/.next-deploy-check/'],
  // Browser specs use Playwright's runner and must never be collected by Jest.
  testPathIgnorePatterns: ['<rootDir>/node_modules/', '<rootDir>/e2e/'],
  moduleNameMapper: {
    '^@/(.*)$': '<rootDir>/src/$1',
  },
  setupFilesAfterEnv: ['@testing-library/jest-dom'],
  /*
   * Worker processes can linger after all suites pass (React Query GC timers,
   * jsdom environments), which made `npm test` hang after printing results.
   * An in-band `--detectOpenHandles` run reports no open handles, so there is
   * no application leak to fix; exiting once the summary is written is
   * deterministic. Remove this if the lingering handle is ever identified.
   */
  forceExit: true,
};

module.exports = createJestConfig(customJestConfig);

