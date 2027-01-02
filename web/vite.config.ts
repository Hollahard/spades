import { defineConfig } from "vite";

export default defineConfig({
  base: "/play/",
  build: {
    outDir: "dist",
    assetsDir: "assets",
    emptyOutDir: true
  },
  server: {
    port: 5173,
    proxy: {
      "/auth": "https://hollahard-spades-server.onrender.com",
      "/ws": {
        target: "wss://hollahard-spades-server.onrender.com",
        ws: true
      },
      "/health": "https://hollahard-spades-server.onrender.com"
    }
  }
});
