# ADR-03 — Validation ES256 via JWKS

## Contexte

Supabase signe les jetons avec une clé ES256.

## Décision

Configurer le décodeur Spring Security pour ES256 et le JWKS du projet Supabase correspondant à l’environnement.

## Conséquences

Chaque environnement dispose de son propre émetteur. Une rotation de clé se valide en staging avec des sessions émises avant et après la bascule.
