# Mise en ligne sur un VPS — guide pas à pas

Durée : environ 1 h (hors délai de création du domaine). Coût indicatif : environ 5 € par mois pour le
serveur et 15 € par an pour un domaine `.org`.

## 1. Acheter le VPS

Caractéristiques nécessaires (Java + PostgreSQL + Caddy) :

| | Minimum | Pourquoi |
|---|---|---|
| Processeur | 2 vCPU | |
| Mémoire | **4 Go** | 2 Go est trop juste pour Java + PostgreSQL |
| Disque | 40 Go SSD/NVMe | base, sauvegardes, images |
| Système | **Ubuntu 24.04 LTS** | le script d'installation est prévu pour lui (Debian 12 fonctionne aussi) |
| Emplacement | Europe de l'Ouest (France) | faible latence vers Dakar et la diaspora européenne |
| IPv4 | incluse | indispensable pour le domaine |

Proposition : **OVHcloud VPS-1** (2 vCores, 4 Go, 40 Go NVMe, IPv4, anti-DDoS, sauvegarde quotidienne
incluse), commandé depuis le site Sénégal d'OVHcloud (paiement possible en FCFA) :

1. Créer un compte client OVHcloud (e-mail du Comité ou du Pôle, pas un compte personnel si possible).
2. Commander **VPS-1**, localisation **France**, système **Ubuntu 24.04**, durée 1 mois (renouvelable).
3. À l'étape « Accès », **ajouter une clé SSH** (voir ci-dessous) : c'est plus sûr qu'un mot de passe.
4. Une fois le VPS livré, noter son **adresse IPv4** (e-mail de livraison ou espace client).

Créer une clé SSH sur votre ordinateur (Windows 10/11 : PowerShell ; Mac/Linux : Terminal) :

```bash
ssh-keygen -t ed25519 -C "vote-admin"        # Entrée pour accepter, choisir une phrase secrète
cat ~/.ssh/id_ed25519.pub                     # à copier dans l'espace client du fournisseur
```

## 2. Acheter le domaine

| Choix | Prix indicatif | Conditions |
|---|---|---|
| **`.org`** (ex. `alumni-leg-diourbel.org`) | environ 15 € TTC la 1re année | ouvert à tous, immédiat |
| `.sn` (ex. `alumni-leg.sn`) | environ 17 700 FCFA chez OVHcloud Sénégal | réservé aux personnes morales : il faut que l'association soit déclarée et fournir des justificatifs ; délai de traitement |

Pour être prêt à temps, prenez un `.org` chez le même fournisseur que le VPS (un seul espace client), sauf
si l'association est déjà enregistrée légalement et souhaite le `.sn`.

L'adresse de la plateforme sera un sous-domaine, par exemple **`vote.alumni-leg-diourbel.org`**.

## 3. Pointer le domaine vers le VPS

Dans la zone DNS du domaine (espace client du registraire), ajouter :

| Type | Sous-domaine | Cible | TTL |
|---|---|---|---|
| A | `vote` | adresse IPv4 du VPS | 3600 |
| CAA | `vote` | `0 issue "letsencrypt.org"` | 3600 |

Vérifier (quelques minutes à quelques heures) : `ping vote.alumni-leg-diourbel.org` doit répondre avec l'IP du VPS.

## 4. Préparer le dépôt GitHub

1. Créer le dépôt `plateforme-vote-alumni-leg` (privé) et y pousser le projet.
2. Faire une première version pour publier les images : `git tag v1.0.0 && git push origin v1.0.0`.
   Le job « images » réussit ; le job « deploy » échouera tant que les étapes 5 et 6 ne sont pas faites : c'est normal.

## 5. Installer le serveur (une seule fois)

```bash
ssh root@ADRESSE_IP_DU_VPS          # chez OVHcloud l'utilisateur initial peut être « ubuntu » : ssh ubuntu@IP puis sudo -i
curl -fsSL https://raw.githubusercontent.com/VOTRE-COMPTE/plateforme-vote-alumni-leg/main/deploy/vps/installer-vps.sh -o installer-vps.sh
DOMAINE=vote.alumni-leg-diourbel.org EMAIL=comite@exemple.org REGISTRE=ghcr.io/votre-compte bash installer-vps.sh
```

(Dépôt privé : copier le script depuis votre ordinateur avec `scp deploy/vps/installer-vps.sh root@IP:` .)

Le script affiche le **mot de passe du premier administrateur** : notez-le.

Puis compléter l'envoi des e-mails :

```bash
nano /opt/vote/.env      # SMTP_HOST, SMTP_USERNAME, SMTP_PASSWORD, MAIL_FROM
```

Fournisseur SMTP : par exemple Brevo (offre gratuite limitée à un nombre d'e-mails par jour : vérifiez
qu'elle couvre le nombre d'électeurs, sinon prendre l'offre payante pour le mois du scrutin). Déclarer et
valider l'adresse d'expédition et le domaine chez le fournisseur SMTP pour éviter les courriers indésirables.

## 6. Autoriser GitHub à déployer

Sur votre ordinateur, créer une clé réservée au déploiement :

```bash
ssh-keygen -t ed25519 -f vote-deploy -N "" -C "github-deploy"
ssh-copy-id -i vote-deploy.pub vote@ADRESSE_IP_DU_VPS     # ou ajouter vote-deploy.pub à /home/vote/.ssh/authorized_keys
ssh-keyscan -t ed25519 ADRESSE_IP_DU_VPS                  # empreinte du serveur
```

Dans GitHub : *Settings → Environments → New environment* « production », puis :

| Type | Nom | Valeur |
|---|---|---|
| Secret | `VPS_HOST` | adresse IP du VPS |
| Secret | `VPS_USER` | `vote` |
| Secret | `VPS_SSH_KEY` | contenu du fichier `vote-deploy` (clé privée) |
| Secret | `VPS_KNOWN_HOSTS` | résultat de `ssh-keyscan` |
| Variable | `DOMAIN_NAME` | `vote.alumni-leg-diourbel.org` |

Supprimer ensuite le fichier `vote-deploy` de votre ordinateur (la clé n'est plus utile qu'à GitHub).

## 7. Déployer

*Actions → Déploiement → Run workflow*, version `v1.0.0` (ou un nouveau tag `v1.0.1`).
Le workflow copie la configuration, démarre les conteneurs et vérifie `https://vote…`.
Caddy obtient automatiquement le certificat HTTPS au premier accès.

## 8. Avant le scrutin

1. Se connecter sur `https://vote…/admin/connexion` (admin + mot de passe noté), **changer le mot de passe**, créer un compte par membre du Pôle.
2. Ajouter les photos des candidat(e)s, importer la liste électorale.
3. Vote d'essai avec de faux électeurs, vérification des exports, **remise à zéro**.
4. Faire valider le paramétrage par le Comité électoral, programmer l'ouverture et la clôture.
5. Diffuser la notice (`docs/notice-electeurs.pdf`) avec le communiqué.

## Commandes utiles sur le VPS

```bash
cd /opt/vote
docker compose ps                         # état des services
docker compose logs -f backend            # journaux de l'application
./sauvegarder-maintenant.sh               # sauvegarde immédiate (à faire juste après la clôture)
ls -lh sauvegardes/                       # sauvegardes (toutes les 15 min)
scp vote@IP:/opt/vote/sauvegardes/vote-*.dump .   # (depuis votre ordinateur) récupérer une copie
./restore.sh sauvegardes/vote-AAAAMMJJTHHMMSSZ.dump  # restauration
```
