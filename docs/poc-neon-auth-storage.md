# Essai Neon Auth et Object Storage

## Périmètre

Essai réalisé le 27 décembre 2026 sur la branche temporaire `poc-neon-auth-storage` du projet [Neon staging](https://console.neon.tech/app/projects/long-bread-41722728). La branche expire le 3 janvier 2027 à 02:00 UTC. Elle utilise des comptes fictifs et une image de test. L’organisation Neon est sur le plan Free.

## Résultats

| Contrôle | Résultat |
| --- | --- |
| Inscription et connexion | Un compte utilisateur et un compte administrateur fictifs se connectent à Neon Auth. |
| Vérification de JWT | Les deux JWT sont vérifiés par JOSE avec le JWKS de la branche. La signature utilise EdDSA / Ed25519. L’émetteur et l’audience correspondent à l’origine d’Auth. Le sujet est un UUID. |
| Rôle administrateur | La session Neon expose `admin` pour le compte promu. Dans les deux JWT, le claim `role` vaut `authenticated`. |
| Confirmation d’adresse | La branche exige un code e-mail OTP. Le fournisseur de courriel partagé de Neon a refusé la configuration par lien. La réception d’un courriel OTP a été confirmée pour l’adresse de recette autorisée. |
| Upload et lecture | Les buckets `pageant-photos` et `shop-images` acceptent un PUT signé et une lecture publique avec HTTP 200. Un PUT sans signature retourne 403. |
| CORS | Les deux buckets répondent HTTP 200 au prévol PUT depuis `http://localhost:3207` et autorisent l’origine. |
| Intégrité de l’upload | Une URL signée avec une taille et un type MIME donnés accepte les valeurs signées. Modifier la taille ou le MIME fait retourner HTTP 403. |

Les images de test ont été supprimées et les deux identifiants de stockage ont été révoqués après les vérifications.

## Raccordement de la recette LIAM

- **Spring Boot** vérifie l’émetteur, l’audience, la signature EdDSA, l’expiration et l’adresse confirmée avec le JWKS de la branche. Le profil `neon-poc` active ce décodeur. L’ADR-03 définit la signature ES256 utilisée par Supabase.
- **Rôles**. L’API attribue `ADMIN` aux UUID de recette inscrits dans `NEON_POC_ADMIN_IDS` après vérification du JWT. L’attribution durable des droits de production reste à décider.
- **Next.js**. Le proxy Neon Auth gère la session, le formulaire de connexion présente le code OTP à la suite de l’inscription et le client API injecte le JWT de la session. La confirmation par lien nécessite un fournisseur d’e-mail compatible.
- **Fichiers**. Spring Boot signe un PUT S3 pour un seul objet, avec sa taille et son MIME. Il limite la taille déclarée à 5 Mo et autorise les formats JPEG, PNG et WebP. Le frontend envoie le fichier au stockage et transmet à l’API l’URL publique.
- **Recette**. Le runner `npm run e2e:neon` est documenté côté frontend. Ses comptes fictifs sont préparés avant les tests. La réception du code OTP a été vérifiée séparément du scénario Playwright de connexion.

## Validation de l’intégration

Les huit parcours Playwright ont réussi en 2 min 48 s avec Chromium, Next.js et Spring Boot lancés en local et connectés à Neon staging. Le test de photo vérifie aussi le rejet des uploads dont la taille ou le type MIME diffèrent du lien signé. Les 67 contrôles backend ciblés de non-régression Supabase et les six tests unitaires du client API sont passés.

[Branche frontend et commande de recette](https://github.com/JEHUGABRIEL/liam-groupe/tree/poc/neon-auth-storage)

Sources techniques. [Gestion de Neon Auth](https://neon.com/docs/auth/guides/manage-auth-api) · [Authentification JWT](https://neon.com/docs/compute/functions/authentication) · [Accès Object Storage](https://neon.com/docs/storage/authentication)
