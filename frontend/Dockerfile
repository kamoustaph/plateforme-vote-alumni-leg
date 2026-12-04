# syntax=docker/dockerfile:1.7
# ---- Build Angular ----
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# ---- Caddy : HTTPS automatique (Let's Encrypt), fichiers statiques et proxy /api ----
FROM caddy:2-alpine
COPY docker/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /src/dist/frontend/browser /srv
EXPOSE 80 443
