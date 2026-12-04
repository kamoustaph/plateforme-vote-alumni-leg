import { defineConfig, devices } from '@playwright/test';

/**
 * Vote d'essai de bout en bout : backend Spring Boot (code envoyé dans les journaux, canal « log »)
 * + build Angular servi comme en production. Base PostgreSQL vierge requise (E2E_DB_URL).
 */
const BACKEND_PORT = 8081;
const WEB_PORT = 4300;
const chrome = process.env.E2E_CHROME_PATH;

export default defineConfig({
  testDir: '.',
  outputDir: './test-results',
  timeout: 180_000,
  fullyParallel: false,
  workers: 1,
  reporter: [['list'], ['html', { outputFolder: './playwright-report', open: 'never' }]],
  use: {
    baseURL: `http://127.0.0.1:${WEB_PORT}`,
    locale: 'fr-FR',
    timezoneId: 'Europe/Paris', // fuseau différent de Dakar : l'affichage doit rester à l'heure de Dakar
    // Captures nettes pour la documentation : animations désactivées pendant les tests
    contextOptions: { reducedMotion: 'reduce' },
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    launchOptions: chrome ? { executablePath: chrome } : {},
  },
  projects: [{ name: 'mobile', use: { ...devices['Pixel 7'], ...(chrome ? { launchOptions: { executablePath: chrome } } : {}) } }],
  webServer: [
    {
      command: `java -jar ../../backend/target/vote-backend.jar --server.port=${BACKEND_PORT} > backend.log 2>&1`,
      cwd: __dirname,
      url: `http://127.0.0.1:${BACKEND_PORT}/actuator/health/readiness`,
      timeout: 120_000,
      reuseExistingServer: false,
      env: {
        DB_URL: process.env.E2E_DB_URL ?? 'jdbc:postgresql://localhost:5432/vote_e2e',
        DB_USER: process.env.E2E_DB_USER ?? 'vote',
        DB_PASSWORD: process.env.E2E_DB_PASSWORD ?? 'vote',
        JWT_SECRET: 'e2e-secret-e2e-secret-e2e-secret-0123456789',
        OTP_CHANNELS: 'log',
        LANG: 'C.UTF-8',
        LC_ALL: 'C.UTF-8',
        ADMIN_BOOTSTRAP_USERNAME: 'admin',
        ADMIN_BOOTSTRAP_PASSWORD: 'EssaiE2E2026',
        ADMIN_BOOTSTRAP_FULLNAME: 'Pôle candidatures (essai)',
      },
    },
    {
      command: 'node server.mjs',
      cwd: __dirname,
      url: `http://127.0.0.1:${WEB_PORT}/`,
      reuseExistingServer: false,
      env: { E2E_WEB_PORT: String(WEB_PORT), E2E_BACKEND_URL: `http://127.0.0.1:${BACKEND_PORT}` },
    },
  ],
});
