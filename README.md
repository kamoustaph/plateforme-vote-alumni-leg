# Plateforme de vote — Élection des membres du Bureau central

[![CI](https://github.com/kamoustaph/plateforme-vote-alumni-leg/actions/workflows/ci.yml/badge.svg)](https://github.com/kamoustaph/plateforme-vote-alumni-leg/actions/workflows/ci.yml)
[![Sécurité](https://github.com/kamoustaph/plateforme-vote-alumni-leg/actions/workflows/securite.yml/badge.svg)](https://github.com/kamoustaph/plateforme-vote-alumni-leg/actions/workflows/securite.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=kamoustaph_plateforme-vote-alumni-leg&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=kamoustaph_plateforme-vote-alumni-leg)
[![Couverture](https://sonarcloud.io/api/project_badges/measure?project=kamoustaph_plateforme-vote-alumni-leg&metric=coverage)](https://sonarcloud.io/summary/new_code?id=kamoustaph_plateforme-vote-alumni-leg)

**Réseau des Alumni du LEG (Lycée d’Enseignement Général de Diourbel) — Comité électoral, Pôle candidatures**

Application Spring Boot 4 (Java 21) + Angular 22, PostgreSQL 16, conteneurisée (Docker), déployée sur un
**VPS** par GitHub Actions (SSH), en HTTPS sur votre domaine (Caddy + Let’s Encrypt, certificat automatique).
Logo officiel du Lycée et couleurs relevées sur ce logo (bleu marine `#002060`, rouge `#d01018`, vert `#007038`, jaune `#f8e000`).

## Correspondance avec le cahier des charges

| Exigence | Réalisation |
|---|---|
| **§1 Un électeur, un vote** | Émargement par mise à jour conditionnelle atomique (`has_voted = false → true`) dans la même transaction que le dépôt ; testé avec 8 envois simultanés (1 seul enregistré). Aucune modification après validation. |
| **§1 Secret du vote** | Table `ballot` sans référence à l’électeur, sans horodatage, UUID aléatoire, un bulletin indépendant par poste, insertion mélangée. À la clôture, l’urne est « scellée » (réécriture des bulletins et des électeurs dans une même transaction). Aucun résultat avant la clôture, même pour les administrateurs. |
| **§1 Transparence** | Inscrits, votants, bulletins, détail par poste, contrôle « bulletins par poste = votants », bouton *Recompter*, bulletins anonymes dans l’export tableur pour un recomptage indépendant. |
| **§1 Simplicité** | Interface mobile en français, ~82 ko transférés au chargement initial, aucune police téléchargée, espace administrateur chargé à part. |
| **§2 Rôles** | Électeur (code à usage unique) ; administrateurs (compte et mot de passe propres à chaque membre). |
| **§3 Données** | Liste : prénom(s), nom, WhatsApp, e-mail. Fiche candidat(e) : prénom(s), nom, poste, bureau sectoriel (VP), photo recadrée carrée 400×400, < 300 Ko garantis. |
| **§4 Électeur** | Accès par code personnel (e-mail et/ou WhatsApp) ; accueil avec logo, consignes, dates/heures (heure de Dakar) ; 13 bulletins ; Pour/Contre/Neutre ou choix unique ; récapitulatif modifiable ; confirmation sans contenu. |
| **§5 Administrateurs** | Candidat(e)s et photos, **inscription en ligne obligatoire** des membres (code de confirmation par e-mail, base des inscrits filtrable et exportable, ouverture/fermeture des inscriptions), ouverture/clôture automatiques programmées + clôture manuelle, suivi en temps réel (10 s), dépouillement automatique, exports PDF et tableur, journal des actions paginé et filtrable, boîtes de dialogue de confirmation. |
| **§6 Décompte** | Candidat(e) unique élu(e) si Pour > Contre strictement (Neutre compté, affiché, non décisif). Plusieurs : majorité de voix ; égalité signalée, le Comité tranche. % sur les votants du poste. |
| **§7 Sécurité** | HTTPS (HSTS, CSP), mots de passe BCrypt, verrouillage après 5 échecs, limitation de débit, contacts visibles des seuls administrateurs, pare-feu (SSH/HTTP/HTTPS seulement), fail2ban, SSH par clé uniquement, sauvegardes toutes les 15 min sur le VPS + copie hors serveur facultative (rclone). |
| **§8 Tests et mise en service** | Vote d’essai automatisé, remise à zéro (`REMISE A ZERO`), contrôles de paramétrage pour la validation du Comité, notice électeurs (`docs/notice-electeurs.pdf`). |
| **Annexe** | Les 13 scrutins et 21 candidat(e)s sont créés par la migration `V2__scrutins_annexe.sql`. |

## Structure

```
backend/                Spring Boot (API REST, PostgreSQL, Flyway, exports PDF/XLSX)
frontend/               Angular (électeurs + administrateurs) ; docker/Caddyfile ; e2e/ (Playwright)
deploy/                 docker-compose (production), surcharge de build, sauvegardes, restauration
deploy/vps/             installer-vps.sh (installation initiale), deployer.sh, sauvegarder-maintenant.sh
.github/workflows/      ci.yml (tests), deploy.yml (images + déploiement SSH)
docs/                   notice-electeurs.pdf (+ générateur)
```

## Tests

```bash
# Backend : 45 tests (unitaires + intégration sur PostgreSQL vote_test)
cd backend && mvn verify
# Frontend : tests unitaires (Vitest)
cd frontend && npm ci && npm test
# Vote d'essai de bout en bout dans un navigateur mobile (base vierge vote_e2e)
cd backend && mvn -DskipTests package && cd ../frontend && npx ng build && npm run e2e
```

## Essai local complet (Docker)

```bash
cd deploy
docker compose -f docker-compose.yml -f docker-compose.build.yml --env-file .env.local-essai up -d --build
# http://localhost  — admin / EssaiLocal2026 ; codes de vote :
docker compose logs -f backend | grep "Code de vote"
```

## Sécurité et qualité (Trivy, SonarQube, Dependabot, Releases) — voir [docs/SECURITE-QUALITE.md](docs/SECURITE-QUALITE.md)

## Mise en production sur un VPS — voir [docs/GUIDE-VPS.md](docs/GUIDE-VPS.md)

En résumé : acheter un VPS Ubuntu 24.04 (2 vCPU, 4 Go de RAM) et un domaine, pointer le domaine vers
l'IP du VPS, lancer `deploy/vps/installer-vps.sh` une fois, renseigner 4 secrets GitHub, puis
`git tag v1.0.0 && git push origin v1.0.0`.

**Envoi des codes** : `OTP_CHANNELS=email` (SMTP), `whatsapp` (API WhatsApp Cloud de Meta, modèle « Authentification » à faire approuver) ou `email,whatsapp`. Ne jamais laisser `log` en production réelle.

**Sauvegardes** : `pg_dump` toutes les 15 minutes dans `/opt/vote/sauvegardes` ; copie hors serveur avec rclone (`BACKUP_RCLONE_REMOTE`) ; sauvegarde immédiate : `/opt/vote/sauvegarder-maintenant.sh` ; restauration : `/opt/vote/restore.sh sauvegardes/<fichier>.dump`.
