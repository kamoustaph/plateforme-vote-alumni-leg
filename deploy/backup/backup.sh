#!/bin/sh
# Sauvegarde de la base pendant toute la durée du scrutin et jusqu'à la proclamation :
# pg_dump compressé toutes les BACKUP_INTERVAL_MINUTES minutes, conservé sur le VPS
# BACKUP_KEEP_DAYS jours. Copie hors du serveur facultative avec rclone (BACKUP_RCLONE_REMOTE,
# ex. « stockage:vote-sauvegardes ») : Google Drive, stockage objet du fournisseur VPS, etc.
set -eu
: "${PGHOST:=db}" "${PGUSER:=vote}" "${PGDATABASE:=vote}"
: "${BACKUP_INTERVAL_MINUTES:=15}" "${BACKUP_KEEP_DAYS:=30}" "${BACKUP_DIR:=/backups}"
export PGHOST PGUSER PGDATABASE
mkdir -p "$BACKUP_DIR"

run_backup() {
  ts=$(date -u +%Y%m%dT%H%M%SZ)
  file="$BACKUP_DIR/vote-$ts.dump"
  if pg_dump --format=custom --compress=9 --no-owner --file="$file.tmp"; then
    mv "$file.tmp" "$file"
    echo "$(date -Iseconds) sauvegarde OK : $file ($(du -h "$file" | cut -f1))"
    if [ -n "${BACKUP_RCLONE_REMOTE:-}" ]; then
      if rclone copy --config /config/rclone.conf "$file" "$BACKUP_RCLONE_REMOTE"; then
        echo "$(date -Iseconds) copie hors serveur OK"
      else
        echo "$(date -Iseconds) ERREUR copie hors serveur" >&2
      fi
    fi
  else
    rm -f "$file.tmp"
    echo "$(date -Iseconds) ERREUR pg_dump" >&2
  fi
  find "$BACKUP_DIR" -name 'vote-*.dump' -mtime +"$BACKUP_KEEP_DAYS" -delete
}

if [ "${1:-}" = "once" ]; then run_backup; exit 0; fi

until pg_isready -q; do echo "attente de la base…"; sleep 3; done
while true; do
  run_backup
  sleep $((BACKUP_INTERVAL_MINUTES * 60))
done
