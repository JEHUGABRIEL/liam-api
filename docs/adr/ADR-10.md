# ADR-10 — Intégrité des références utilisateur

## Contexte

L’identité Supabase et les données métier Neon résident dans deux bases séparées.

## Décision

Les services utilisent le JWT et les contrôles de propriété pour rattacher les données à leur utilisateur. Le schéma métier ne définit aucune clé étrangère vers auth.users.

## Conséquences

Prévoir explicitement les effets d’une suppression de compte côté métier. Les relations internes à Neon conservent leurs clés étrangères.
