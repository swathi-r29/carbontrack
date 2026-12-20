import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import path from 'path'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
  ],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },

  // Build optimization
  build: {
    // Rollup options for code splitting
    rollupOptions: {
      output: {
        // Chunk strategy for better code splitting
        manualChunks(id) {
          // Vendor libraries — separate chunks for parallel loading
          if (id.includes('node_modules')) {
            if (id.includes('lottie-react') || id.includes('lottie-web')) return 'vendor-lottie';
            if (id.includes('recharts')) return 'vendor-charts';
            if (id.includes('tesseract')) return 'vendor-ocr';
            if (id.includes('jspdf') || id.includes('html2canvas')) return 'vendor-pdf';
            if (id.includes('leaflet')) return 'vendor-maps';
            if (id.includes('react-hook-form')) return 'vendor-form';
            if (id.includes('lucide-react')) return 'vendor-icons';
            if (id.includes('zod')) return 'vendor-validation';
            if (id.includes('react-router-dom')) return 'vendor-router';
            return 'vendor';
          }
          // Leave pages/components ungrouped so React.lazy() in AppRouter actually code-splits per route
        },
      },
    },

    // Performance monitoring
    reportCompressedSize: true,
    chunkSizeWarningLimit: 500, // 500KB warning threshold
  },

  // Dev server
  server: {
    host: 'localhost',
    port: 5173,
    strictPort: true,
    // headers: {
    //   'Cross-Origin-Opener-Policy': 'same-origin-allow-popups',
    //   'Referrer-Policy': 'no-referrer-when-downgrade',
    // },
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },

  // CSS optimization
  css: {
    preprocessorOptions: {
      // Optimize CSS
    },
  },

  // Vite optimizations
  optimizeDeps: {
    include: [
      'react',
      'react-dom',
      'react-router-dom',
      'axios',
      'lucide-react',
    ],
    exclude: ['@vite/client'], // Don't optimize Vite's own modules
  },
})

