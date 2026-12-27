# ADR-04 — Flyway et validation Hibernate

## Contexte

Le schéma doit être reproductible et versionné.

## Décision

Appliquer les migrations Flyway au démarrage. Configurer Hibernate avec `ddl-auto=validate`.

## Conséquences

Toute évolution passe par un nouveau script SQL. Le démarrage échoue en cas de migration ou de validation incohérente.
