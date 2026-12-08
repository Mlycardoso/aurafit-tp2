# syntax=docker/dockerfile:1
# Etapa 1: build de produção do Angular (environment.production.ts -> API em /api)
FROM node:24-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# Etapa 2: Nginx servindo somente os arquivos estáticos.
# A configuração (SPA, cache, gzip, headers, proxy /api) é montada de deploy/nginx/.
FROM nginx:1.28-alpine
COPY --from=build /src/dist/front/browser/ /usr/share/nginx/html/
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --retries=5 CMD wget -q --spider http://127.0.0.1/healthz || exit 1
