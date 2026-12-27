# CI/CD GitHub Actions

## Vérification des PR

Le workflow **Backend CI** utilise Java 21 et un PostgreSQL jetable. Il exécute `mvn clean verify` avec les tests d’intégration activés, `mvn flyway:info flyway:validate` puis `mvn spotless:check`. Spotless contrôle les espaces de fin de ligne et la terminaison des sources Java. Dependabot surveille les dépendances Maven et GitHub Actions. Activer les alertes et les mises à jour de sécurité Dependabot dans les réglages GitHub du dépôt.

Sur les branches `main` et `develop`, créer une règle exigeant une PR et le check **Maven, Flyway et Spotless** réussi. Laisser tourner le check sur une première PR pour pouvoir le sélectionner dans les réglages.

Les E2E Playwright sont disponibles à la demande depuis **Backend CI**, via l’option `run_e2e`. Un push sur `develop` les exécute avant le déploiement staging. Le rapport HTML est disponible dans les artefacts de la CI. Le secret GitHub `E2E_DATABASE_URL` pointe vers la base Neon dédiée du TICKET-027. Le paramètre manuel `frontend_ref` ou la variable `E2E_FRONTEND_REF` permet de sélectionner la révision du frontend à tester. La révision de référence inclut la recette du back-office du TICKET-030.

## Staging et production

| Git | Environnement GitHub | Activation du déploiement |
| --- | --- | --- |
| Push sur `develop` | `staging` | Variable du dépôt `STAGING_DEPLOY_ENABLED=true` |
| Push sur `main` | `production` | Variable du dépôt `PRODUCTION_DEPLOY_ENABLED=true`, puis approbation de l’environnement |

Créer les environnements GitHub explicitement et limiter chaque environnement à sa branche. Configurer l’approbateur requis sur `production` avant d’activer son workflow. L’approbation intervient avant la publication de l’image et le déploiement. La production reste désactivée tant que son service Render et ses accès ne sont pas prêts.

Sur Render, utiliser un service distinct pour chaque environnement, configuré sur une image GHCR `ghcr.io/jehugabriel/liam-api` et la route de santé `/api/health`. Autoriser le service à tirer les images du package GHCR. Configurer le port du service à 8080 et activer le profil Spring `staging` pour la recette hébergée et `prod` pour la production. Le profil `staging` expose Swagger UI et les routes OpenAPI.

Pour initialiser staging, laisser `STAGING_DEPLOY_ENABLED` désactivée lors du premier passage des E2E sur `develop`. Le workflow publie une première image utilisable à la création du service Render. Après configuration du service et de ses accès, activer la variable puis relancer le déploiement sur `develop`.

| Emplacement | Configuration |
| --- | --- |
| Variables de l’environnement GitHub | `RENDER_SERVICE_ID` et `BACKEND_URL` |
| Secrets de l’environnement GitHub | `DEPLOY_TOKEN`, avec les droits Render de déclenchement et de lecture des déploiements |
| Variables du service Render | `DB_URL`, `DB_MIGRATION_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_MIGRATION_USERNAME`, `DB_MIGRATION_PASSWORD`, `SUPABASE_URL`, `SUPABASE_JWKS_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `LIAM_WHATSAPP_SHOP_NUMBER`, `LIAM_WHATSAPP_RESTAURANT_NUMBER` et `LIAM_CORS_ALLOWED_ORIGINS` |
| Variables frontend | `NEXT_PUBLIC_API_URL`, `NEXT_PUBLIC_SUPABASE_URL` et `NEXT_PUBLIC_SUPABASE_ANON_KEY` du même environnement |

Le workflow construit une image Linux amd64 et la publie sur GHCR avec le SHA Git. Render déploie le digest exact. Flyway migre au démarrage et réessaie jusqu’à 50 fois d’obtenir le verrou, avec un réglage possible via `FLYWAY_LOCK_RETRY_COUNT`. La CI attend le statut Render `live`, puis vérifie `/api/health`, `/api/fitness/plans` et `/api/pageant/editions/current`. En production, le premier succès crée `v1.0.0` et les déploiements suivants incrémentent le correctif. Relancer le même commit conserve son tag.

## Rollback

1. Relever le dernier déploiement sain et son digest GHCR dans les résumés GitHub Actions ou l’historique Render.
2. Vérifier que l’ancienne image fonctionne avec le schéma Neon actuel. Flyway conserve les migrations déjà appliquées.
3. Dans l’onglet **Events** du service Render concerné, utiliser **Rollback** sur le déploiement retenu.
4. Vérifier `GET /api/health` et un parcours de recette adapté à l’environnement.
