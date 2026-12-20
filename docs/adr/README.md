# Décisions d’architecture

Registre des décisions reprises du backlog Fondations v2.0.

| ID | Décision |
| --- | --- |
| ADR-01 | Monolithe modulaire avec un découpage vertical par fonctionnalité. |
| ADR-02 | Supabase Auth est conservé et Spring Boot agit comme serveur de ressources JWT. |
| ADR-03 | Les JWT ES256 sont validés via le JWKS de Supabase. |
| ADR-04 | Flyway gère le schéma et Hibernate le valide avec `ddl-auto=validate`. |
| ADR-05 | Une précommande invitée est persistée et donne lieu à un lien `wa.me`. |
| ADR-06 | Les commandes invitées expirent automatiquement au bout de 24 heures. |
| ADR-07 | L’inscription à Miss Centrafrique est ouverte aux personnes sans compte. |
| ADR-08 | L’UUID Supabase sert de `user_id`. |
| ADR-09 | La base métier réside sur Neon, en dehors de Supabase. |
| ADR-10 | Les services garantissent l’intégrité des références aux utilisateurs Supabase. Le schéma métier ne déclare aucune clé étrangère vers `auth.users`. |
| ADR-11 | Supabase reste utilisé uniquement pour Auth et Storage. |
