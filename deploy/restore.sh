#!/bin/sh
# Restauration d'une sauvegarde sur le VPS :
#   cd /opt/vote && ./restore.sh sauvegardes/vote-AAAAMMJJTHHMMSSZ.dump
# ATTENTION : remplace le contenu actuel de la base.
set -eu
[ $# -eq 1 ] || { echo "Usage : $0 <fichier.dump>"; exit 1; }
cd "$(dirname "$0")"
docker compose stop backend
docker compose exec -T db pg_restore --clean --if-exists --no-owner -U vote -d vote < "$1"
docker compose start backend
echo "Restauration terminée."
