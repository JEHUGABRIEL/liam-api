# ADR-09 — Neon pour PostgreSQL métier

## Contexte

Les règles métier ont besoin d’une base PostgreSQL dédiée.

## Décision

Héberger les données métier dans Neon et isoler les environnements. Utiliser une URL directe pour Flyway et une URL poolée pour l’application.

## Conséquences

Les identifiants applicatifs et de migration ont des droits distincts. Les restaurations sont testées sur une branche isolée.
