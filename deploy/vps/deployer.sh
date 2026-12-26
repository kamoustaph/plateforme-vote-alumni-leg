#!/bin/bash
# Mise à jour de la plateforme sur le VPS (appelé par GitHub Actions, ou à la main) :
#   echo "<jeton-ghcr>" | ./deployer.sh v1.0.0 <utilisateur-github>
# Sans jeton (images publiques) :  ./deployer.sh v1.0.0
set -euo pipefail
cd /opt/vote
TAG="${1:-latest}"
GHCR_USER="${2:-}"
[[ -f .env ]] || { echo "/opt/vote/.env absent : lancer d'abord installer-vps.sh" >&2; exit 1; }

# Valeur KEY=VAL dans .env (remplacée ou ajoutée)
set_env() {
  if grep -q "^$1=" .env; then sed -i "s/^$1=.*/$1=$2/" .env; else echo "$1=$2" >> .env; fi
}

# Version à déployer ; utilisateur du serveur pour le conteneur de sauvegarde (non root)
set_env TAG "$TAG"
set_env VOTE_UID "$(stat -c %u sauvegardes 2>/dev/null || id -u)"
set_env VOTE_GID "$(stat -c %g sauvegardes 2>/dev/null || id -g)"

TOKEN=""
if [[ ! -t 0 ]]; then TOKEN=$(cat || true); fi
if [[ -n "$TOKEN" && -n "$GHCR_USER" ]]; then
  echo "$TOKEN" | docker login ghcr.io -u "$GHCR_USER" --password-stdin >/dev/null
fi

# Téléchargement des images, avec nouvelles tentatives (coupures réseau ponctuelles, IPv6…)
for essai in 1 2 3 4 5; do
  if docker compose pull; then break; fi
  if [[ "$essai" -eq 5 ]]; then echo "Échec du téléchargement des images" >&2; exit 1; fi
  echo "Téléchargement interrompu, nouvel essai dans $((essai * 10)) s…" >&2
  sleep $((essai * 10))
done
# Caddy ne tourne plus en root : le volume des certificats lui est remis (idempotent, sans coupure)
docker compose run --rm --no-deps --user 0:0 --cap-add CHOWN --cap-add DAC_OVERRIDE --cap-add FOWNER \
  --entrypoint chown web -R 10001:10001 /data /config
docker compose up -d --remove-orphans
if [[ -n "$TOKEN" ]]; then docker logout ghcr.io >/dev/null || true; fi
docker image prune -f >/dev/null

for _ in $(seq 1 60); do
  if docker compose ps backend --format '{{.Health}}' | grep -q '^healthy$'; then
    echo "Déploiement $TAG : OK"
    docker compose ps
    exit 0
  fi
  sleep 5
done
echo "Le backend n'est pas devenu disponible" >&2
docker compose logs --tail 100 backend >&2
exit 1