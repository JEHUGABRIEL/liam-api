# ADR-06 — Expiration des commandes invitées

## Contexte

Les précommandes en attente s’accumulent si le client ne confirme pas.

## Décision

Annuler automatiquement les précommandes invitées encore en attente après plus de 24 heures, par traitement quotidien indépendant dans chaque slice.

## Conséquences

La tâche est idempotente. Le statut peut changer après le seuil lors du passage quotidien suivant.
