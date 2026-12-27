# ADR-11 — Périmètre Supabase

## Contexte

L’application utilise Supabase pour l’identité et les fichiers.

## Décision

Conserver Supabase pour Auth et Storage. Envoyer les opérations métier du frontend à Spring Boot.

## Conséquences

Les photos sont référencées par URL. Les clés de service restent côté serveur. L’essai Neon Auth/Storage n’a pas modifié cette décision.
