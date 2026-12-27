# ADR-05 — Précommande invitée et WhatsApp

## Contexte

La boutique et OGAB acceptent les précommandes sans compte ni paiement en ligne.

## Décision

Persister la commande avec son numéro et construire un lien wa.me prérempli. Chaque slice configure son destinataire.

## Conséquences

Le client ouvre WhatsApp et envoie le message. L’agence confirme ensuite la commande depuis le back-office.
