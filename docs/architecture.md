# Architecture LIAM GROUPE

## Slices métier

```mermaid
flowchart LR
  Next["Site Next.js et back-office"] --> API["API Spring Boot"]
  API --> Shop["shop · commandes boutique"]
  API --> OGAB["restaurant · précommandes OGAB"]
  API --> Fitness["fitness · formules et abonnements"]
  API --> Pageant["pageant · éditions et candidatures"]
  Shop --> Neon[("Neon PostgreSQL")]
  OGAB --> Neon
  Fitness --> Neon
  Pageant --> Neon
```

Chaque slice possède ses contrôleurs, services, DTO et accès aux données. Le slice `auth` expose l’identité courante. Le noyau `shared` fournit la sécurité, les erreurs HTTP et les utilitaires communs. Flyway applique les migrations et Hibernate valide le schéma au démarrage.

## Authentification

```mermaid
sequenceDiagram
  participant N as Next.js
  participant S as Supabase Auth
  participant A as Spring Security
  N->>S: Connexion
  S-->>N: Session et JWT ES256
  N->>A: Authorization Bearer JWT
  A->>S: Chargement du JWKS si nécessaire
  A->>A: Validation de la signature, des claims et du rôle
  A-->>N: Réponse API
```

Le client tente une seule actualisation de session à la suite d’un 401. Les routes admin exigent `ROLE_ADMIN`. L’identité métier provient du claim `sub`.

## Précommande invitée

```mermaid
sequenceDiagram
  participant V as Visiteur
  participant A as Spring Boot
  participant D as Neon
  participant W as WhatsApp
  V->>A: Articles, quantités et coordonnées
  A->>D: Lit les prix et enregistre la commande
  A-->>V: Numéro, total et lien wa.me
  V->>W: Ouvre le lien puis envoie le message
  V->>A: Consulte le statut avec le numéro de commande
```

Le statut initial est `PENDING_WHATSAPP`. L’agence confirme la commande dans le back-office à réception du message. Les tâches quotidiennes annulent les précommandes invitées encore en attente au-delà de 24 heures.

## Candidature Miss Centrafrique

Le formulaire lit l’édition ouverte. La candidate peut déposer sa photo dans `pageant-photos` via Supabase Storage. L’API reçoit l’URL de la photo et les champs du formulaire. Elle vérifie l’échéance, l’âge et l’unicité des contacts, puis enregistre la candidature en `SUBMITTED`. Le back-office passe le dossier en revue et décide de l’approbation ou du rejet. L’API publique expose les candidates approuvées de l’édition ouverte avec un DTO filtré.

Les décisions de référence sont dans le [registre ADR](adr/README.md). L’essai Neon Auth/Storage reste un prototype.
