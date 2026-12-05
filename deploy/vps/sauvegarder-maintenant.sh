#!/bin/bash
# Sauvegarde immédiate (ex. juste après la clôture) : /opt/vote/sauvegarder-maintenant.sh
set -euo pipefail
cd /opt/vote
docker compose exec -T backup /usr/local/bin/backup.sh once
echo "Dernières sauvegardes :"
find sauvegardes -maxdepth 1 -type f -printf '%TY-%Tm-%Td %TH:%TM  %s octets  %f\n' | sort | tail -3
