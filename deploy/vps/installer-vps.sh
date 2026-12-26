#!/bin/bash
# =====================================================================
# Installation initiale d'un VPS Ubuntu 24.04 LTS (ou Debian 12) pour la plateforme de vote.
# À lancer UNE fois, en root, sur un serveur neuf :
#
#   curl -fsSL https://raw.githubusercontent.com/<compte>/<depot>/main/deploy/vps/installer-vps.sh -o installer-vps.sh
#   sudo DOMAINE=vote.exemple.sn EMAIL=comite@exemple.sn REGISTRE=ghcr.io/<compte> bash installer-vps.sh
#
# Ce que fait le script :
#  - mises à jour (et mises à jour de sécurité automatiques), fuseau Africa/Dakar, mémoire d'échange ;
#  - Docker + Docker Compose (dépôt officiel Docker) ;
#  - utilisateur « vote » (déploiements, sans mot de passe) ;
#  - pare-feu : seuls SSH, HTTP et HTTPS sont ouverts ; fail2ban contre les attaques SSH ;
#  - connexion SSH par clé uniquement (si une clé est déjà installée pour root) ;
#  - dossier /opt/vote avec un fichier .env aux secrets générés aléatoirement.
# =====================================================================
set -euo pipefail

[[ "$(id -u)" -eq 0 ]] || { echo "Lancer ce script en root (sudo)."; exit 1; }

DOMAINE="${DOMAINE:-}"
EMAIL="${EMAIL:-}"
REGISTRE="${REGISTRE:-}"
UTILISATEUR="${UTILISATEUR:-vote}"
[[ -n "$DOMAINE" ]] || read -rp "Adresse de la plateforme (ex. vote.alumni-leg.sn) : " DOMAINE
[[ -n "$EMAIL" ]] || read -rp "E-mail du Comité (certificat HTTPS) : " EMAIL
[[ -n "$REGISTRE" ]] || read -rp "Registre des images (ex. ghcr.io/mon-compte) : " REGISTRE
REGISTRE=$(echo "$REGISTRE" | tr '[:upper:]' '[:lower:]')

echo "==> Mises à jour du système"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q
apt-get upgrade -yq
apt-get install -yq ca-certificates curl gnupg ufw fail2ban unattended-upgrades openssl
dpkg-reconfigure -f noninteractive unattended-upgrades
timedatectl set-timezone Africa/Dakar || true

echo "==> Mémoire d'échange (2 Go)"
if ! swapon --show | grep -q .; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "==> Docker"
if ! command -v docker >/dev/null; then
  # shellcheck source=/dev/null
  . /etc/os-release
  install -m 0755 -d /etc/apt/keyrings
  curl --proto "=https" --tlsv1.2 -fsSL "https://download.docker.com/linux/${ID}/gpg" -o /etc/apt/keyrings/docker.asc
  chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/${ID} ${VERSION_CODENAME} stable" \
    > /etc/apt/sources.list.d/docker.list
  apt-get update -q
  apt-get install -yq docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
mkdir -p /etc/docker
cat > /etc/docker/daemon.json <<'JSON'
{ "log-driver": "json-file", "log-opts": { "max-size": "20m", "max-file": "5" } }
JSON
systemctl enable --now docker
systemctl restart docker

echo "==> Utilisateur de déploiement « $UTILISATEUR »"
if ! id "$UTILISATEUR" >/dev/null 2>&1; then
  adduser --disabled-password --gecos "Deploiement plateforme de vote" "$UTILISATEUR"
fi
usermod -aG docker "$UTILISATEUR"
install -d -m 700 -o "$UTILISATEUR" -g "$UTILISATEUR" "/home/$UTILISATEUR/.ssh"
touch "/home/$UTILISATEUR/.ssh/authorized_keys"
if [[ -s /root/.ssh/authorized_keys ]]; then
  cat /root/.ssh/authorized_keys >> "/home/$UTILISATEUR/.ssh/authorized_keys"
  sort -u -o "/home/$UTILISATEUR/.ssh/authorized_keys" "/home/$UTILISATEUR/.ssh/authorized_keys"
fi
chown "$UTILISATEUR:$UTILISATEUR" "/home/$UTILISATEUR/.ssh/authorized_keys"
chmod 600 "/home/$UTILISATEUR/.ssh/authorized_keys"

echo "==> Pare-feu (SSH, HTTP, HTTPS uniquement)"
ufw default deny incoming
ufw default allow outgoing
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw allow 443/udp
ufw --force enable

echo "==> fail2ban"
cat > /etc/fail2ban/jail.d/sshd.local <<'CONF'
[sshd]
enabled = true
maxretry = 5
bantime = 1h
CONF
systemctl enable --now fail2ban
systemctl restart fail2ban

echo "==> SSH"
if [[ -s /root/.ssh/authorized_keys ]]; then
  # sshd retient la PREMIÈRE valeur lue : « 00- » passe avant les fichiers des hébergeurs
  # (ex. 50-cloud-init.conf qui autorise les mots de passe).
  rm -f /etc/ssh/sshd_config.d/99-vote.conf
  cat > /etc/ssh/sshd_config.d/00-vote.conf <<'CONF'
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin prohibit-password
CONF
  sshd -t
  systemctl reload ssh || systemctl reload sshd || true
  if sshd -T | grep -qi '^passwordauthentication no'; then
    echo "    Vérifié : connexion par mot de passe refusée."
  else
    echo "    ATTENTION : la connexion par mot de passe semble encore active (sshd -T)." >&2
  fi
  echo "    Connexion par mot de passe désactivée (clé SSH uniquement)."
else
  echo "    ATTENTION : aucune clé SSH pour root. Connexion par mot de passe laissée active."
  echo "    Ajoutez votre clé (ssh-copy-id) puis relancez ce script pour la désactiver."
fi

echo "==> Dossier /opt/vote"
install -d -m 750 -o "$UTILISATEUR" -g "$UTILISATEUR" /opt/vote /opt/vote/sauvegardes /opt/vote/rclone
if [[ ! -f /opt/vote/.env ]]; then
  ADMIN_MDP="Vote$(openssl rand -hex 6)"
  cat > /opt/vote/.env <<ENV
REGISTRY=$REGISTRE
TAG=latest
SITE_ADDRESS=$DOMAINE
ACME_EMAIL=$EMAIL
DB_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 32)
ADMIN_BOOTSTRAP_USERNAME=admin
ADMIN_BOOTSTRAP_PASSWORD=$ADMIN_MDP
ADMIN_BOOTSTRAP_FULLNAME=Pôle candidatures
OTP_CHANNELS=email
SMTP_HOST=
SMTP_PORT=587
SMTP_USERNAME=
SMTP_PASSWORD=
MAIL_FROM=
WHATSAPP_PHONE_NUMBER_ID=
WHATSAPP_ACCESS_TOKEN=
WHATSAPP_TEMPLATE_NAME=
WHATSAPP_TEMPLATE_LANGUAGE=fr
BACKUP_INTERVAL_MINUTES=15
BACKUP_KEEP_DAYS=30
BACKUP_RCLONE_REMOTE=
ENV
  chown "$UTILISATEUR:$UTILISATEUR" /opt/vote/.env
  chmod 600 /opt/vote/.env
  echo
  echo "    Mot de passe du premier administrateur (identifiant « admin ») : $ADMIN_MDP"
  echo "    Notez-le maintenant, puis changez-le après la première connexion."
else
  echo "    /opt/vote/.env existe déjà : conservé."
fi

IP=$(curl --proto "=https" -fsS4 https://api.ipify.org || hostname -I | awk '{print $1}')
cat <<FIN

==========================================================================
 Serveur prêt.
 1. Chez le registraire du domaine : enregistrement A  $DOMAINE  ->  $IP
 2. Compléter le SMTP dans /opt/vote/.env  (nano /opt/vote/.env)
 3. Ajouter la clé SSH de déploiement GitHub dans
    /home/$UTILISATEUR/.ssh/authorized_keys
 4. Lancer le déploiement depuis GitHub (tag v1.0.0 ou « Run workflow »).
==========================================================================
FIN
