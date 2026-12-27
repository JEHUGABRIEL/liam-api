# Essai Neon Auth et Object Storage

## Périmètre

Essai réalisé le 27 décembre 2026 sur la branche temporaire `poc-neon-auth-storage` du projet [Neon staging](https://console.neon.tech/app/projects/long-bread-41722728). La branche expire le 3 janvier 2027 à 02:00 UTC. Elle utilise des comptes fictifs et une image de test. L’organisation Neon est sur le plan Free.

## Résultats

| Contrôle | Résultat |
| --- | --- |
| Inscription et connexion | Un compte utilisateur et un compte administrateur fictifs se connectent à Neon Auth. |
| Vérification de JWT | Les deux JWT sont vérifiés par JOSE avec le JWKS de la branche. La signature utilise EdDSA / Ed25519. L’émetteur et l’audience correspondent à l’origine d’Auth. Le sujet est un UUID. |
| Rôle administrateur | La session Neon expose `admin` pour le compte promu. Dans les deux JWT, le claim `role` vaut `authenticated`. |
| Confirmation d’adresse | La branche exige un code e-mail OTP. Le fournisseur de courriel partagé de Neon a refusé la configuration par lien. La livraison d’un courriel n’a pas été testée. |
| Upload et lecture | Les buckets `pageant-photos` et `shop-images` acceptent un PUT signé et une lecture publique avec HTTP 200. Un PUT sans signature retourne 403. |
| CORS | Les deux buckets répondent HTTP 200 au prévol PUT depuis `http://localhost:3207` et autorisent l’origine. |
| Intégrité de l’upload | Une URL signée avec une taille et un type MIME donnés accepte les valeurs signées. Modifier la taille ou le MIME fait retourner HTTP 403. |

Les images de test ont été supprimées et les deux identifiants de stockage ont été révoqués après les vérifications.

## Conditions pour exécuter les huit parcours avec Neon

- **Spring Boot** doit vérifier l’émetteur, l’audience et la signature EdDSA avec le JWKS de la branche. L’ADR-03 définit aujourd’hui la signature ES256 de Supabase.
- **Rôles**. Définir la source d’autorisation administrateur côté backend. Une liste d’UUID de test en configuration suffit pour l’essai. L’intégration durable du rôle de la session Neon nécessite une décision d’architecture.
- **Next.js**. Raccorder la connexion à Neon Auth et vérifier le parcours avec le code e-mail OTP. La confirmation par lien nécessite un fournisseur d’e-mail compatible.
- **Fichiers**. Remplacer l’upload Supabase par un PUT S3 signé pour un seul objet. L’API doit limiter la taille déclarée à 5 Mo et autoriser uniquement JPEG, PNG et WebP avant de signer.
- **Recette**. Exécuter les huit parcours Playwright sur l’intégration Neon. Le rapport du TICKET-029 valide les parcours existants avec Supabase.

Sources techniques. [Gestion de Neon Auth](https://neon.com/docs/auth/guides/manage-auth-api) · [Authentification JWT](https://neon.com/docs/compute/functions/authentication) · [Accès Object Storage](https://neon.com/docs/storage/authentication)
