# ADR-08 — UUID Supabase comme identifiant

## Contexte

Le système métier rattache certaines données à une identité externe.

## Décision

Utiliser l’UUID du claim JWT sub comme user_id. La présence de cet identifiant dépend du parcours.

## Conséquences

Les abonnements sont toujours rattachés à leur utilisateur. Les précommandes et candidatures invitées peuvent rester sans identifiant.
