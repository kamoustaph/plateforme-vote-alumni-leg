# syntax=docker/dockerfile:1.7
FROM postgres:19-alpine
RUN apk add --no-cache rclone tzdata
ENV TZ=Africa/Dakar HOME=/tmp
COPY --chmod=755 backup.sh /usr/local/bin/backup.sh
# Jamais en root : utilisateur « postgres » de l'image par défaut ; sur le VPS, docker-compose.yml
# le remplace par l'utilisateur « vote » du serveur, propriétaire de /opt/vote/sauvegardes.
USER 70:70
# « unhealthy » si aucune sauvegarde récente (plus de deux intervalles) : visible dans docker compose ps
HEALTHCHECK --interval=5m --timeout=10s --start-period=3m --retries=1 \
  CMD find "${BACKUP_DIR:-/backups}" -name 'vote-*.dump' -mmin "-$(( ${BACKUP_INTERVAL_MINUTES:-15} * 2 + 5 ))" | grep -q . || exit 1
ENTRYPOINT ["/usr/local/bin/backup.sh"]
