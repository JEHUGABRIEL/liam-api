# ADR-02 — Supabase Auth et serveur de ressources

## Contexte

Le site utilise Supabase pour identifier les utilisateurs.

## Décision

Conserver Supabase Auth pour la connexion. Spring Boot agit comme serveur de ressources JWT sans session applicative.

## Conséquences

Le client injecte le jeton Bearer. L’API applique ses contrôles de rôle et de propriété indépendamment du frontend.
