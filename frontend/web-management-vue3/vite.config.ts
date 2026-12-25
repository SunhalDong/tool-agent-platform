import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueJsx from '@vitejs/plugin-vue-jsx'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    vueJsx(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    },
  },
  server: {
    port: 5173,
    // Windows 下部分编辑器的原子写入会让文件监听报 EBUSY，改用轮询更稳
    watch: {
      usePolling: true,
      interval: 300,
    },
    proxy: {
      // 接口规范路径自带 /api 前缀（/api/v1、/api/v2、/api/v4 ...），原样转发到后端 8080
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
