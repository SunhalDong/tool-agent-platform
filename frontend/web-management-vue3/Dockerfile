# =====================================================================
# Stage 1: 构建 Vue 3 静态产物
# =====================================================================
FROM node:22-alpine AS builder

WORKDIR /app

COPY package.json package-lock.json* ./
RUN npm ci --no-audit --no-fund || npm install --no-audit --no-fund

COPY . .
RUN npm run build-only

# =====================================================================
# Stage 2: Nginx 托管静态资源并反向代理后端 /api（含 SSE 流式支持）
# =====================================================================
FROM nginx:1.27-alpine

COPY --from=builder /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
