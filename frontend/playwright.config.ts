import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests in a real browser against the whole local stack: this app (`ng serve`), the backend
 * (`spring-boot:run`) and Keycloak, PostgreSQL and Mailpit from `docker compose up -d`, which must already run
 * (`e2e/global-setup.ts` checks it). Servers already running are reused, so the tests can run beside `npm start`.
 */
export default defineConfig({
  testDir: './e2e',
  globalSetup: './e2e/global-setup.ts',
  fullyParallel: true,
  forbidOnly: !!process.env['CI'],
  retries: process.env['CI'] ? 2 : 0,
  reporter: process.env['CI'] ? 'github' : 'list',
  use: {
    baseURL: 'http://localhost:4200',
    locale: 'pl-PL',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: './mvnw -q spring-boot:run',
      cwd: '../backend',
      url: 'http://localhost:8081/actuator/health',
      reuseExistingServer: !process.env['CI'],
      timeout: 180_000,
    },
    {
      command: 'npm start',
      url: 'http://localhost:4200',
      reuseExistingServer: !process.env['CI'],
      timeout: 120_000,
    },
  ],
});
