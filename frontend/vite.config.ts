import { defineConfig } from 'vite';
import { loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  return {
    plugins: [react()],
    server: {
      host: '127.0.0.1',
      proxy: {
        '/api': {
          target: env.VITE_BACKEND_URL ?? 'http://127.0.0.1:8080',
          configure(proxy) {
            // The browser request is same-origin with Vite; do not turn it into a cross-origin
            // request when forwarding to the local backend's stricter CORS filter.
            proxy.on('proxyReq', proxyRequest => proxyRequest.removeHeader('origin'));
          },
        },
      },
    },
  };
});
