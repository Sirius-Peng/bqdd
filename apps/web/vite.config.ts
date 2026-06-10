import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  test: {
    environment: "node",
    exclude: ["tests/**", "node_modules/**", "dist/**"],
    globals: true
  }
});
