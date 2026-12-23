import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api/orders': 'http://localhost:8081',
      '/api/outbox': 'http://localhost:8081',
      '/api/chaos': 'http://localhost:8082',
      '/api/dlq': 'http://localhost:8082',
      '/api/payments': 'http://localhost:8082'
    }
  }
});
