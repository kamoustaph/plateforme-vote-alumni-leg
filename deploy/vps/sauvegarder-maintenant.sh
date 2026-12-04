#!/bin/bash
# Sauvegarde immédiate (ex. juste après la clôture) : /opt/vote/sauvegarder-maintenant.sh
set -euo pipefail
cd /opt/vote
docker compose exec -T backup /usr/local/bin/backup.sh once
ls -lh sauvegardes | tail -3
