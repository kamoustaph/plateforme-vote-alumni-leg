# syntax=docker/dockerfile:1.7
# ---- Build Angular ----
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-audit --no-fund
COPY . .
RUN npm run build -- --configuration production

# ---- Caddy : HTTPS automatique (Let's Encrypt), fichiers statiques et proxy /api ----
FROM caddy:2-alpine
# Caddy tourne sans les droits root (utilisateur 10001). L'écoute sur 80/443 est permise par
# net.ipv4.ip_unprivileged_port_start=0 (docker-compose.yml) ; le volume des certificats (/data)
# est remis à cet utilisateur par deployer.sh.
RUN addgroup -S -g 10001 caddy && adduser -S -D -H -u 10001 -G caddy caddy \
    && mkdir -p /data /config && chown -R 10001:10001 /data /config
COPY docker/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /src/dist/frontend/browser /srv
USER 10001:10001
EXPOSE 80 443
# Caddy répond sur son interface d'administration locale (jamais exposée)
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD wget -q --spider http://127.0.0.1:2019/config/ || exit 1
