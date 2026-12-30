import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Local domain via /etc/hosts (127.0.0.1 www.farmkart.com) + nginx:
    // without this Vite 6 blocks requests whose Host isn't localhost.
    allowedHosts: ['farmkart.com', 'www.farmkart.com'],
    proxy: {
      '/farm-kart': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/security-service': {
        target: 'http://localhost:8093',
        changeOrigin: true,
      },
    },
  },
});
