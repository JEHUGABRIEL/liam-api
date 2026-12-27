# LIAM Groupe API

Socle du monolithe modulaire LIAM Groupe, construit avec Spring Boot 3.3 et Java 21.

## Prérequis

- JDK 21. Vérifier avec `java -version`.
- Apache Maven 3.6.3 ou supérieur. Vérifier avec `mvn -version`.
- Docker pour les services du développement local qui en ont besoin.
- Node.js 22 et npm pour le frontend Next.js et les tests Playwright.
- Accès à PostgreSQL sur Neon ou à une instance PostgreSQL locale. Les tests HTTP de `mvn clean verify` utilisent une configuration autonome.
- Variables Supabase Auth et Storage pour le lancement de l’application.

## Build et lancement

```sh
mvn clean verify
```

Configurer les variables décrites dans [Connexion Neon](#connexion-neon) et [Supabase Auth et Storage](#supabase-auth-et-storage), puis lancer le profil de développement depuis la racine du dépôt. Ce profil lit aussi le fichier local `.env` au format `CLÉ=valeur`, sans guillemets autour des valeurs. Copier `.env.example` et renseigner les valeurs de Neon dev et de Supabase avant le premier lancement.

```sh
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Le JAR produit par le build se lance avec le profil de production via cette commande.

```sh
java -jar target/liam-api-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

Dans les deux profils, `GET http://localhost:8080/api/health` répond avec un statut HTTP 200 et le JSON `{"status":"UP"}` lorsque l’application est opérationnelle. En production, c’est la seule route Actuator exposée.

## Démarrer avec Docker

Docker et le plugin Docker Compose suffisent pour construire et lancer l’image. La construction Maven se déroule dans le premier étage. L’image d’exécution utilise le JRE 21 Alpine et lance le JAR avec l’utilisateur `app`.

Copier [`.env.example`](.env.example) vers `.env`. Pour lancer le conteneur seul, renseigner `DB_URL` et `DB_MIGRATION_URL` avec des adresses JDBC accessibles depuis celui-ci, ainsi que `DB_USERNAME` et `DB_PASSWORD` pour cette base. Utiliser `SUPABASE_URL`, `SUPABASE_JWKS_URL` et `SUPABASE_SERVICE_ROLE_KEY` du projet de développement ou de test. Les numéros WhatsApp des deux établissements servent aux commandes invitées. `LIAM_CORS_ALLOWED_ORIGINS` sert aux appels depuis le frontend.

```sh
docker build -t liam-backend:local .
docker run --rm -p 8080:8080 --env-file .env liam-backend:local
```

Pour utiliser PostgreSQL local avec Compose, renseigner dans `.env` un mot de passe local dans `DB_PASSWORD` et conserver les variables Supabase de développement. Compose configure les deux URL JDBC vers son service PostgreSQL et utilise `DB_USERNAME` comme rôle local, avec `liam_backend` par défaut. Flyway applique les migrations au démarrage, après que PostgreSQL est prêt.

```sh
docker compose up --build --wait
curl -fsS http://localhost:8080/api/health
docker compose down
```

Compose publie le backend et PostgreSQL sur les ports locaux 8080 et 5432. `docker compose down` conserve le volume PostgreSQL `pgdata`. Le frontend peut tourner séparément sur le port 3000 ou 3001 avec `NEXT_PUBLIC_API_URL=http://localhost:8080`.

L’image vérifie aussi `/api/health` depuis le conteneur. Le workflow GitHub Actions **Docker smoke test** vérifie le démarrage avec Compose et avec `docker run`, sur un PostgreSQL éphémère.

## Intégration et déploiement continus

Le [guide CI/CD](docs/ci-cd.md) documente les checks GitHub, le déploiement Render et la procédure de rollback.

Le [guide des environnements](docs/environments.md) décrit les ressources isolées, leur état et la rotation des secrets.

## Connexion Neon

Utiliser `liam-groupe-dev` en développement et `liam-groupe-prod` en production. Chaque projet utilise PostgreSQL 16 et possède sa propre base `liam_groupe` et son propre rôle `liam_backend`.

Dans Neon, ouvrir **Connect**, sélectionner la base et le rôle, puis relever les hôtes **Pooled** et **Direct**. Renseigner les variables d’environnement du processus à partir de [.env.example](.env.example).

| Variable | Valeur |
| --- | --- |
| `DB_URL` | URL JDBC de l’hôte Pooled (`-pooler`), port 5432, avec `sslmode=require`. |
| `DB_MIGRATION_URL` | URL JDBC de l’hôte Direct, port 5432, avec `sslmode=require`. Flyway utilise cette connexion. |
| `DB_USERNAME` | `liam_backend`. |
| `DB_PASSWORD` | Mot de passe du rôle dans le projet sélectionné. |

Fournir le mot de passe depuis le gestionnaire de secrets de l’environnement ou le conserver dans le fichier local `.env` ignoré par Git. Les commandes du plugin Maven `flyway:*` lisent les variables du terminal. Exporter ces variables avant de lancer ces commandes.

Pour ouvrir une session SQL avec `psql`, utiliser l’hôte Direct. `-W` demande le mot de passe sans le placer dans la commande.

```sh
psql -W "host=ep-example.eu-central-1.aws.neon.tech port=5432 dbname=liam_groupe user=liam_backend sslmode=require"
```

## Migrations Flyway

Au démarrage, Flyway applique les migrations en attente, puis Hibernate valide le schéma avec `ddl-auto: validate`. La migration V1 initialise l’historique Flyway. Consulter l’état des migrations pour l’environnement actuellement chargé avec cette commande.

```sh
mvn flyway:info
```

La console SQL Neon permet de consulter la version enregistrée.

```sql
SELECT version, description, success
FROM public.flyway_schema_history
ORDER BY installed_rank;
```

Toute évolution du schéma passe par un nouveau script `V{n}__{description}.sql` dans `src/main/resources/db/migration/`. Conserver les scripts déjà appliqués et réserver la console Neon à la consultation du schéma.

### Schéma boutique V2

`V2__shop_tables.sql` crée les commandes, leurs lignes et le catalogue boutique. La contrainte `idx_shop_order_order_no` garantit l’unicité du numéro et fournit son index. Lorsqu’une commande n’a pas de `user_id`, le nom et le téléphone de l’invité sont requis. Chaque ligne conserve le nom et le prix du produit commandé.

Charger les variables de **Neon dev**, puis exécuter `mvn flyway:migrate` pour appliquer V2 et `mvn flyway:info` pour contrôler la version. Au démarrage avec le profil `dev`, Hibernate valide ce schéma. Les entités utilisent `LocalDateTime` en UTC. Les callbacks JPA `@PrePersist` et `@PreUpdate` renseignent les horodatages de création et de modification. Pour une mise à jour SQL directe qui doit être horodatée, la requête renseigne `updated_at`.

### Schéma restaurant OGAB V3

`V3__restaurant_tables.sql` crée le menu, les commandes et leurs lignes. Le menu distingue les catégories `PLAT`, `ENTREE`, `DESSERT`, `BOISSON` et `AUTRE`. Les commandes acceptent un numéro de table facultatif et utilisent les statuts restaurant `READY` et `SERVED`. Chaque ligne conserve le nom et le prix du plat ou de la boisson commandés.

Sur **Neon dev**, exécuter `mvn flyway:migrate` pour appliquer V3 et `mvn flyway:info` pour contrôler sa version. Lancer `mvn spring-boot:run` avec le profil `dev` pour valider les mappings Hibernate. Comme pour V2, les entités horodatent les écritures JPA en UTC.

### Schéma GFitness V4

`V4__fitness_tables.sql` crée les formules et les abonnements. La contrainte `idx_user_subscription_one_active` garantit un seul abonnement `ACTIVE` par UUID. Chaque abonnement conserve le nom et le prix de sa formule au moment de la souscription. La relation JPA vers la formule est chargée à la demande et la désactivation d’une formule préserve ses abonnements.

Utiliser `findByUserIdAndStatus` avec `ACTIVE`. L’historique des abonnements utilise la requête paginée par utilisateur. Les dates d’abonnement sont des `LocalDate` et les horodatages JPA sont en UTC.

Sur **Neon dev**, exécuter `mvn flyway:migrate` puis `mvn flyway:info` pour contrôler V4. Le profil `dev` valide les mappings Hibernate au démarrage.

### Schéma concours Miss Centrafrique V5

La migration V5 crée `pageant_edition` et `contestant_registration`. Le téléphone est obligatoire et l’e-mail est facultatif. Chaque contact renseigné est unique au sein d’une édition. Une candidate sans compte peut être enregistrée avec `user_id` à `NULL`. PostgreSQL exige un motif pour le statut `REJECTED`.

Exécuter `mvn flyway:migrate` avec les variables de **Neon dev**, puis démarrer Spring Boot pour valider les mappings Hibernate. Les entités horodatent les écritures JPA en UTC. Le contrôle d’une seule édition ouverte appartient au service du TICKET-022.

### Gestion des éditions Miss Centrafrique

`GET /api/pageant/editions/current` publie l’édition ouverte et renvoie `404 NO_OPEN_EDITION` lorsque les inscriptions sont fermées. Une date limite peut être affichée. L’agence ouvre et ferme les inscriptions depuis les routes admin, avec un JWT qui porte le rôle `ADMIN`.

`GET /api/admin/pageant/editions` liste les éditions de la plus récente à la plus ancienne. La pagination démarre à `page=0` et utilise `size=20` par défaut, dans la limite de 100. `POST` crée une édition fermée et `PUT /{id}` modifie son titre et sa date limite. `PATCH /{id}/open` et `PATCH /{id}/close` changent l’état des inscriptions. Une seconde ouverture renvoie `422` tant qu’une autre édition est ouverte.

Le service sérialise sous transaction les mises à jour, ouvertures et fermetures avec un verrou PostgreSQL sur `pageant_edition`. Les lectures publiques restent accessibles pendant ces opérations.

`GET /api/pageant/editions/current/contestants` publie les candidates approuvées de l’édition ouverte dans l’ordre d’inscription. La réponse contient uniquement le nom, la ville, l’URL de la photo et la motivation. Elle renvoie `[]` quand l’édition ouverte n’a aucune candidate approuvée, ou `404 NO_OPEN_EDITION` en l’absence d’édition ouverte.

### Inscription au concours Miss Centrafrique

`POST /api/pageant/register` accepte une candidature avec ou sans compte. Si un JWT Supabase valide est fourni, son UUID est associé automatiquement. La réponse `201` contient `registrationId` et le statut `SUBMITTED`.

Le téléphone est obligatoire. Le backend stocke ses chiffres, ainsi que l’e-mail facultatif en minuscules sans espaces en bordure. Un contact déjà inscrit pour la même édition renvoie `409`. L’âge minimal (`liam.pageant.min-age`, 18 ans par défaut) et la date limite inclusive sont évalués avec la date locale de Bangui. Une édition fermée ou une échéance dépassée donne `422`.

La photo est facultative. Lorsqu’elle est fournie, transmettre l’URL HTTPS publique du bucket `pageant-photos` du projet Supabase configuré. L’adresse est conservée telle quelle.

### Revue admin des candidatures Miss Centrafrique

Un JWT portant le rôle `ADMIN` donne accès à `GET /api/admin/pageant/registrations` et à `GET /api/admin/pageant/registrations/{id}`. La liste accepte les filtres combinables `editionId` et `status`. Elle présente les candidatures de la plus récente à la plus ancienne et utilise `page=0` et `size=20` par défaut, avec un maximum de 100 par page.

`PATCH /api/admin/pageant/registrations/{id}/status` permet de passer de `SUBMITTED` à `REVIEWING` ou `REJECTED`, puis de `REVIEWING` à `APPROVED` ou `REJECTED`. Les deux décisions sont finales. Un rejet exige un motif de 10 à 500 caractères après retrait des espaces en bordure. Les autres statuts interdisent le motif. La transaction verrouille la candidature pendant la décision.

### Formules GFitness

`GET /api/fitness/plans` liste les formules actives avec `id`, `name`, `description`, `durationDays` et `price`.

Les routes sous `/api/admin/fitness/plans` exigent `ROLE_ADMIN`.

- `POST /api/admin/fitness/plans` crée une formule active et renvoie `201 Created`.
- `PUT /api/admin/fitness/plans/{id}` met à jour le nom, la description, la durée et le prix.
- `PATCH /api/admin/fitness/plans/{id}/active` reçoit `{"active":false}` ou `{"active":true}` pour modifier la visibilité de la formule.

Les réponses admin incluent `active`, `createdAt` et `updatedAt`. Les prix respectent `DECIMAL(12,2)`. Une modification ou une désactivation de formule préserve les conditions des abonnements déjà souscrits.

### Souscription GFitness

`POST /api/fitness/subscriptions` exige un JWT et accepte `{"planId":1}`. Le serveur utilise le `sub` du JWT comme UUID, copie les conditions de la formule et renvoie `201 Created` avec l’abonnement. La date de début est celle de Bangui et la date de fin correspond à la date de début plus la durée de la formule.

Une formule inactive ou inconnue renvoie `422`. Un abonnement `ACTIVE` existant entraîne un `409`. L’index unique partiel assure la même protection en cas de demandes simultanées. Le règlement se fait en présentiel.

### Consultation des abonnements GFitness

- `GET /api/fitness/subscriptions/my` renvoie l’abonnement actif de l’utilisateur courant. En l’absence d’un abonnement actif, l’API renvoie `404` et le code `NO_ACTIVE_SUBSCRIPTION`.
- `GET /api/fitness/subscriptions/my/history` renvoie tous ses abonnements, triés du plus récent au plus ancien. La pagination commence à `page=0`, avec `size=20` par défaut et une taille comprise entre `1` et `100`.

Les deux routes exigent un JWT et filtrent en base sur l’UUID issu du `sub`. Elles retournent le même DTO utilisateur que la souscription.

### Expiration des abonnements GFitness

Chaque jour à 2 h 10, heure de Bangui, la tâche GFitness passe en `EXPIRED` les abonnements encore `ACTIVE` dont `end_date` est strictement antérieure à la date locale. Un abonnement reste valide jusqu’à la fin de son dernier jour. L’expiration libère la place d’abonnement actif, et les écritures sont horodatées en UTC.

Le traitement s’exécute dans une transaction unique. Les logs contiennent le `traceId` et, après validation de la transaction, le nombre et les identifiants des abonnements expirés.

### Administration des abonnements GFitness

Les routes sous `/api/admin/fitness/subscriptions` exigent `ROLE_ADMIN`.

- `GET /api/admin/fitness/subscriptions` liste les abonnements du plus récent au plus ancien. Les filtres `status`, `planId` et `userId` sont combinables. La pagination commence à `page=0`, avec `size=20` par défaut et un maximum de 100.
- `GET /api/admin/fitness/subscriptions/{id}` renvoie le détail, dont l’UUID de l’utilisateur et la date de création en UTC.
- `PATCH /api/admin/fitness/subscriptions/{id}/cancel` passe un abonnement `ACTIVE` à `CANCELLED`. Le motif facultatif est limité à 500 caractères et journalisé en INFO avec les identifiants après validation de la transaction. Une référence inconnue renvoie `404` et un statut terminal renvoie `422`.

### Précommande invitée boutique

`POST /api/shop/orders/guest` accepte une liste `items` avec `productId` et `quantity`, ainsi que `guestName` et `guestPhone`. Le serveur calcule le total à partir du catalogue. La réponse `201 Created` contient `orderNo`, `totalAmount` et `whatsappUrl`, avec un en-tête `Location` vers la référence de commande. Le frontend ouvre le lien WhatsApp.

`GET /api/shop/orders/{orderNo}` permet de suivre une commande invitée sans authentification. La réponse `200 OK` contient uniquement `orderNo`, `status`, `totalAmount`, `createdAt` en UTC et `items` avec `productName`, `quantity` et `unitPrice`. Une référence inconnue ou liée à un compte renvoie le même `404` avec le code `RESOURCE_NOT_FOUND`.

Configurer `LIAM_WHATSAPP_SHOP_NUMBER` avec le numéro international de la boutique. Pour lancer les tests HTTP et PostgreSQL, fournir `SHOP_TEST_DB_URL`, `SHOP_TEST_DB_USERNAME` et `SHOP_TEST_DB_PASSWORD` pour une base PostgreSQL isolée de recette, puis lancer `mvn clean verify`. Flyway initialise cette base et les tests suppriment leurs données de recette.

### Expiration des commandes invitées OGAB

Chaque jour à 2 h 05, heure de Bangui, la tâche OGAB annule les commandes invitées encore `PENDING_WHATSAPP` et strictement plus anciennes que le délai configuré. Les dates sont comparées en UTC. Le délai est de 24 heures par défaut et se règle avec `LIAM_RESTAURANT_GUEST_ORDER_EXPIRATION_HOURS` (`liam.restaurant.guest-order.expiration-hours`).

Le traitement se fait dans une transaction unique. Les logs indiquent le `traceId` et les références annulées après validation de la transaction.

### Précommande invitée OGAB

`POST /api/restaurant/orders/guest` accepte des `items` avec `menuItemId` et `quantity`, les coordonnées `guestName` et `guestPhone`, ainsi qu’un `tableNumber` facultatif. Une table composée uniquement d’espaces, y compris insécables, est traitée comme absente. Les coordonnées et le numéro de table doivent tenir sur une seule ligne. Le serveur vérifie la disponibilité du menu, utilise les prix enregistrés et génère un numéro `OGAB-YYYYMMDD-XXXX`.

La réponse `201 Created` fournit `orderNo`, `whatsappUrl` et `totalAmount`, ainsi qu’un en-tête `Location` vers `/api/restaurant/orders/{orderNo}`. Configurer `LIAM_WHATSAPP_RESTAURANT_NUMBER` avec le numéro international OGAB. Si les deux numéros sont renseignés, l’application vérifie au démarrage qu’ils sont distincts après normalisation. Le frontend ouvre le lien WhatsApp fourni par le serveur.

### Administration des commandes boutique

Les trois routes exigent un JWT `ROLE_ADMIN`.

- `GET /api/admin/shop/orders` renvoie une page triée par date de création décroissante, puis par identifiant décroissant. Les filtres `status`, `dateFrom` et `dateTo` sont facultatifs. Les dates `YYYY-MM-DD` sont inclusives en UTC. La pagination commence à `page=0`, avec `size=20` par défaut et une taille comprise entre `1` et `100`.
- `GET /api/admin/shop/orders/{id}` renvoie le détail par identifiant interne, dont les coordonnées de l’invité et les articles.
- `PATCH /api/admin/shop/orders/{id}/status` accepte un objet comme `{"status":"CONFIRMED"}` et renvoie la commande mise à jour. Une transition interdite renvoie `422`, une commande inconnue `404`, et une requête invalide `400`.

Le parcours nominal est `PENDING_WHATSAPP` → `CONFIRMED` → `PREPARING` → `COMPLETED`. L’annulation est possible jusqu’à la préparation incluse. `COMPLETED` et `CANCELLED` sont terminaux.

### Expiration des commandes invitées boutique

Chaque jour à 2 h, heure de Bangui, la tâche annule les commandes invitées encore `PENDING_WHATSAPP` et strictement plus anciennes que le délai configuré. Les dates de création sont comparées en UTC. Le délai est de 24 heures par défaut et se règle avec `LIAM_SHOP_GUEST_ORDER_EXPIRATION_HOURS` (`liam.shop.guest-order.expiration-hours`).

Chaque exécution traite les annulations dans une transaction unique. Les logs associent le résultat ou l’erreur au `traceId` de l’exécution. Le résultat contient le nombre et les références des commandes annulées après validation de la transaction.

### Suivi et administration des commandes OGAB

`GET /api/restaurant/orders/{orderNo}` permet de suivre une commande invitée sans compte. Le DTO public contient le numéro, le statut, le total, la date de création UTC et les articles. Une référence inconnue ou liée à un compte renvoie `404`.

Les routes sous `/api/admin/restaurant/orders` exigent `ROLE_ADMIN`.

- `GET /api/admin/restaurant/orders` liste les commandes de la plus récente à la plus ancienne, puis par identifiant décroissant en cas d’égalité. Les filtres `status`, `dateFrom` et `dateTo` sont facultatifs. Les dates `YYYY-MM-DD` sont inclusives en UTC. La pagination commence à `page=0`, avec `size=20` par défaut et une taille de `1` à `100`.
- `GET /api/admin/restaurant/orders/{id}` renvoie le détail, avec les coordonnées, la table et les articles.
- `PATCH /api/admin/restaurant/orders/{id}/status` reçoit le nouveau `status`. Le parcours nominal est `PENDING_WHATSAPP` → `CONFIRMED` → `PREPARING` → `READY` → `SERVED`. L’annulation est possible jusqu’à `READY` inclus. `SERVED` et `CANCELLED` sont terminaux. Une transition interdite renvoie `422`.

## Intégration du site Next.js

Configurer `LIAM_CORS_ALLOWED_ORIGINS` avec les origines exactes autorisées, séparées par des virgules. Pour le développement local, utiliser par exemple `http://localhost:3000,http://localhost:3001`. Le site utilise `NEXT_PUBLIC_API_URL` et transmet le JWT Supabase dans `Authorization`.

La migration V6 ajoute les données d’affichage du catalogue Boutique. Pour initialiser le catalogue visible du site dans **Neon dev**, appliquer V6 puis exécuter [scripts/seed-catalog-dev.sql](scripts/seed-catalog-dev.sql) sur la connexion directe PostgreSQL. Le script conserve les références déjà présentes.

- `GET /api/shop/products` et `GET /api/restaurant/menu` renvoient le catalogue disponible et les identifiants à passer lors d’une précommande.
- Les mêmes ressources sous `/api/admin` permettent la consultation et l’édition du catalogue avec le rôle `ADMIN`. La suppression depuis l’écran admin désactive la référence et préserve l’historique.
- `POST /api/pageant/photos/upload-url` fournit le chemin et le jeton d’envoi pour une photo JPEG, PNG ou WebP de moins de 5 Mio. Le navigateur envoie le fichier à Supabase directement et transmet l’URL publique à `/api/pageant/register`.

## Supabase Auth et Storage

Supabase gère l’identité et les fichiers. Neon héberge la base métier. Les identifiants utilisateur stockés sur Neon sont les UUID de Supabase Auth, sans table utilisateur locale ni clé étrangère vers `auth.users`.

Le projet hébergé [liam-groupe](https://supabase.com/dashboard/project/qigssedaoxxjbljylbuq) utilise la connexion par email et mot de passe avec confirmation email. La recette a vérifié le refus d’une connexion avant confirmation, l’envoi du courriel à une adresse de l’équipe, l’activation du compte par le lien reçu et l’émission de JWT ES256. Le compte temporaire a été supprimé après la recette.

| Variable | Usage |
| --- | --- |
| `SUPABASE_URL` | URL HTTPS du projet Supabase. |
| `SUPABASE_JWKS_URL` | URL publique des clés de signature d’Auth, à `/auth/v1/.well-known/jwks.json`. |
| `SUPABASE_ANON_KEY` | Clé pour le frontend Next.js uniquement. |
| `SUPABASE_SERVICE_ROLE_KEY` | Clé fournie au processus Spring Boot par son gestionnaire de secrets. |

### Authentification de l’API

Les appels aux routes protégées envoient le JWT de session Supabase dans `Authorization: Bearer <token>`. Spring vérifie la signature ES256 avec le JWKS, l’émetteur `<SUPABASE_URL>/auth/v1`, l’audience `authenticated` et l’expiration. L’accès à `/api/admin/**` exige la valeur `admin` ou `ADMIN` dans `app_metadata.role`. Les réponses 401 et 403 utilisent le contrat du noyau partagé.

#### Tester GET /api/auth/me

1. Connecter un compte de test confirmé via le frontend Supabase et lire `session.access_token`. Avec Postman, envoyer `POST {{SUPABASE_URL}}/auth/v1/token?grant_type=password` avec l’en-tête `apikey: {{SUPABASE_ANON_KEY}}` et un corps JSON contenant `email` et `password`, puis relever `access_token` dans la réponse.
2. Dans Postman, appeler `GET http://localhost:8080/api/auth/me` avec ce jeton en **Bearer Token**, ou charger le jeton dans `LIAM_USER_JWT` et lancer la commande suivante.

```sh
curl -H "Authorization: Bearer $LIAM_USER_JWT" http://localhost:8080/api/auth/me
```

Le statut `200 OK` renvoie l’UUID Supabase, l’email du JWT et le rôle `USER` ou `ADMIN`. Un jeton absent, expiré ou dépourvu d’email reçoit `401 Unauthorized` au format `ApiError`. Garder le jeton de session dans le client de test ou dans l’environnement local.

### Règles Storage

Les buckets `pageant-photos` et `shop-images` sont publics en lecture par URL d’objet. Ils acceptent JPEG, PNG et WebP jusqu’à 5 Mo par fichier. Aucune policy `storage.objects` ne doit accorder l’écriture ou la suppression aux rôles `anon` et `authenticated` dans ces buckets. Le backend effectue ces opérations avec sa clé `service_role`. La création d’un objet échoue si le chemin existe déjà.

`generateSignedUrl` produit une URL de lecture pour la durée demandée. Pour un futur upload direct, le backend pourra autoriser l’opération et choisir le chemin, puis demander un jeton via l’API Supabase `createSignedUploadUrl`. Le frontend enverra ensuite le fichier avec `uploadToSignedUrl`, le chemin, le jeton retourné et le type MIME. Cette opération utilise sa clé `anon`.

## Noyau partagé

Les slices peuvent utiliser `WhatsAppLinkBuilder` avec les propriétés `liam.whatsapp.shop.number` et `liam.whatsapp.restaurant.number`. Fournir les numéros au format international via les variables décrites dans [.env.example](.env.example).

Les délais d’expiration de la boutique et d’OGAB sont indépendants et valent 24 heures par défaut. Configurer `LIAM_SHOP_GUEST_ORDER_EXPIRATION_HOURS` ou `LIAM_RESTAURANT_GUEST_ORDER_EXPIRATION_HOURS` pour modifier le délai du parcours correspondant.

`OrderNumberGenerator` produit un numéro candidat au format `PREFIX-YYYYMMDD-XXXX` avec une date UTC. Les futurs tickets shop et restaurant devront appliquer une contrainte unique et réessayer l’insertion en cas de collision.

Les erreurs HTTP exposent `timestamp`, `status`, `code`, `message` et `path`. Pour la validation de champs, `fieldErrors` contient des objets avec `field` et `message`. Le `traceId` reste dans les logs.

## Structure et conventions

```text
com.liamgroupe.backend
├── LiamGroupeApplication.java
├── shared/
│   ├── exception/
│   ├── security/
│   ├── config/
│   └── util/
├── auth/
├── shop/
├── restaurant/
├── fitness/
└── pageant/
```

- Chaque domaine regroupe ses fonctionnalités dans son propre package, avec un découpage vertical par fonctionnalité.
- Les packages métier sont indépendants et peuvent utiliser le code transversal de `shared`.
- Les contrôleurs délèguent immédiatement au service. La logique métier réside dans les services.
- Les DTO exposés utilisent de préférence des `record` Java. L’ajout de Lombok reste soumis à la validation de l’équipe.

## Architecture

Les quatre slices métier sont `shop`, `restaurant`, `fitness` et `pageant`. Le frontend Next.js appelle l’API Spring Boot. PostgreSQL métier est hébergé sur Neon, avec Supabase pour Auth et Storage.

- [Architecture et flux](docs/architecture.md) et [décisions ADR-01 à ADR-11](docs/adr/README.md)
- [Environnements dev, staging et prod](docs/environments.md)
- [Contrat OpenAPI et Swagger de staging](docs/api/README.md)
- [Runbook de déploiement et reprise](docs/runbook.md)
- [Guide du back-office](docs/user-guide-admin.md) et [gestion des précommandes WhatsApp](docs/user-guide-whatsapp.md)
- [Journal des versions](CHANGELOG.md)
