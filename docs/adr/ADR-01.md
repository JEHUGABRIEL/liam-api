# ADR-01 — Monolithe modulaire

## Contexte

Boutique, OGAB, GFitness et Miss Centrafrique ont chacun leurs règles.

## Décision

Regrouper les quatre slices dans un monolithe Spring Boot, organisé verticalement. Les slices utilisent le noyau partagé pour la sécurité, les erreurs et les utilitaires.

## Conséquences

Un seul artefact à déployer. Chaque slice conserve ses services, ses modèles et ses transitions.
