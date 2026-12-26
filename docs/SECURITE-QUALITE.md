# Sécurité et qualité du code — pipelines GitHub Actions

## Vue d'ensemble

| Pipeline | Quand | Ce qu'il fait | Bloque si… |
|---|---|---|---|
| **CI** (`ci.yml`) | chaque push sur `main`, chaque Pull Request | tests backend (PostgreSQL) et frontend avec couverture, **analyse SonarQube**, vote d'essai Playwright, construction des 3 images, **démarrage de la pile complète comme sur le VPS** (conteneurs non root), shellcheck | un test échoue, le *Quality Gate* SonarQube est rouge, la pile ne démarre pas |
| **Sécurité** (`securite.yml`) | push sur `main`, Pull Request, **chaque lundi**, à la demande | **Trivy** : scan des 3 images Docker, des dépendances Maven/npm, des secrets oubliés et de la configuration (Dockerfile, compose) ; résultats dans l'onglet **Security** | faille CRITIQUE corrigeable, secret dans le code, configuration dangereuse |
| **Déploiement** (`deploy.yml`) | tag `v*` (ex. `v1.2.0`) | construit les images **sur les serveurs de GitHub**, les **scanne avant publication**, les publie dans **GitHub Packages** avec SBOM et provenance, déploie sur le VPS, crée la **Release** | faille CRITIQUE corrigeable dans une image : rien n'est publié ni déployé |
| **Dependabot** (`dependabot.yml`) | chaque lundi | ouvre des Pull Requests de mise à jour (Maven, npm, images de base, actions) | — (chaque PR passe par le CI et la Sécurité) |

Les actions externes (Trivy, SonarQube, publication SARIF) sont **épinglées par empreinte de commit**
et non par numéro de version : en mars 2026, les étiquettes de version de `aquasecurity/trivy-action`
ont été détournées vers un programme qui volait les secrets des pipelines. Une empreinte de commit
ne peut pas être déplacée. Dependabot met ces empreintes à jour.

## Où les images sont-elles construites ?

**Jamais sur votre ordinateur.** Le `git push` d'un tag déclenche le pipeline « Déploiement » :
les machines de GitHub (runners `ubuntu-latest`) construisent les images, Trivy les scanne, puis elles
sont publiées dans `ghcr.io/kamoustaph/…`. Le VPS ne fait que les **télécharger** (`docker compose pull`).
Votre ordinateur sert seulement à écrire le code et à faire `git push`.

## Tags, Releases et Packages

| | Qu'est-ce que c'est ? | Rôle ici |
|---|---|---|
| **Tag** (`v1.2.0`) | Une étiquette Git posée sur un commit précis. | **Déclencheur** du déploiement et **numéro de version** : `git tag v1.2.0 && git push origin v1.2.0`. |
| **Release** | Une page GitHub construite **sur** un tag : notes de version, fichiers joints. | Créée automatiquement après un déploiement réussi : liste des changements, images publiées, guide des administrateurs et notice des électeurs en PDF. C'est l'historique lisible des versions mises en ligne. |
| **Package** | Un artefact publié dans un registre : ici les **images Docker** dans GitHub Container Registry (`ghcr.io`). | Ce que le VPS exécute. Chaque image existe en `v1.2.0`, `sha-xxxxxxx` et `latest`, avec son SBOM (liste de tous ses composants) et sa provenance (preuve qu'elle a été construite par ce dépôt). |

En résumé : le **tag** marque le code, le **package** est le produit construit à partir de ce code,
la **Release** est la fiche de version destinée aux humains. Revenir à une version précédente :
Actions > Déploiement > Run workflow > `v1.1.2`.

## Mise en place de SonarQube Cloud (une seule fois, ~10 minutes)

Gratuit pour un dépôt public.

1. Aller sur <https://sonarcloud.io> > **Log in with GitHub**.
2. **+ > Analyze new project** > importer l'organisation `kamoustaph` (plan **Free**), puis cocher
   le dépôt `plateforme-vote-alumni-leg` > **Set Up**.
3. Choisir **Previous version** comme définition du « nouveau code ».
4. **Désactiver l'analyse automatique** : *Administration > Analysis Method* > décocher
   **Automatic Analysis** (sinon l'analyse par GitHub Actions échoue : les deux ne peuvent pas coexister).
5. Sur la même page, choisir **With GitHub Actions** : SonarQube affiche un **jeton** (`SONAR_TOKEN`).
6. Sur GitHub : *Settings > Secrets and variables > Actions > New repository secret* :
   nom `SONAR_TOKEN`, valeur : le jeton. Ne le collez nulle part ailleurs.
7. Vérifier que l'**organisation** et la **clé du projet** affichées par SonarQube correspondent
   à `sonar-project.properties` (`kamoustaph` et `kamoustaph_plateforme-vote-alumni-leg`). Sinon,
   corriger ce fichier.
8. Relancer le CI (*Actions > CI > Run workflow*). Le résultat apparaît sur sonarcloud.io et le job
   « Qualité du code (SonarQube Cloud) » devient vert si le *Quality Gate* est respecté.

Tant que `SONAR_TOKEN` n'existe pas, le job SonarQube est simplement ignoré (le CI reste vert).

## Onglet « Security » de GitHub

*Security > Code scanning* : toutes les failles trouvées par Trivy (images, dépendances, configuration),
avec la gravité, le fichier et la version corrigée. On peut les marquer « fausse alerte » ou « risque
accepté » avec une justification. Les failles acceptées côté pipeline vont dans `.trivyignore`
(avec la raison et une date de réexamen).

## Protéger la branche `main` (recommandé)

*Settings > Branches > Add branch ruleset* (ou *Add rule*) pour `main` :

- **Require a pull request before merging** (même seul, cela oblige à passer par le CI) ;
- **Require status checks to pass** : cocher `Backend…`, `Frontend…`, `Vote d'essai…`,
  `Images Docker et configuration`, `Qualité du code (SonarQube Cloud)`, `Scan du dépôt…`,
  `Scan de l'image …` ;
- **Block force pushes**.

Ainsi, aucun code non testé, mal noté par SonarQube ou porteur d'une faille critique n'arrive sur `main`,
donc dans un tag, donc en production.

## Conteneurs sans droits root

| Conteneur | Utilisateur | Remarque |
|---|---|---|
| backend | non root (image Spring Boot) | — |
| web (Caddy) | `10001` | écoute 80/443 via `net.ipv4.ip_unprivileged_port_start=0` ; toutes les capacités Linux retirées sauf `NET_BIND_SERVICE` ; volume des certificats remis à l'utilisateur 10001 par `deployer.sh` |
| backup | utilisateur `vote` du serveur | les fichiers `/opt/vote/sauvegardes/*.dump` lui appartiennent ; aucune capacité Linux |
| db | `postgres` (image officielle) | — |

Le CI démarre la pile complète avec exactement ces réglages à chaque push : une erreur de droits
est détectée avant d'arriver sur le VPS.
