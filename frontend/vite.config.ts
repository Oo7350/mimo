import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import Components from "unplugin-vue-components/vite";
import { ElementPlusResolver } from "unplugin-vue-components/resolvers";
import { resolve } from "path";

export default defineConfig({
  plugins: [
    vue(),
    // Element Plus 按需引入：模板里的 el-xxx 与 v-loading 等指令在使用处才 import，
    // 不再走 main.ts 的 app.use(ElementPlus) 全量注册（入口 chunk 1.25 MB → 见文档实测）。
    // importStyle: false —— 组件样式仍由 main.ts 统一引入 element-plus/dist/index.css，
    // 避免每个组件各自引入一份 style 造成重复。
    Components({
      resolvers: [ElementPlusResolver({ importStyle: false })],
      dts: "src/components.d.ts",
    }),
  ],
  resolve: {
    alias: {
      "@": resolve(__dirname, "src"),
    },
  },
  define: {
    global: "globalThis",
  },
  server: {
    port: 5173,
    // v2.22.30（BUG-208）：显式对 unload 事件 opt-in。
    // 不加这一行，**每个页面**控制台都会有一条
    // 「Permissions policy violation: unload is not allowed in this document.」——
    // 来源是 sockjs-client/lib/utils/event.js 的 attachEvent("unload")（WebSocket 掉线重连那套），
    // 不是业务代码。Chrome 近年把 unload 收进了 Permissions-Policy（默认不允许），
    // 于是这个第三方库的监听被拦下并逐页告警。
    // 两种收尾方式：① 显式 opt-in（这行）—— 代价是这一页可能进不了 bfcache；② 把 sockjs 换掉。
    // 选①的是因为它零改动、行为与库的预期一致；哪天换成原生 WebSocket，这行就该删。
    // 生产同样要有：frontend/nginx.conf 的 add_header Permissions-Policy。
    headers: {
      "Permissions-Policy": "unload=(self)",
    },
    proxy: {
      "/api": {
        target: "http://localhost:8080",
        ws: true,
        changeOrigin: true,
        // SSE 需要禁用缓冲和压缩
        configure: (proxy) => {
          proxy.on('proxyReq', (proxyReq) => {
            // 对 SSE 请求禁用缓冲
            if (proxyReq.getHeader('accept')?.toString().includes('text/event-stream')) {
              proxyReq.setHeader('cache-control', 'no-cache')
            }
          })
          proxy.on('proxyRes', (proxyRes) => {
            // SSE 流式响应不压缩，避免缓冲
            if (proxyRes.headers['content-type']?.includes('text/event-stream')) {
              delete proxyRes.headers['content-encoding']
              delete proxyRes.headers['content-length']
            }
          })
          proxy.on('error', (err) => {
            console.error('[Vite Proxy] error:', err.message)
          })
        },
      },
    },
  },
});
