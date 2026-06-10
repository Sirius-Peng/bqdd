import { defineConfig, devices } from "@playwright/test";
import { existsSync } from "node:fs";

const useSystemChrome = !process.env.CI && existsSync("/Applications/Google Chrome.app");
const browserChannel = useSystemChrome ? { channel: "chrome" as const } : {};

export default defineConfig({
  testDir: "./tests",
  timeout: 30_000,
  use: {
    baseURL: "http://127.0.0.1:4173",
    trace: "on-first-retry"
  },
  webServer: {
    command: "npm run preview -- --port 4173",
    url: "http://127.0.0.1:4173",
    reuseExistingServer: !process.env.CI
  },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"], ...browserChannel } },
    { name: "mobile", use: { ...devices["Pixel 7"], ...browserChannel } }
  ]
});
