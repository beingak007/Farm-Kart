import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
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
