# Environnements LIAM GROUPE

Le dispositif de recette vise un coût de 0 €. `JEHUGABRIEL` est responsable de dev, staging et production et approuve les mises en production sur GitHub.

| Environnement | API Spring | Frontend | Supabase Auth et Storage | Neon |
| --- | --- | --- | --- | --- |
| Dev | `http://localhost:8080` | `http://localhost:3000` | `http://127.0.0.1:54321`, projet Docker `liam-dev` | [liam-groupe-dev](https://console.neon.tech/app/projects/orange-mouse-80796925), branche `main` |
| Staging | Render Free, service dédié à raccorder | Preview Vercel dédiée à `develop`, à raccorder | Projet hébergé `liam-staging`, à créer après libération d’une place Free | [liam-staging-db](https://console.neon.tech/app/projects/long-bread-41722728) |
| Prod | Service Render séparé à créer après validation du budget | Vercel `main`, activation commerciale en attente | `https://qigssedaoxxjbljylbuq.supabase.co`, projet LIAM actif réservé à la production | [liam-prod-db](https://console.neon.tech/app/projects/snowy-hat-16066527) |

**Recette à 0 €.** Tant que les deux places Supabase Free sont occupées, la recette des huit parcours se déroule dans GitHub Actions. Elle utilise la branche Neon `test`, base `liam_e2e`, et l’instance Supabase Docker `liam-test`, créée pour la suite. La base Neon staging reste disponible pour vérifier les migrations et les restaurations. Le déploiement Render staging et les Previews Vercel qui doivent lui être raccordées attendent un projet Supabase staging distinct. [Quota Supabase](https://supabase.com/docs/guides/platform/billing-on-supabase)

Garder les variables de production dans le seul environnement Vercel Production. Le plan Hobby réserve l’usage aux projets personnels ou non commerciaux. Une mise en service commerciale nécessite un hébergement compatible avec cet usage. [Conditions Vercel](https://vercel.com/legal/terms)

## Dev local

Lancer l’instance Supabase dédiée avec Docker et la CLI Supabase. Sa configuration active la confirmation par e-mail et crée les buckets publics `pageant-photos` et `shop-images`. Utiliser la boîte mail locale pour valider une inscription. La lecture anonyme passe par les URL publiques. Les écritures passent par le backend ou par un jeton d’upload signé par celui-ci.

```sh
supabase --workdir ops/supabase-dev start
supabase --workdir ops/supabase-dev status
```

Renseigner dans le `.env` local du backend `SUPABASE_URL=http://127.0.0.1:54321`, `SUPABASE_JWKS_URL=http://127.0.0.1:54321/auth/v1/.well-known/jwks.json` et la clé `SUPABASE_SERVICE_ROLE_KEY` émise par cette instance. Lancer Spring Boot avec le profil `dev`. Renseigner l’URL et la clé publique correspondante dans le frontend. L’interface de lecture des courriels locaux est accessible sur `http://127.0.0.1:54324`.

## Bases Neon

Le projet dev a atteint sa limite de branches permettant une création sans données. Staging et production disposent donc chacun d’un projet Neon Free distinct. Pour les deux projets, `liam_backend` sert aux lectures et écritures applicatives et `liam_migrator` est propriétaire de la base et exécute les migrations.

L’application utilise `DB_URL` sur l’hôte poolé et Flyway utilise `DB_MIGRATION_URL` sur l’hôte direct. Passer les identifiants applicatifs dans `DB_USERNAME` et `DB_PASSWORD`, puis les identifiants de migration dans `DB_MIGRATION_USERNAME` et `DB_MIGRATION_PASSWORD`. Pour le plugin Maven autonome, fournir les identifiants du migrateur au processus Maven dans `DB_USERNAME` et `DB_PASSWORD`. Utiliser `sslmode=require` sur les connexions JDBC Neon.

Le plan Free conserve six heures d’historique pour la restauration à un instant donné. Pour tester une restauration, noter un horodatage UTC sur staging après l’écriture d’une donnée de recette, créer une branche à cet instant et vérifier la donnée et `flyway_schema_history` sur cette branche. Consigner le résultat et supprimer la branche de restauration après validation. [Historique Neon](https://neon.com/docs/postgres/backup-restore/history-window)

Le 27 décembre 2026 à 01:26:47 UTC, une restauration de staging a retrouvé les six migrations et une donnée de recette supprimée depuis. La branche temporaire a été retirée après le contrôle. Le schéma de staging est à V6. Les migrations de production restent liées à l’activation de son déploiement.

## Stockage et rotation des secrets

- **Neon.** Les chaînes JDBC et les identifiants de staging et de production sont gérés dans leurs environnements GitHub et doivent être installés dans les services Render correspondants. Pour une rotation, régénérer le mot de passe du rôle concerné dans Neon, mettre à jour les coffres de cet environnement puis redéployer et contrôler `/api/health`.
- **Supabase.** Placer la clé de service dans le coffre GitHub et dans Render pour l’environnement correspondant. Publier uniquement l’URL et la clé publique `NEXT_PUBLIC_SUPABASE_ANON_KEY` dans Vercel. Pour une rotation, mettre à jour les références dans Render puis Vercel, valider la connexion et l’upload, et retirer les anciennes clés selon les instructions du projet. Pour les clés de signature, publier la nouvelle clé dans le JWKS avant la bascule et laisser expirer les sessions émises avec l’ancienne.
- **Render.** Stocker le jeton de déploiement dans le secret GitHub `DEPLOY_TOKEN` de l’environnement concerné. Créer le jeton de remplacement, vérifier un déploiement de recette, puis révoquer l’ancien.
- **Développement local.** Utiliser les fichiers `.env` ignorés par Git dans les dépôts backend et frontend. Les exemples versionnés contiennent des valeurs fictives.

Le [guide CI/CD](ci-cd.md) détaille l’activation du déploiement Render et le rollback.
